package app.orchard.tv.ui.home

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.orchard.tv.settings.PlateSwell
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * The shelf's glass rising over the app in focus, like water over a stone: the plate's own outline
 * is what bends, so its picture, lit edge and corners go with it. It follows focus on a spring,
 * flattening a little as it runs, and with [PlateSwell.Wave] a ripple runs out along the edge where
 * it settles. Snow lies on this edge and rain lands on it (SkyScene).
 *
 * Read while drawing only: nothing recomposes as it moves.
 */
@Stable
class ShelfSwell {
    /** Where the rise is, in px across the screen. */
    internal val center = Animatable(0f)
    /** How far it has risen, 0 to 1. */
    internal val up = Animatable(0f)
    /** The ripple's way out, 0 to 1. */
    internal val wave = Animatable(1f)
    internal var waveFrom by mutableFloatStateOf(0f)
    internal var waveSize by mutableFloatStateOf(1f)
    internal var half = 1f
    internal var rise = 0f
    internal var wavelength = 1f

    /** How fast the rise runs, as a share of what counts as fast. */
    fun haste(): Float = (abs(center.velocity) / (half * 14f)).coerceIn(0f, 1f)

    val flat: Boolean get() = rise == 0f || (up.value < 0.002f && wave.value >= 1f)

    /** How far the edge stands above its resting line at [x], in px. */
    fun at(x: Float): Float {
        if (flat) return 0f
        val fast = haste()
        val u = abs(x - center.value) / (half * (1f + 0.22f * fast))
        // Flat-topped, with the slight dip beside it that water has.
        val body = if (u > 3.2f) 0f else exp(-u.pow(2.6f)) - 0.11f * exp(-((u - 1.8f) / 0.42f).let { it * it })
        var y = rise * up.value * (1f - 0.28f * fast) * body
        val p = wave.value
        if (p < 1f) {
            val d = (abs(x - waveFrom) - half * 0.9f - p * wavelength * 5f) / wavelength
            if (abs(d) < 2.2f) y += rise * 0.42f * waveSize * (1f - p).let { it * it } * sin(d * 2f * PI.toFloat()) * exp(-d * d * 1.3f)
        }
        return y
    }

    /** A ripple out of [x]: something landed on the edge there. */
    suspend fun ripple(x: Float, size: Float) {
        waveFrom = x
        waveSize = size
        wave.snapTo(0f)
        wave.animateTo(1f, tween(RIPPLE_MS, easing = LinearEasing))
    }
}

/** The swell for the app at [centerX], or none in focus there. */
@Composable
fun rememberShelfSwell(style: PlateSwell, centerX: Dp?, tileW: Dp, calm: Boolean): ShelfSwell {
    val swell = remember { ShelfSwell() }
    val density = LocalDensity.current
    with(density) {
        swell.half = tileW.toPx() * 0.62f
        swell.rise = if (style == PlateSwell.Off) 0f else SwellRise.toPx()
        swell.wavelength = 74.dp.toPx()
    }
    val x = centerX?.let { with(density) { it.toPx() } }
    LaunchedEffect(x, style) {
        if (x == null || style == PlateSwell.Off) {
            swell.up.animateTo(0f, spring(dampingRatio = 1f, stiffness = 260f))
            return@LaunchedEffect
        }
        // Rising from flat, it rises where focus is rather than running there.
        if (calm || swell.up.value < 0.05f) swell.center.snapTo(x)
        else swell.center.animateTo(x, spring(dampingRatio = 0.74f, stiffness = 330f, visibilityThreshold = 0.5f))
    }
    LaunchedEffect(x != null, style) {
        if (x != null && style != PlateSwell.Off) {
            if (calm) swell.up.snapTo(1f) else swell.up.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 240f))
        }
    }
    LaunchedEffect(x, style) {
        if (x == null || calm || style != PlateSwell.Wave) return@LaunchedEffect
        kotlinx.coroutines.delay(RIPPLE_AFTER_MS)
        swell.ripple(x, 1f)
    }
    return swell
}

/** The shelf's mesh: fine enough across that the ripple is round. */
private const val COLS = 96
private const val ROWS = 4
/** How much of the edge's rise each row of the mesh takes, from the top edge to the bottom one. */
private val ROW_TAKES = floatArrayOf(1f, 0.62f, 0.3f, 0.1f, 0f)

private val verts = FloatArray((COLS + 1) * (ROWS + 1) * 2)
private val meshPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

