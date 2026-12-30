package app.orchard.tv.ui.home

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.orchard.tv.apps.AppEntry
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.SwitchEffect
import app.orchard.tv.ui.theme.LocalReducedMotion
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Type
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * MOMOTV's own wallpaper ("follow the app"): the app in focus stands large on a stage beside the
 * clock, its neighbours smaller behind it, and the light behind everything takes its colour.
 * Moving along the row turns the stage with it.
 *
 * Still while nothing is pressed, so that a TV left on Home draws nothing.
 */
@Composable
fun AppStage(
    apps: List<AppEntry>,
    index: Int,
    /** The middle of the app in front, and its width; its shape is a tile's (16:9). */
    centerX: Dp,
    centerY: Dp,
    tileW: Dp,
    alpha: () -> Float,
) {
    if (apps.isEmpty()) return
    val target = index.coerceIn(0, apps.lastIndex)
    val reduced = LocalReducedMotion.current
    val at = remember { Animatable(target.toFloat()) }
    LaunchedEffect(target, reduced) {
        // From another row or the end of the list: there at once, not past all the apps between.
        if (reduced || abs(at.value - target) > 2.5f) at.snapTo(target.toFloat())
        else at.animateTo(target.toFloat(), spring(dampingRatio = 0.92f, stiffness = 210f))
    }
    val tint by animateColorAsState(lerp(apps[target].art.tint, Color.White, 0.12f), tween(520, easing = Motion.EaseOut), label = "stage-light")
    val front by remember { derivedStateOf { at.value.roundToInt() } }
    val tileH = tileW * 9 / 16
    val lite = AerialSettings.lite
    // As another app comes to the front, light runs over it once.
    val sweep = remember { Animatable(1f) }
    LaunchedEffect(target, reduced) {
        if (reduced || lite || AerialSettings.switchEffect == SwitchEffect.Calm) return@LaunchedEffect
        sweep.snapTo(0f)
        sweep.animateTo(1f, tween(1000, delayMillis = 120, easing = Motion.EaseInOut))
    }

    Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha(); compositingStrategy = CompositingStrategy.ModulateAlpha }) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(centerX.toPx(), centerY.toPx())
            val r = tileW.toPx() * 1.35f
            drawCircle(Brush.radialGradient(0f to tint.copy(alpha = 0.40f), 0.45f to tint.copy(alpha = 0.16f), 1f to Color.Transparent, center = c, radius = r), r, c)
            // The light it throws on the floor.
            val floor = Offset(c.x, c.y + tileH.toPx() * 0.62f)
            scale(1f, 0.16f, floor) {
                val f = tileW.toPx() * 0.8f
                drawCircle(Brush.radialGradient(0f to tint.copy(alpha = 0.6f), 1f to Color.Transparent, center = floor, radius = f), f, floor)
            }
        }
        for (i in (front - 2).coerceAtLeast(0)..(front + 2).coerceAtMost(apps.lastIndex)) key(apps[i].key) {
            val app = apps[i]
            // The nearest one steps well aside, those after it close up behind.
            val place = Modifier.offset {
                val d = i - at.value
                val away = abs(d)
                val aside = if (away <= 1f) d * 0.70f else (if (d > 0) 1 else -1) * (0.70f + 0.24f * (away - 1f))
                IntOffset((centerX - tileW / 2 + tileW * aside).roundToPx(), (centerY - tileH / 2).roundToPx())
            }
            // Its reflection: only for the one in front, and not on a TV short of GPU.
            if (i == front && !lite) MiniTile(
                app, false,
                place.offset(y = tileH * 1.045f).size(tileW, tileH)
                    .graphicsLayer {
                        this.alpha = (0.34f * (1f - abs(i - at.value) * 2f)).coerceIn(0f, 1f)
                        scaleY = -1f
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        // Upside down, so the edge at the floor is the bottom one.
                        drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black), size = Size(size.width, size.height), blendMode = BlendMode.DstIn)
                    },
                corner = 20.dp,
            )
            MiniTile(
                app, false,
                place.zIndex(3f - abs(i - front)).size(tileW, tileH).graphicsLayer {
                    val away = abs(i - at.value)
                    val s = 1f - 0.36f * away.coerceAtMost(1f) - 0.1f * (away - 1f).coerceIn(0f, 1f)
                    scaleX = s
                    scaleY = s
                    // Turned towards the one in front, like doors, and flat as they come to it.
                    rotationY = -(i - at.value).coerceIn(-1f, 1f) * 32f
                    cameraDistance = 12f * density
                    transformOrigin = TransformOrigin.Center
                    this.alpha = (1f - 0.45f * away.coerceAtMost(1f) - 0.55f * (away - 1f).coerceAtLeast(0f)).coerceIn(0f, 1f)
                },
                corner = 20.dp,
            )
        }
        val corner = 20.dp
        Canvas(
            Modifier.zIndex(4f).offset(centerX - tileW / 2, centerY - tileH / 2).size(tileW, tileH).clip(RoundedCornerShape(corner)),
        ) { lightSweep(sweep.value, 0.34f) }
        // Its name under it, over the reflection.
        BasicText(
            apps[target].label, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = Type.Title.copy(textAlign = TextAlign.Center, shadow = Shadow(Color.Black.copy(alpha = 0.55f), blurRadius = 12f)),
            modifier = Modifier.zIndex(5f).offset(centerX - tileW / 2, centerY + tileH / 2 + 15.dp).width(tileW),
        )
    }
}

