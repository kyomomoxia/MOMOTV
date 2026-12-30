package app.orchard.tv.ui.home

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** The small pictures the weather is drawn with (SkyEngine), each drawn once ahead of time. All our own, none from a file. */
internal object SkyBrushes {
    private const val TAU = (2 * PI).toFloat()

    private fun white(a: Float) = Color.argb((a * 255).toInt().coerceIn(0, 255), 255, 255, 255)
    private fun black(a: Float) = Color.argb((a * 255).toInt().coerceIn(0, 255), 0, 0, 0)

    /** A closed, slightly uneven outline about [r] across from ([cx], [cy]): no drop on glass is round. */
    private fun blob(cx: Float, cy: Float, r: Float, uneven: Float, tall: Float, random: Random): Path {
        val n = 9
        val a0 = random.nextFloat() * TAU
        val rs = FloatArray(n) { r * (1f - uneven * random.nextFloat()) }
        fun px(i: Int): Float { val k = Math.floorMod(i, n); return cx + cos(a0 + TAU * k / n) * rs[k] }
        fun py(i: Int): Float { val k = Math.floorMod(i, n); return cy + sin(a0 + TAU * k / n) * rs[k] * tall }
        return Path().apply {
            moveTo(px(0), py(0))
            for (i in 0 until n) cubicTo(
                px(i) + (px(i + 1) - px(i - 1)) / 6f, py(i) + (py(i + 1) - py(i - 1)) / 6f,
                px(i + 1) - (px(i + 2) - px(i)) / 6f, py(i + 1) - (py(i + 2) - py(i)) / 6f,
                px(i + 1), py(i + 1),
            )
            close()
        }
    }