/** [image], baked at the plate's size with [pad] clear px around it, drawn over [at] with its top edge raised by [swell]. */
internal fun DrawScope.drawSwollen(image: ImageBitmap, at: Rect, pad: Float, alpha: Float, swell: ShelfSwell, much: Float) {
    var i = 0
    val left = at.left - pad
    val w = at.width + pad * 2
    val top = at.top - pad
    val h = at.height + pad * 2
    for (r in 0..ROWS) for (c in 0..COLS) {
        val x = left + w * c / COLS
        verts[i++] = x
        verts[i++] = top + h * r / ROWS - (if (r == ROWS) 0f else swell.at(x) * ROW_TAKES[r] * much)
    }
    meshPaint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
    meshPaint.colorFilter = null
    drawContext.canvas.nativeCanvas.drawBitmapMesh(image.asAndroidBitmap(), COLS, ROWS, verts, 0, null, 0, meshPaint)
}

private const val GLINT_COLS = 48
private val glintVerts = FloatArray((GLINT_COLS + 1) * 2 * 2)

/** The light along the top of the rise, in the app's own colour: a bright line with a soft glow under it. */
internal fun DrawScope.drawGlint(glint: Bitmap, plate: Rect, color: Color, alpha: Float, swell: ShelfSwell, much: Float) {
    if (swell.flat || alpha < 0.01f) return
    val a = alpha * swell.up.value.coerceIn(0f, 1f)
    val left = swell.center.value - glint.width / 2f
    val top = plate.top - GLINT_LINE * glint.height
    val round = GlintCorner.toPx()
    var i = 0
    for (r in 0..1) for (c in 0..GLINT_COLS) {
        val x = left + glint.width.toFloat() * c / GLINT_COLS
        val on = x.coerceIn(plate.left, plate.right)
        glintVerts[i++] = on
        glintVerts[i++] = top + r * glint.height - swell.at(on) * much + corner(minOf(on - plate.left, plate.right - on), round)
    }
    meshPaint.alpha = (a * 255f).toInt().coerceIn(0, 255)
    meshPaint.colorFilter = PorterDuffColorFilter(color.toArgb(), PorterDuff.Mode.SRC_IN)
    drawContext.canvas.nativeCanvas.drawBitmapMesh(glint, GLINT_COLS, 1, glintVerts, 0, null, 0, meshPaint)
    meshPaint.colorFilter = null
}

/** How far the plate's outline has fallen [d] px in from its end: the light goes round the corner with it. */
private fun corner(d: Float, r: Float): Float = if (d >= r) 0f else r - kotlin.math.sqrt((r * r - (r - d) * (r - d)).coerceAtLeast(0f))

/** The plate's corner, as a circle near enough to its continuous one. */
private val GlintCorner = 35.dp

/** [tint] as light: at its brightest, half washed out; black shines white. */
internal fun asLight(tint: Color): Color {
    val most = maxOf(tint.red, tint.green, tint.blue)
    if (most < 0.12f) return Color.White
    return androidx.compose.ui.graphics.lerp(Color(tint.red / most, tint.green / most, tint.blue / most), Color.White, 0.45f)
}

/** Where in the glint's picture its line is, from the top. */
private const val GLINT_LINE = 0.3f

/** White, to be tinted: the line fades out both ways, the glow hangs under it. */
internal fun bakeGlint(half: Float, dp: Float): Bitmap {
    val w = (half * 2.5f).toInt().coerceAtLeast(8)
    val h = (46f * dp).toInt().coerceAtLeast(8)
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    val y = h * GLINT_LINE
    fun white(a: Float) = Color.White.copy(alpha = a).toArgb()
    fun glow(ry: Float, a: Float, down: Boolean) {
        canvas.save()
        if (down) canvas.clipRect(0f, y, w.toFloat(), h.toFloat())
        canvas.translate(w / 2f, y)
        canvas.scale(w / 2f / ry, 1f)
        canvas.drawCircle(0f, 0f, ry, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(0f, 0f, ry, intArrayOf(white(a), white(a * 0.35f), 0x00FFFFFF), floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP)
        })
        canvas.restore()
    }
    glow(h - y, 0.34f, down = true)
    glow(y, 0.16f, down = false)
    canvas.drawRect(0f, y - 0.2f * dp, w.toFloat(), y + 1.3f * dp, Paint().apply {
        shader = android.graphics.LinearGradient(0f, 0f, w.toFloat(), 0f, intArrayOf(0x00FFFFFF, white(0.95f), white(0.95f), 0x00FFFFFF), floatArrayOf(0f, 0.4f, 0.6f, 1f), Shader.TileMode.CLAMP)
    })
    return out
}

/** How high the glass rises over the app in focus. */
val SwellRise = 11.dp

private const val RIPPLE_MS = 1100
/** After focus moved: when the rise is about there. */
private const val RIPPLE_AFTER_MS = 170L