/** A band of light crossing what is drawn on, [t] of the way from its left to its right. */
internal fun DrawScope.lightSweep(t: Float, strength: Float) {
    if (t <= 0f || t >= 1f) return
    val w = size.width * 0.42f
    val x = -w * 1.6f + (size.width + w * 2.6f) * t
    val lean = size.height * 0.5f
    drawRect(
        Brush.linearGradient(
            0f to Color.Transparent, 0.5f to Color.White.copy(alpha = strength * (1f - t * t * t)), 1f to Color.Transparent,
            start = Offset(x, 0f), end = Offset(x + w, lean),
        ),
    )
}

private val lights = HashMap<Int, ImageBitmap>()

/**
 * The room the stage stands in, for an app of this [tint]: one clean light from above the stage,
 * dim beside the clock and dark under the shelf. Small, as it is all soft; drawn over the whole screen
 * in one go, and the shelf's glass is made from it (HomeBackground). [mirrored] where the clock is on
 * the right. Main thread only.
 */
fun stageLight(tint: Color, mirrored: Boolean): ImageBitmap = lights.getOrPut(tint.toArgb() * 2 + (if (mirrored) 1 else 0)) {
    if (lights.size > 40) lights.clear()
    val w = 64
    val h = 36
    val px = IntArray(w * h)
    fun bell(v: Float) = exp(-v * v)
    for (j in 0 until h) for (i in 0 until w) {
        val x = (i + 0.5f) / w
        val y = (j + 0.5f) / h
        val dx = (if (mirrored) 1f - x else x) - 0.70f
        val dy = (y - 0.36f) * 0.62f
        val near = bell(sqrt(dx * dx + dy * dy) / 0.40f)
        val beam = bell(dx / (0.05f + 0.20f * y)) * (1f - y).coerceAtLeast(0f)
        val floor = ((y - 0.56f) / 0.44f).coerceIn(0f, 1f)
        val light = (0.13f + 0.52f * near + 0.16f * beam) * (1f - 0.72f * floor * floor * (3f - 2f * floor))
        // The brightest part leans to white, the darkest to a cold night rather than to grey.
        val white = 0.10f * beam * near
        val rgb = floatArrayOf(tint.red, tint.green, tint.blue)
        val night = floatArrayOf(0.020f, 0.024f, 0.045f)
        var argb = 0xff
        for (c in 0..2) argb = (argb shl 8) or ((night[c] + rgb[c] * light + white).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        px[j * w + i] = argb
    }
    Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}
