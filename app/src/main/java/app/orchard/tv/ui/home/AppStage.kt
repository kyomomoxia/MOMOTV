package app.orchard.tv.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.orchard.tv.apps.AppEntry
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.ui.theme.LocalReducedMotion
import app.orchard.tv.ui.theme.Motion
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * MOMOTV's own wallpaper ("follow the app"): the app in focus stands large on a stage beside the
 * clock, its neighbours turned away behind it, and the light behind everything takes its colour.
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

    Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha(); compositingStrategy = CompositingStrategy.ModulateAlpha }) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(centerX.toPx(), centerY.toPx())
            val r = tileW.toPx() * 1.35f
            drawCircle(Brush.radialGradient(0f to tint.copy(alpha = 0.55f), 0.45f to tint.copy(alpha = 0.22f), 1f to Color.Transparent, center = c, radius = r), r, c)
            // The light it throws on the floor.
            val floor = Offset(c.x, c.y + tileH.toPx() * 0.62f)
            scale(1f, 0.16f, floor) {
                val f = tileW.toPx() * 0.8f
                drawCircle(Brush.radialGradient(0f to tint.copy(alpha = 0.6f), 1f to Color.Transparent, center = floor, radius = f), f, floor)
            }
        }
        for (i in (front - 2).coerceAtLeast(0)..(front + 2).coerceAtMost(apps.lastIndex)) key(apps[i].key) {
            val app = apps[i]
            val place = Modifier.offset(centerX - tileW / 2, centerY - tileH / 2)
            // Its reflection: only for the one in front, and not on a TV short of GPU.
            if (i == front && !lite) MiniTile(
                app, false,
                place.offset(y = tileH * 1.045f).size(tileW, tileH)
                    .graphicsLayer {
                        val d = i - at.value
                        translationX = d * size.width * 0.66f
                        this.alpha = (0.34f * (1f - abs(d) * 2f)).coerceIn(0f, 1f)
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
                    val d = i - at.value
                    val away = abs(d)
                    val s = 1f - 0.36f * away.coerceAtMost(1f) - 0.1f * (away - 1f).coerceIn(0f, 1f)
                    scaleX = s
                    scaleY = s
                    // The nearest one steps well aside, those after it close up behind.
                    translationX = (if (away <= 1f) d * 0.66f else (if (d > 0) 1 else -1) * (0.66f + 0.24f * (away - 1f))) * size.width
                    rotationY = -d.coerceIn(-1f, 1f) * 28f
                    cameraDistance = 14f * density
                    transformOrigin = TransformOrigin.Center
                    this.alpha = (1f - 0.45f * away.coerceAtMost(1f) - 0.55f * (away - 1f).coerceAtLeast(0f)).coerceIn(0f, 1f)
                },
                corner = 20.dp,
            )
        }
    }
}
