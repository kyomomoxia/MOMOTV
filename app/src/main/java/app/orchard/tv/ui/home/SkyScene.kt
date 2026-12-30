package app.orchard.tv.ui.home

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import app.orchard.tv.settings.SkyChoice
import app.orchard.tv.weather.WeatherKind
import app.orchard.tv.weather.WeatherNow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What Home shows of the weather, and how hard it falls. */
data class SkyLook(val sky: Sky, val level: Int)

/** The look for [choice] and the reading [now], which is not too old to go by; null for none. */
fun skyLook(choice: SkyChoice, now: WeatherNow?): SkyLook? = when (choice) {
    SkyChoice.Off -> null
    SkyChoice.Rain -> SkyLook(Sky.Rain, 1)
    SkyChoice.Snow -> SkyLook(Sky.Snow, 1)
    SkyChoice.Sun -> SkyLook(Sky.Sun, 1)
    SkyChoice.Follow -> now?.let {
        when (it.kind) {
            WeatherKind.Clear -> SkyLook(if (it.day) Sky.Sun else Sky.Stars, 1)
            WeatherKind.PartlyCloudy -> SkyLook(if (it.day) Sky.SunClouds else Sky.Stars, 1)
            WeatherKind.Cloudy -> SkyLook(Sky.Clouds, 1)
            WeatherKind.Fog -> SkyLook(Sky.Fog, 1)
            WeatherKind.Rain -> SkyLook(Sky.Rain, it.level.coerceIn(0, 2))
            WeatherKind.Snow -> SkyLook(Sky.Snow, it.level.coerceIn(0, 2))
            WeatherKind.Thunder -> SkyLook(Sky.Storm, it.level.coerceIn(1, 2))
        }
    }
}

/**
 * The weather over the wallpaper, under Home's text and tiles. It moves while [moves] and stands
 * still under a panel; about 30 times a second, and 20 with half as much of everything on a TV that
 * is short of power ([light]) or found to fall behind.
 */
@Composable
fun SkyScene(look: SkyLook?, picture: ImageBitmap?, pictureOf: Any?, plate: Rect?, quiet: Rect?, swell: ShelfSwell, moves: Boolean, light: Boolean, alpha: () -> Float) {
    Crossfade(look, animationSpec = tween(1200), label = "sky") { shown ->
        if (shown == null) return@Crossfade
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val dp = LocalDensity.current.density
            val scope = rememberCoroutineScope()
            val engine by produceState<SkyEngine?>(null, shown, w, h, plate, quiet, pictureOf) {
                value = withContext(Dispatchers.Default) {
                    // A picture that is let go of while it is read: clear drops instead.
                    val small = if (shown.sky == Sky.Rain || shown.sky == Sky.Storm) runCatching { picture?.asAndroidBitmap()?.let(::smaller) }.getOrNull() else null
                    SkyEngine(shown.sky, shown.level, w, h, dp, small, plate?.let { RectF(it.left, it.top, it.right, it.bottom) }, quiet?.let { RectF(it.left, it.top, it.right, it.bottom) })
                }.also { e ->
                    e.edgeLift = { swell.at(it) }
                    e.onLand = { x, size -> if (!light && swell.wave.value >= 1f && swell.rise > 0f) scope.launch { swell.ripple(x, 0.55f * size) } }
                }
            }
            var tick by remember { mutableLongStateOf(0L) }
            LaunchedEffect(engine, moves, light) {
                val e = engine ?: return@LaunchedEffect
                if (light) e.thin = true
                if (!moves) return@LaunchedEffect
                var last = 0L
                var late = 0
                var frames = 0
                while (true) {
                    delay(if (e.thin) 42L else 25L)
                    withFrameNanos { t ->
                        val dt = if (last == 0L) 0.033f else (t - last) / 1e9f
                        last = t
                        e.shaking = swell.haste()
                        e.shakingAt = swell.center.value
                        e.shakingHalf = swell.half
                        // After a stall it goes on from where it was.
                        e.step(dt.coerceIn(0.005f, 0.07f))
                        frames++
                        if (dt > 0.066f) late++
                        if (frames == 120) { if (late > 40) e.thin = true; frames = 0; late = 0 }
                        tick = t
                    }
                }
            }
            Canvas(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha(); compositingStrategy = CompositingStrategy.ModulateAlpha }) {
                tick
                if (alpha() > 0.01f) engine?.draw(drawContext.canvas.nativeCanvas)
            }
        }
    }
}

/** [src] small enough for a drop to read from, in memory it can read. */
private fun smaller(src: Bitmap): Bitmap {
    val soft = if (android.os.Build.VERSION.SDK_INT >= 26 && src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) else src
    val out = Bitmap.createScaledBitmap(soft, 480, 480 * soft.height / soft.width, true)
    if (soft !== src && soft !== out) soft.recycle()
    return out
}