    /** What lies on every drop: dark where it turns from the light, light gathered at its foot, a glint near its top. */
    private fun shine(canvas: Canvas, path: Path, cx: Float, cy: Float, r: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, cy - r, 0f, cy + r, intArrayOf(black(0.42f), black(0.10f), white(0.04f), white(0.42f)), floatArrayOf(0f, 0.35f, 0.62f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(path, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = r * 0.10f
        p.color = black(0.26f)
        canvas.drawPath(path, p)
        p.style = Paint.Style.FILL
        p.color = white(0.92f)
        canvas.save()
        canvas.rotate(-32f, cx - r * 0.36f, cy - r * 0.42f)
        canvas.drawOval(cx - r * 0.58f, cy - r * 0.52f, cx - r * 0.14f, cy - r * 0.30f, p)
        canvas.restore()
        p.color = white(0.45f)
        canvas.drawCircle(cx + r * 0.34f, cy + r * 0.48f, r * 0.09f, p)
    }

    /** Room around a drop of radius [r] for its shadow. */
    fun dropPad(r: Float) = r * 0.45f + 2f

    /**
     * A drop [r] across at ([x], [y]) on a screen [w] wide: the [scenery] behind it upside down and
     * small, as a drop shows what is behind it. Baked where it is, so that drawing it is one picture.
     */
    fun drop(scenery: Bitmap?, x: Float, y: Float, r: Float, w: Int, random: Random): Bitmap {
        val pad = dropPad(r)
        val size = ((r + pad) * 2).toInt().coerceAtLeast(4)
        val c = size / 2f
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val path = blob(c, c, r, 0.16f, 1.06f, random)
        canvas.save()
        canvas.translate(0f, r * 0.14f)
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = black(0.34f); maskFilter = BlurMaskFilter((r * 0.22f).coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL) })
        canvas.restore()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (scenery != null) {
            val scale = w.toFloat() / scenery.width
            fill.shader = BitmapShader(scenery, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
                setLocalMatrix(Matrix().apply { setScale(-scale / REFRACT, -scale / REFRACT); postTranslate(c + x / REFRACT, c + y / REFRACT) })
            }
            fill.colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(1.15f, 0f, 0f, 0f, 12f, 0f, 1.15f, 0f, 0f, 12f, 0f, 0f, 1.15f, 0f, 14f, 0f, 0f, 0f, 1f, 0f)))
        } else fill.color = white(0.12f)
        canvas.drawPath(path, fill)
        shine(canvas, path, c, c, r)
        return out
    }

    /** How much wider than itself a drop sees. */
    private const val REFRACT = 11f

    /** [n] small drops side by side, too small to show what is behind them. */
    fun beads(n: Int, cell: Int): Bitmap {
        val out = Bitmap.createBitmap(n * cell, cell, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val random = Random(7)
        repeat(n) { i ->
            val cx = i * cell + cell / 2f
            val r = cell * 0.36f
            val path = blob(cx, cell / 2f, r, 0.22f, 1.0f, random)
            canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white(0.13f) })
            shine(canvas, path, cx, cell / 2f, r)
        }
        return out
    }

    /** A soft round light, white, to be drawn at any size. */
    fun glow(size: Int = 128, core: Float = 0f): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = size / 2f
        Canvas(out).drawCircle(c, c, c, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(c, c, c, intArrayOf(white(1f), white(if (core > 0f) 0.9f else 0.42f), white(0f)), floatArrayOf(0f, if (core > 0f) core else 0.36f, 1f), Shader.TileMode.CLAMP)
        })
        return out
    }

    /** A six-armed flake. */
    fun flake(size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val c = size / 2f
        val r = size * 0.44f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white(0.95f); strokeCap = Paint.Cap.ROUND; strokeWidth = size * 0.055f }
        repeat(6) {
            canvas.drawLine(c, c, c, c - r, p)
            for (at in floatArrayOf(0.42f, 0.7f)) {
                val arm = r * (0.42f - at * 0.28f)
                canvas.drawLine(c, c - r * at, c - arm, c - r * at - arm * 0.8f, p)
                canvas.drawLine(c, c - r * at, c + arm, c - r * at - arm * 0.8f, p)
            }
            canvas.rotate(60f, c, c)
        }
        return out
    }

    /** Beams of light out of the middle, uneven all the way round. */
    fun rays(size: Int, seed: Int): Bitmap {
        val px = IntArray(size * size)
        val c = size / 2f
        val random = Random(seed)
        // Whole numbers of beams, so that they meet where the circle closes.
        val beams = Array(6) { floatArrayOf((5 + it * 4 + random.nextInt(3)).toFloat(), random.nextFloat() * TAU, 1f / (1f + it * 0.45f)) }
        val total = beams.sumOf { it[2].toDouble() }.toFloat()
        val ring = FloatArray(2048) { i ->
            val a = TAU * i / 2048
            var s = 0f
            for (b in beams) s += sin(a * b[0] + b[1]) * b[2]
            ((s / total) * 0.5f + 0.5f).let { it * it * it }
        }
        for (y in 0 until size) for (x in 0 until size) {
            val dx = x + 0.5f - c
            val dy = y + 0.5f - c
            val d = hypot(dx, dy) / c
            if (d >= 1f) continue
            val at = ((atan2(dy, dx) / TAU + 1f) % 1f * 2048).toInt().coerceIn(0, 2047)
            val fade = (1f - d) * (1f - d) * (0.35f + 0.65f * (d * 5f).coerceIn(0f, 1f))
            px[y * size + x] = white(ring[at] * fade * 1.6f)
        }
        // White at any alpha is stored as it is: createBitmap takes unpremultiplied colours.
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /** A bank of cloud, soft all round. */
    fun cloud(w: Int, h: Int, seed: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val random = Random(seed)
        repeat(46) {
            val u = random.nextFloat()
            val r = h * (0.16f + 0.20f * random.nextFloat()) * (0.45f + 0.55f * sin(u * PI.toFloat()))
            val cx = w * (0.17f + 0.66f * u)
            val cy = h * (0.60f - 0.26f * random.nextFloat() * sin(u * PI.toFloat()))
            canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(cx, cy, r, white(0.20f), white(0f), Shader.TileMode.CLAMP)
            })
        }
        return out
    }

    /** A light with a long tail behind it, pointing right. */
    fun meteor(w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val path = Path().apply { moveTo(0f, h / 2f); lineTo(w - h * 0.6f, h * 0.26f); quadTo(w.toFloat(), h / 2f, w - h * 0.6f, h * 0.74f); close() }
        Canvas(out).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), 0f, white(0f), white(1f), Shader.TileMode.CLAMP)
        })
        return out
    }
}
