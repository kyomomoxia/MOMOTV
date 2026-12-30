package app.orchard.tv.ui.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** What the weather looks like on Home. */
enum class Sky { Sun, SunClouds, Stars, Clouds, Fog, Rain, Storm, Snow }

/**
 * Weather over the wallpaper, moved by [step] and drawn by [draw]: rain with drops that gather on
 * the glass, run and show the wallpaper upside down in them; snow that settles on the shelf; sun,
 * stars, clouds and mist. Drawn with small pictures made ahead of time (SkyBrushes), lines and
 * points, nothing full-screen but the mist and the sun's beams, so an old TV can hold it.
 *
 * Made off the main thread; used on the main thread only.
 */
internal class SkyEngine(
    private val sky: Sky,
    /** 0 light, 1 moderate, 2 heavy. */
    private val level: Int,
    private val w: Int,
    private val h: Int,
    /** Px in a dp. */
    private val dp: Float,
    /** The wallpaper, small, for the drops to show; null: clear drops. */
    private val scenery: Bitmap?,
    /** The shelf's top edge, or null without one: rain and snow end there. */
    private val shelf: RectF?,
    /** Where text stands: no large drops there. */
    private val quiet: RectF?,
    seed: Int = 1,
) {
    /** Half of everything, for a TV that falls behind. */
    var thin = false
    /** How far the shelf's edge stands above its resting line at an x. */
    var edgeLift: (Float) -> Float = { 0f }
    /** The rise is running along the edge, 0 to 1, and where it is: snow falls off there. */
    var shaking = 0f
    var shakingAt = 0f
    var shakingHalf = 1f
    /** Something landed on the shelf at an x, this heavy. */
    var onLand: (Float, Float) -> Unit = { _, _ -> }

    private val random = Random(seed)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val src = Rect()
    private val dst = RectF()
    private var time = 0f
    private val rains = sky == Sky.Rain || sky == Sky.Storm

    private fun rnd(a: Float, b: Float) = a + (b - a) * random.nextFloat()

    /**
     * How much light the wallpaper leaves room for: sun and mist over a bright one would wash it
     * out, and the white clock with it.
     */
    private val room: Float = if (scenery == null) 0.8f else {
        var sum = 0f
        var n = 0
        for (y in 4 until scenery.height * 2 / 3 step 12) for (x in 4 until scenery.width step 12) {
            val c = scenery.getPixel(x, y)
            sum += (Color.red(c) * 0.3f + Color.green(c) * 0.59f + Color.blue(c) * 0.11f) / 255f
            n++
        }
        val bright = ((if (n == 0) 0.4f else sum / n) - 0.28f) / 0.42f
        1f - 0.82f * bright.coerceIn(0f, 1f)
    }

    /** Where falling things end at [x]. */
    private fun floor(x: Float): Float = if (shelf != null && x > shelf.left && x < shelf.right) shelf.top - edgeLift(x) else h + 20f * dp

    // ---- Specks: splashes and snow shaken off. x, y, vx, vy, life left, size
    private val specks = ArrayList<FloatArray>()
    private fun speck(x: Float, y: Float, vx: Float, vy: Float, life: Float, size: Float) {
        if (specks.size < 90) specks += floatArrayOf(x, y, vx, vy, life, size)
    }

    // ---- Rain in the air: x, y, speed, length, for three distances
    private val streaks: Array<FloatArray> = if (!rains) emptyArray() else Array(3) { d ->
        val n = intArrayOf(16, 26, 40)[level] * (3 - d) / 2
        FloatArray(n * 4).also { a -> for (i in 0 until n) { newStreak(a, i * 4, d); a[i * 4 + 1] = rnd(-0.2f * h, h.toFloat()) } }
    }
    private val lines = Array(streaks.size) { FloatArray(streaks[it].size) }

    private fun newStreak(a: FloatArray, i: Int, d: Int) {
        val near = 1f + d * 0.55f
        a[i] = rnd(0f, w * (1f + SLANT))
        a[i + 1] = -rnd(10f, 260f) * dp
        a[i + 2] = rnd(620f, 820f) * dp * near * (0.8f + 0.2f * level)
        a[i + 3] = rnd(13f, 24f) * dp * near * (0.75f + 0.25f * level)
    }

    // ---- Small drops on the glass
    private class Bead(var x: Float, var y: Float, var r: Float, val kind: Int, var age: Float, val life: Float)
    private val beads = ArrayList<Bead>()
    private val beadMax = if (rains) intArrayOf(60, 96, 140)[level] else 0
    private val beadPicture = if (rains) SkyBrushes.beads(BEAD_KINDS, BEAD_CELL) else null

    // ---- Large drops, which grow, meet and run
    private class Drop(var x: Float, var y: Float, var r: Float) {
        var picture: Bitmap? = null
        var bakedR = 0f
        var bakedY = 0f
        var v = 0f
        var runs = false
        var stick = 0f
        var trail = 0f
        var age = 0f
        var drift = 0f
        val seed = (x * 31 + y).toInt()
    }
    private val drops = ArrayList<Drop>()
    private val dropMax = if (rains) intArrayOf(9, 14, 20)[level] else 0

    private fun newDrop(first: Boolean): Drop? {
        val x = rnd(0.02f, 0.98f) * w
        val y = rnd(0.02f, if (first) 0.86f else 0.7f) * h
        if (y > floor(x) - 16f * dp) return null
        if (quiet != null && quiet.contains(x, y) && random.nextFloat() < 0.85f) return null
        return Drop(x, y, rnd(4.5f, if (first) 11f else 7f) * dp)
    }

    private fun Drop.look(): Bitmap {
        val had = picture
        if (had != null && abs(r - bakedR) < bakedR * 0.09f && abs(y - bakedY) < 46f * dp) return had
        bakedR = r
        bakedY = y
        return SkyBrushes.drop(scenery, x, y, r, w, Random(seed)).also { picture = it }
    }

    // ---- Snow: x, y, distance, phase, sway, kind (0 speck, 1 soft, 2 near and blurred, 3 a flake with arms), turn
    private val flakes: Array<FloatArray> = if (sky != Sky.Snow) emptyArray() else Array(intArrayOf(54, 90, 140)[level]) { i -> newFlake(i, FloatArray(7), first = true) }
    private fun newFlake(i: Int, f: FloatArray, first: Boolean): FloatArray {
        f[5] = when { i % 23 == 0 -> 2f; i % 9 == 0 -> 3f; i % 3 == 0 -> 1f; else -> 0f }
        f[0] = rnd(-0.05f, 1.05f) * w
        f[1] = if (first) rnd(0f, 1f) * h else -rnd(8f, 60f) * dp
        f[2] = when (f[5].toInt()) { 2 -> rnd(1.5f, 1.9f); 3 -> rnd(1.1f, 1.4f); 1 -> rnd(0.8f, 1.1f); else -> rnd(0.45f, 0.8f) }
        f[3] = rnd(0f, 6.28f)
        f[4] = rnd(6f, 18f) * dp
        f[6] = rnd(0f, 360f)
        return f
    }
    private val glow = SkyBrushes.glow()
    private val dot = if (sky == Sky.Snow) SkyBrushes.glow(48, core = 0.45f) else glow
    private val star6 = if (sky == Sky.Snow) SkyBrushes.flake(64) else glow

    // ---- Snow on the shelf, its depth in px along the edge
    private val pile = FloatArray(if (sky == Sky.Snow && shelf != null) PILES + 1 else 0)
    private val lumps = FloatArray(PILES + 1) { 0.70f + 0.30f * (sin(it * 0.61f) * 0.45f + sin(it * 0.23f + 1f) * 0.55f) }
    private val pileMax = floatArrayOf(6f, 10f, 13f)[level] * dp
    private val pilePath = Path()
    private val pilePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    /** Snow does not lie on the shelf's round corners. */
    private fun lies(i: Int): Float {
        val s = shelf ?: return 0f
        val fromEnd = minOf(i, PILES - i) / PILES.toFloat() * s.width()
        return ((fromEnd - 38f * dp) / (52f * dp)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    }

    // ---- Sun and stars
    private val rays = if (sky == Sky.Sun || sky == Sky.SunClouds) arrayOf(SkyBrushes.rays(420, 3), SkyBrushes.rays(420, 8)) else emptyArray()
    private val motes = if (rays.isEmpty()) emptyArray() else Array(22) { floatArrayOf(rnd(0f, 1f) * w, rnd(0f, 0.72f) * h, rnd(1.6f, 6.5f) * dp, rnd(0f, 6.28f), rnd(0.4f, 1f)) }
    private val stars = if (sky != Sky.Stars) emptyArray() else Array(4) { FloatArray(2 * 26) { i -> if (i % 2 == 0) rnd(0f, 1f) * w else rnd(0f, 1f).let { it * it } * 0.42f * h } }
    private val meteor = if (sky == Sky.Stars) SkyBrushes.meteor(220, 12) else null
    private var meteorIn = 4f
    private var meteorAt = -1f
    private var meteorX = 0f
    private var meteorY = 0f

    // ---- Clouds: which picture, x, y, width, speed, how white
    private val cloudPictures = if (sky in setOf(Sky.SunClouds, Sky.Clouds, Sky.Fog, Sky.Storm)) Array(2) { SkyBrushes.cloud(360, 150, 11 + it) } else emptyArray()
    private val clouds: Array<FloatArray> = when (sky) {
        Sky.SunClouds -> Array(3) { cloud(it, 3, rnd(0.00f, 0.16f), rnd(0.34f, 0.5f), 0.42f) }
        Sky.Clouds -> Array(6) { cloud(it, 6, rnd(-0.08f, 0.14f), rnd(0.42f, 0.66f), 0.36f) }
        Sky.Storm -> Array(5) { cloud(it, 5, rnd(-0.16f, 0.02f), rnd(0.5f, 0.75f), 0.30f) }
        Sky.Fog -> Array(6) { cloud(it, 6, rnd(0.38f, 0.60f), rnd(0.8f, 1.25f), 0.36f) }
        else -> emptyArray()
    }
    private fun cloud(i: Int, n: Int, y: Float, width: Float, a: Float) =
        floatArrayOf((i % 2).toFloat(), (i + rnd(0f, 0.6f)) / n * w * 1.5f - w * 0.4f, y * h, width * w, rnd(5f, 13f) * dp, a * rnd(0.7f, 1f))

    // ---- Lightning
    private var strikeIn = 3.5f
    private var strikeAge = 9f
    private var bolt = FloatArray(0)

    init {
        repeat(beadMax / 2) { newBead()?.let { b -> b.age = rnd(1f, b.life * 0.6f); beads += b } }
        repeat(dropMax * 2 / 3) { newDrop(first = true)?.let { it.age = 9f; it.look(); drops += it } }
        for (i in pile.indices) pile[i] = pileMax * 0.7f * lies(i) * lumps[i]
        // As if it had been falling already.
        repeat(20) { step(0.05f) }
    }

    private fun newBead(): Bead? {
        val x = rnd(0f, 1f) * w
        val y = rnd(0f, 1f) * h
        if (y > floor(x) - 4f * dp) return null
        return Bead(x, y, (1.1f + 3.4f * random.nextFloat().let { it * it }) * dp, random.nextInt(BEAD_KINDS), 0f, rnd(12f, 34f))
    }

    fun step(dt: Float) {
        time += dt
        if (rains) stepRain(dt)
        if (sky == Sky.Snow) stepSnow(dt)
        if (sky == Sky.Storm) {
            strikeAge += dt
            strikeIn -= dt
            if (strikeIn <= 0f) { strikeIn = rnd(11f, 24f); strikeAge = 0f; bolt = newBolt() }
        }
        for (m in motes) {
            m[0] += (4f + 5f * m[4]) * dp * dt
            m[1] -= 2.4f * dp * dt * m[4]
            if (m[0] > w + 10 * dp) m[0] = -10 * dp
            if (m[1] < -10 * dp) m[1] = 0.72f * h
        }
        for (c in clouds) {
            c[1] += c[4] * dt
            if (c[1] > w) c[1] = -c[3]
        }
        if (meteor != null) {
            if (meteorAt >= 0f) { meteorAt += dt / 0.9f; if (meteorAt > 1f) meteorAt = -1f }
            meteorIn -= dt
            if (meteorIn <= 0f) { meteorIn = rnd(13f, 26f); meteorAt = 0f; meteorX = rnd(0.35f, 0.7f) * w; meteorY = rnd(0.04f, 0.18f) * h }
        }
        var i = specks.size
        while (--i >= 0) {
            val s = specks[i]
            s[0] += s[2] * dt
            s[1] += s[3] * dt
            s[3] += (if (rains) 520f else 130f) * dp * dt
            s[4] -= dt
            if (s[4] <= 0f) specks.removeAt(i)
        }
    }

    private fun splash(x: Float, y: Float, n: Int, force: Float) = repeat(n) {
        speck(x + rnd(-2f, 2f) * dp, y - dp, rnd(-46f, 46f) * dp * force, -rnd(50f, 105f) * dp * force, rnd(0.16f, 0.34f), rnd(0.8f, 1.7f) * dp)
    }

    private fun stepRain(dt: Float) {
        for (d in streaks.indices) {
            val a = streaks[d]
            var i = 0
            while (i < a.size) {
                a[i + 1] += a[i + 2] * dt
                a[i] -= a[i + 2] * dt * SLANT
                if (a[i + 1] > floor(a[i])) {
                    if (d == 2 && shelf != null && a[i] > shelf.left + 20 * dp && a[i] < shelf.right - 20 * dp && !thin) splash(a[i], floor(a[i]), 2, 0.7f)
                    newStreak(a, i, d)
                }
                i += 4
            }
        }
        if (beads.size < beadMax && random.nextFloat() < dt * beadMax * 0.12f) newBead()?.let { beads += it }
        var b = beads.size
        while (--b >= 0) {
            beads[b].age += dt
            if (beads[b].age > beads[b].life) beads.removeAt(b)
        }
        if (drops.size < dropMax && random.nextFloat() < dt * dropMax * 0.10f) newDrop(first = false)?.let { drops += it }
        var i = drops.size
        while (--i >= 0) {
            val d = drops[i]
            d.age += dt
            if (!d.runs) {
                d.r += dt * (0.10f + 0.10f * level) * dp
                if (d.r > 11.5f * dp || (d.r > 7.5f * dp && random.nextFloat() < dt * 0.045f * (level + 1))) d.runs = true
            } else {
                // Rain on glass runs in fits: it hangs, gives, and hurries through the drops below it.
                d.stick -= dt
                if (d.stick <= 0f) { d.stick = rnd(0.12f, 0.7f); d.drift = rnd(-13f, 13f) * dp; if (random.nextFloat() < 0.22f) d.v *= 0.12f }
                val want = (d.r / dp - 3.5f).coerceAtLeast(1f) * 34f * dp
                d.v += (want - d.v) * (dt * 2.6f).coerceAtMost(1f)
                d.y += d.v * dt
                d.x += d.drift * dt * (d.v / (120f * dp)).coerceAtMost(1f)
                d.trail += d.v * dt
                if (d.trail > d.r * 1.5f) {
                    d.trail = rnd(-22f, 2f) * dp
                    val r = d.r * rnd(0.14f, 0.32f)
                    if (beads.size < beadMax * 2) beads += Bead(d.x + rnd(-0.42f, 0.42f) * d.r, d.y - d.r * 0.9f, r, random.nextInt(BEAD_KINDS), 0.3f, rnd(4f, 13f))
                    d.r -= r * 0.13f
                }
                if (d.r < 3.6f * dp) d.runs = false
                // Down on the shelf, it bursts and the glass shivers.
                val end = floor(d.x)
                if (d.y > end - d.r * 0.8f) {
                    if (end < h) { splash(d.x, end, 7, 1f); onLand(d.x, (d.r / (12f * dp)).coerceAtMost(1f)) }
                    drops.removeAt(i)
                    continue
                }
            }
            // What it touches it takes in.
            var k = beads.size
            while (--k >= 0) {
                val e = beads[k]
                val dx = e.x - d.x
                val dy = e.y - d.y
                if (e.y > d.y - d.r * 0.5f && dx * dx + dy * dy < (d.r + e.r * 0.4f).let { it * it }) {
                    if (d.r < 13f * dp) d.r += e.r * 0.05f
                    beads.removeAt(k)
                }
            }
        }
        // Two large drops that touch are one.
        var a = drops.size
        while (--a > 0) {
            val p = drops[a]
            for (c in 0 until a) {
                val q = drops[c]
                val dx = p.x - q.x
                val dy = p.y - q.y
                if (dx * dx + dy * dy < (p.r + q.r).let { it * it } * 0.72f) {
                    val keep = if (p.r > q.r) p else q
                    q.x = keep.x; q.y = maxOf(p.y, q.y); q.v = maxOf(p.v, q.v)
                    q.r = kotlin.math.sqrt(p.r * p.r + q.r * q.r).coerceAtMost(14f * dp)
                    q.runs = p.runs || q.runs || q.r > 10f * dp
                    q.age = maxOf(p.age, q.age)
                    drops.removeAt(a)
                    break
                }
            }
        }
    }

    private fun stepSnow(dt: Float) {
        val wind = sin(time * 0.13f) * 9f * dp
        val s = shelf
        flakes.forEachIndexed { i, f ->
            f[1] += (26f + 30f * f[2]) * dp * f[2] * dt
            f[0] += (wind * f[2] + sin(time * 0.9f + f[3]) * f[4] * 0.9f) * dt
            f[6] += (20f + 16f * f[2]) * dt
            val end = floor(f[0])
            if (f[1] > end - 1f) {
                if (s != null && end < h && pile.isNotEmpty()) {
                    val at = ((f[0] - s.left) / s.width() * PILES).toInt()
                    for (k in -2..2) {
                        val j = at + k
                        if (j in pile.indices) pile[j] = (pile[j] + (0.30f - 0.08f * abs(k)) * dp * f[2]).coerceAtMost(pileMax * lies(j) * lumps[j])
                    }
                }
                newFlake(i, f, first = false)
            }
        }
        // The rise running under the snow throws it off.
        if (pile.isNotEmpty() && s != null && shaking > 0.06f) {
            for (j in pile.indices) {
                val x = s.left + s.width() * j / PILES
                val near = 1f - abs(x - shakingAt) / (shakingHalf * 1.3f)
                if (near <= 0f || pile[j] < dp) continue
                val off = pile[j] * (near * shaking * dt * 7f).coerceAtMost(0.7f)
                pile[j] -= off
                if (random.nextFloat() < off / dp * 0.9f) speck(x, floor(x) - pile[j], rnd(-34f, 34f) * dp, -rnd(14f, 62f) * dp, rnd(0.5f, 1.0f), rnd(1f, 2.4f) * dp)
            }
        }
    }

    private fun newBolt(): FloatArray {
        val out = ArrayList<Float>()
        fun run(x0: Float, y0: Float, down: Float, spread: Float, branch: Boolean) {
            var x = x0
            var y = y0
            val n = 9
            repeat(n) { k ->
                val nx = x + rnd(-1f, 1f) * spread
                val ny = y + down / n * rnd(0.7f, 1.3f)
                out += x; out += y; out += nx; out += ny
                if (branch && k in 3..6 && random.nextFloat() < 0.5f) run(nx, ny, down * 0.3f, spread * 0.8f, false)
                x = nx; y = ny
            }
        }
        run(rnd(0.45f, 0.9f) * w, 0f, rnd(0.34f, 0.52f) * h, 26f * dp, true)
        return out.toFloatArray()
    }

    // ---- Drawing

    fun draw(canvas: Canvas) {
        when (sky) {
            Sky.Sun -> drawSun(canvas, room)
            Sky.SunClouds -> { drawSun(canvas, 0.62f * room); drawClouds(canvas, WHITE) }
            Sky.Stars -> drawStars(canvas)
            Sky.Clouds -> drawClouds(canvas, GREY)
            Sky.Fog -> drawClouds(canvas, MIST)
            Sky.Rain -> drawRain(canvas)
            Sky.Storm -> { drawClouds(canvas, DARK); drawStrike(canvas); drawRain(canvas) }
            Sky.Snow -> drawSnow(canvas)
        }
        if (specks.isNotEmpty()) {
            paint.colorFilter = null
            for (s in specks) {
                paint.color = Color.argb((210 * (s[4] * 5f).coerceIn(0f, 1f)).toInt(), 255, 255, 255)
                canvas.drawCircle(s[0], s[1], s[5], paint)
            }
        }
    }

    private fun picture(canvas: Canvas, b: Bitmap, cx: Float, cy: Float, rx: Float, ry: Float, alpha: Float) {
        if (alpha <= 0.004f) return
        paint.color = Color.WHITE
        paint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        dst.set(cx - rx, cy - ry, cx + rx, cy + ry)
        canvas.drawBitmap(b, null, dst, paint)
    }

    private fun drawSun(canvas: Canvas, much: Float) {
        val x = w * 0.80f
        val y = -h * 0.10f
        val r = h * 1.02f
        paint.xfermode = LIGHTEN
        paint.colorFilter = WARM
        val breath = 0.88f + 0.12f * sin(time * 0.5f)
        picture(canvas, glow, x, y, r * 0.9f, r * 0.9f, 0.38f * much * breath)
        rays.forEachIndexed { i, b ->
            if (thin && i == 1) return@forEachIndexed
            canvas.save()
            canvas.rotate(time * (if (i == 0) 1.5f else -1.1f) + i * 70f, x, y)
            picture(canvas, b, x, y, r, r, 0.60f * much * (0.72f + 0.28f * sin(time * (0.37f + 0.2f * i) + i * 2f)))
            canvas.restore()
        }
        // Dust in the light: brighter nearer the sun.
        for (m in motes) {
            val near = (1.15f - kotlin.math.hypot(m[0] - x, m[1] - y) / (w * 0.75f)).coerceIn(0.12f, 1f)
            picture(canvas, glow, m[0], m[1], m[2], m[2], (0.30f + 0.30f * sin(time * 0.8f * m[4] + m[3])) * near * maxOf(much, 0.45f))
        }
        paint.xfermode = null
        paint.colorFilter = null
    }

    private fun drawStars(canvas: Canvas) {
        paint.colorFilter = null
        paint.strokeCap = Paint.Cap.ROUND
        stars.forEachIndexed { i, a ->
            paint.color = Color.argb((255 * (0.42f + 0.30f * sin(time * (0.7f + 0.3f * i) + i * 1.7f))).toInt(), 255, 255, 255)
            paint.strokeWidth = (0.9f + 0.45f * i) * dp
            canvas.drawPoints(a, paint)
        }
        val b = meteor ?: return
        if (meteorAt < 0f) return
        val go = meteorAt * w * 0.34f
        canvas.save()
        canvas.translate(meteorX - go, meteorY + go * 0.42f)
        canvas.rotate(180f - 22.8f)
        picture(canvas, b, -80 * dp, 0f, 80 * dp, 1.5f * dp, sin(meteorAt * PI.toFloat()) * 0.95f)
        canvas.restore()
    }

    private fun drawClouds(canvas: Canvas, tint: PorterDuffColorFilter) {
        paint.colorFilter = tint
        clouds.forEachIndexed { i, c ->
            if (thin && i % 2 == 1) return@forEachIndexed
            val height = c[3] * (if (sky == Sky.Fog) 0.34f else 0.42f)
            picture(canvas, cloudPictures[c[0].toInt()], c[1] + c[3] / 2, c[2] + height / 2, c[3] / 2, height / 2, c[5] * 1.7f * (if (sky == Sky.Storm) 1f else 0.35f + 0.65f * room))
        }
        paint.colorFilter = null
    }

    private fun drawStrike(canvas: Canvas) {
        // Two soft pulses, never a flicker.
        val a = strikeAge
        val f = when { a < 0.09f -> a / 0.09f; a < 0.22f -> 1f - (a - 0.09f) / 0.13f * 0.7f; a < 0.32f -> 0.3f + (a - 0.22f) / 0.10f * 0.5f; a < 0.9f -> 0.8f * (1f - (a - 0.32f) / 0.58f); else -> return }
        canvas.drawColor(Color.argb((54 * f).toInt(), 205, 220, 255))
        paint.strokeCap = Paint.Cap.ROUND
        for ((width, alpha) in STROKES) {
            paint.color = Color.argb((alpha * f).toInt(), 215, 228, 255)
            paint.strokeWidth = width * dp
            canvas.drawLines(bolt, paint)
        }
    }

    private fun drawRain(canvas: Canvas) {
        paint.colorFilter = null
        paint.strokeCap = Paint.Cap.ROUND
        for (d in streaks.indices) {
            val a = streaks[d]
            val l = lines[d]
            val n = if (thin) a.size / 8 * 4 else a.size
            for (i in 0 until n step 4) {
                l[i] = a[i]
                l[i + 1] = a[i + 1]
                l[i + 2] = a[i] + a[i + 3] * SLANT
                l[i + 3] = a[i + 1] - a[i + 3]
            }
            paint.color = Color.argb(intArrayOf(38, 56, 80)[d], 225, 236, 250)
            paint.strokeWidth = floatArrayOf(0.7f, 0.95f, 1.3f)[d] * dp
            canvas.drawLines(l, 0, n, paint)
        }
        val b = beadPicture ?: return
        paint.color = Color.WHITE
        beads.forEachIndexed { i, e ->
            if (thin && i % 2 == 1) return@forEachIndexed
            paint.alpha = (235 * minOf(e.age / 0.25f, (e.life - e.age) / 2.5f, 1f)).toInt().coerceIn(0, 255)
            val r = e.r * BEAD_ROOM
            src.set(e.kind * BEAD_CELL, 0, (e.kind + 1) * BEAD_CELL, BEAD_CELL)
            dst.set(e.x - r, e.y - r, e.x + r, e.y + r)
            canvas.drawBitmap(b, src, dst, paint)
        }
        for (d in drops) {
            val p = d.look()
            // Stretched by its own speed, and as large as it has grown since its picture was made.
            val k = d.r / d.bakedR * (0.55f + 0.45f * (d.age / 0.3f).coerceAtMost(1f))
            val pull = (d.v / (900f * dp)).coerceAtMost(0.3f)
            picture(canvas, p, d.x, d.y - d.r * pull, p.width / 2f * k * (1f - pull * 0.5f), p.height / 2f * k * (1f + pull), (d.age / 0.25f).coerceAtMost(1f))
        }
    }

    private fun drawSnow(canvas: Canvas) {
        paint.colorFilter = null
        flakes.forEachIndexed { i, f ->
            if (thin && i % 2 == 1) return@forEachIndexed
            when (f[5].toInt()) {
                2 -> picture(canvas, glow, f[0], f[1], 13f * dp * f[2], 13f * dp * f[2], 0.42f)
                3 -> {
                    canvas.save()
                    canvas.rotate(f[6], f[0], f[1])
                    picture(canvas, star6, f[0], f[1], 5.2f * dp * f[2], 5.2f * dp * f[2], 0.88f)
                    canvas.restore()
                }
                1 -> picture(canvas, dot, f[0], f[1], 3.3f * dp * f[2], 3.3f * dp * f[2], 0.92f)
                else -> picture(canvas, dot, f[0], f[1], 2.6f * dp * f[2], 2.6f * dp * f[2], 0.70f)
            }
        }
        val s = shelf ?: return
        if (pile.isEmpty()) return
        pilePath.rewind()
        val last = PILES
        fun px(i: Int) = s.left + s.width() * i / PILES
        var started = false
        for (i in 0..last) {
            val x = px(i)
            // Smoothed over its neighbours: snow has no corners.
            val deep = (pile[maxOf(i - 1, 0)] + pile[i] * 2f + pile[minOf(i + 1, last)]) / 4f
            val y = floor(x) - deep
            if (!started) { pilePath.moveTo(x, y); started = true } else pilePath.lineTo(x, y)
        }
        for (i in last downTo 0) {
            val x = px(i)
            pilePath.lineTo(x, floor(x) + 2.2f * dp * lies(i) * (pile[i] / dp).coerceAtMost(1f))
        }
        pilePath.close()
        if (pilePaint.shader == null) pilePaint.shader = LinearGradient(0f, s.top - 24f * dp, 0f, s.top + 3f * dp, Color.argb(250, 255, 255, 255), Color.argb(240, 214, 228, 245), Shader.TileMode.CLAMP)
        canvas.drawPath(pilePath, pilePaint)
    }

    private companion object {
        const val SLANT = 0.10f
        const val BEAD_KINDS = 10
        const val BEAD_CELL = 40
        /** A bead's cell against the drop drawn in it. */
        const val BEAD_ROOM = 1.39f
        const val PILES = 110
        val LIGHTEN = PorterDuffXfermode(PorterDuff.Mode.ADD)
        fun tint(r: Int, g: Int, b: Int) = PorterDuffColorFilter(Color.rgb(r, g, b), PorterDuff.Mode.SRC_IN)
        val WARM = tint(255, 226, 172)
        val WHITE = tint(255, 255, 255)
        val GREY = tint(196, 206, 220)
        val MIST = tint(226, 232, 240)
        val DARK = tint(58, 66, 84)
        val STROKES = listOf(9f to 26f, 3.6f to 70f, 1.3f to 235f)
    }
}
