package app.orchard.tv.ui.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import app.orchard.tv.settings.SkyChoice
import app.orchard.tv.weather.Weather
import app.orchard.tv.weather.WeatherKind
import app.orchard.tv.weather.WeatherNow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SkyEngineTest {
    private fun engine(sky: Sky, shelf: RectF? = RectF(34f, 375f, 926f, 498f)) =
        SkyEngine(sky, 2, 960, 540, 1f, Bitmap.createBitmap(48, 27, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }, shelf, RectF(40f, 60f, 440f, 280f))

    private fun lit(b: Bitmap, top: Int, bottom: Int): Int {
        var n = 0
        for (y in top until bottom step 3) for (x in 60 until 900 step 3) if (Color.alpha(b.getPixel(x, y)) > 8) n++
        return n
    }

    /** Every look runs for two minutes, thinned halfway, with and without a shelf, and shows something. */
    @Test fun everySkyRuns() = Sky.entries.forEach { sky ->
        for (shelf in listOf(RectF(34f, 375f, 926f, 498f), null)) {
            val e = engine(sky, shelf)
            repeat(3600) { if (it == 1800) e.thin = true; e.step(0.033f) }
            val b = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
            e.draw(Canvas(b))
            assertTrue("$sky shows nothing", lit(b, 0, 375) > 5)
        }
    }

    /** Rain and snow end at the shelf's edge: the tiles stay clear. */
    @Test fun shelfStaysDry() = listOf(Sky.Rain, Sky.Snow).forEach { sky ->
        val e = engine(sky)
        repeat(900) { e.step(0.033f) }
        val b = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
        e.draw(Canvas(b))
        assertEquals("$sky", 0, lit(b, 402, 498))
    }

    @Test fun looksFollowTheWeather() {
        fun at(kind: WeatherKind, day: Boolean = true, level: Int = 1) = skyLook(SkyChoice.Follow, WeatherNow(3, kind, day, level = level))
        assertEquals(SkyLook(Sky.Rain, 2), at(WeatherKind.Rain, level = 2))
        assertEquals(SkyLook(Sky.Snow, 0), at(WeatherKind.Snow, level = 0))
        assertEquals(Sky.Sun, at(WeatherKind.Clear)?.sky)
        assertEquals(Sky.Stars, at(WeatherKind.Clear, day = false)?.sky)
        assertNull(skyLook(SkyChoice.Follow, null))
        assertNull(skyLook(SkyChoice.Off, WeatherNow(3, WeatherKind.Rain, true)))
        assertEquals(Sky.Snow, skyLook(SkyChoice.Snow, null)?.sky)
        assertEquals(listOf(0, 1, 2, 0, 2), listOf(61, 63, 65, 71, 99).map(Weather::levelOf))
    }
}
