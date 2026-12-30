package app.orchard.phone

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Base64
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import java.io.ByteArrayOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-w400dp-h860dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhoneShots {
    @get:Rule val compose = createEmptyComposeRule()
    private fun shot(name: String) {
        lateinit var root: View
        val c = Robolectric.buildActivity(ComponentActivity::class.java)
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { c.setup(); c.get().setContent { root = LocalView.current; PhoneScreen({}, {}) }; c.windowFocusChanged(true) }
        repeat(40) { compose.mainClock.advanceTimeBy(50); compose.waitForIdle() }
        val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); compose.runOnUiThread { root.draw(Canvas(b)) }
        val o = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 90, o)
        Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP).chunked(4000).forEachIndexed { i, x -> println("SHOT $name $i $x") }
        compose.runOnUiThread { c.close() }
    }
    private fun tvs() { Phone.tvs.clear(); Phone.tvs += Tv("192.168.1.23", "客厅的小米电视", adb = true, momo = "0.6.0"); Phone.tvs += Tv("192.168.1.41", "卧室电视", adb = true); Phone.tvs += Tv("192.168.1.57", "书房的 TCL 电视") }
    @Test fun home() { tvs(); Phone.page = Phone.Page.Home; shot("phome") }
    @Test fun empty() { Phone.tvs.clear(); Phone.page = Phone.Page.Home; shot("pempty") }
    @Test fun one() { tvs(); Phone.page = Phone.Page.OneTv("192.168.1.23"); shot("pone") }
    @Test fun off() { tvs(); Phone.page = Phone.Page.OneTv("192.168.1.57"); shot("poff") }
    @Test fun work() { Phone.work = Phone.Work(listOf(Stage.Connect, Stage.Allow, Stage.Download, Stage.Send, Stage.Install, Stage.Setup), true) {}.apply { stage = Stage.Send; fraction = 0.62f }; Phone.page = Phone.Page.Working; shot("pwork") }
    @Test @Config(sdk = [34], qualifiers = "zh-w400dp-h860dp-port-night-xhdpi") fun bad() { Phone.work = Phone.Work(listOf(Stage.Connect, Stage.Allow, Stage.Download, Stage.Send, Stage.Install, Stage.Setup), true) {}.apply { stage = Stage.Allow; trouble = R.string.e_denied }; Phone.page = Phone.Page.Working; shot("pbad") }
}
