package app.orchard.tv

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Base64
import android.view.KeyEvent
import android.view.View
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import app.orchard.tv.system.HomeStatus
import app.orchard.tv.system.NetKind
import app.orchard.tv.system.NetworkStatus
import app.orchard.tv.wallpaper.Images
import app.orchard.tv.ui.wallpaper.WallpaperSheet
import app.orchard.tv.weather.Weather
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import app.orchard.tv.apps.*
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.Effects
import app.orchard.tv.settings.SkyChoice
import app.orchard.tv.ui.control.ControlCenter
import app.orchard.tv.ui.home.*
import app.orchard.tv.update.Updates
import app.orchard.tv.wallpaper.PhoneHotspot
import app.orchard.tv.wallpaper.Wallpapers
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShotsTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app: Application = RuntimeEnvironment.getApplication()

    private fun shot(name: String, waitMs: Long = 2500, settle: Long = 0, keys: List<Int> = emptyList(), last: () -> Unit = {}, after: Long = 0, content: @Composable () -> Unit) {
        lateinit var root: View
        val c = Robolectric.buildActivity(ComponentActivity::class.java)
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread {
            c.setup(); c.get().setContent { root = LocalView.current; content() }; c.windowFocusChanged(true)
        }
        val until = System.currentTimeMillis() + settle
        var t = 0L
        while (t < waitMs || System.currentTimeMillis() < until) { compose.mainClock.advanceTimeBy(100); t += 100; compose.waitForIdle(); Thread.sleep(20) }
        for (k in keys) {
            compose.runOnUiThread { for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) c.get().dispatchKeyEvent(KeyEvent(a, k)) }
            repeat(6) { compose.mainClock.advanceTimeBy(100); compose.waitForIdle(); Thread.sleep(20) }
        }
        compose.runOnUiThread { last() }
        repeat((after / 20).toInt()) { compose.mainClock.advanceTimeBy(20); compose.waitForIdle() }
        val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(b)) }
        val s = b
        val o = ByteArrayOutputStream(); s.compress(Bitmap.CompressFormat.JPEG, 90, o)
        Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP).chunked(4000).forEachIndexed { i, x -> println("SHOT $name $i $x") }
        compose.runOnUiThread { c.close() }
    }

    private fun apps() = listOf(
        "视频" to SystemTile.Media, "相册" to SystemTile.Photos, "应用商店" to SystemTile.Store, "天气" to SystemTile.Weather, "日历" to SystemTile.Calendar, "设置" to SystemTile.Settings,
    ).mapIndexed { i, (n, t) -> AppEntry("a.b$i", n, ComponentName("a.b$i", "X"), true, true, TileArtFactory.forSystem(t)) }

    @Composable private fun Home(list: List<AppEntry>, i: Int) = Box(Modifier.fillMaxSize()) {
        HomeBackground(stageLight(list[i].art.tint, false), null, Rect(68f, 750f, 1852f, 962f), { 0f }, 400f, wallpaper = Wallpapers.AUTO)
        ShelfClock(LocalDateTime.now(), Modifier.offset(56.dp, 72.dp))
        AppStage(list, i, 670.dp, 176.dp, 276.dp) { 1f }
        StatusChips(true, Modifier.align(Alignment.TopEnd).padding(top = 30.dp, end = 110.dp))
        Row(Modifier.offset(56.dp, 395.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) { list.take(5).forEachIndexed { k, a -> MiniTile(a, k == i, Modifier.size(147.dp, 83.dp)) } }
    }

    private fun start() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Shanghai"))
        app.getSharedPreferences("weather", 0).edit().putString("place", "杭州").putString("kind", "PartlyCloudy").putInt("celsius", 5).putBoolean("day", true).putInt("high", 9).putInt("low", 1).putLong("fetched_at", System.currentTimeMillis()).commit()
        AerialSettings.init(app); Wallpapers.init(app); Updates.init(app); Weather.init(app); AerialSettings.chooseEffects(Effects.Full); AerialSettings.chooseShowStatus(true)
    }

    @org.junit.Ignore @Test fun stage() {
        start(); val l = apps(); shot("stage", waitMs = 4500, settle = 4500) { Home(l, 2) }
        val i = mutableStateOf(1); shot("turning", last = { i.value = 2 }, after = 320) { Home(l, i.value) }
    }

    private val d = KeyEvent.KEYCODE_DPAD_DOWN; private val r = KeyEvent.KEYCODE_DPAD_RIGHT; private val u = KeyEvent.KEYCODE_DPAD_UP; private val left = KeyEvent.KEYCODE_DPAD_LEFT
    private fun settings(name: String, vararg keys: Int) { start(); val l = apps(); val show = mutableStateOf(false)
        shot(name, waitMs = 600, last = {}, keys = listOf(0) + keys.toList()) { Home(l, 2)
            androidx.compose.runtime.LaunchedEffect(Unit) { show.value = true }
            WallpaperSheet(visible = show.value, onDismiss = {}, hiddenCount = 0, onHiddenApps = {}, onMotion = {}, onHomeLock = {}, onStartScreensaver = {}, onPin = {}, onKids = {}, homeStatus = HomeStatus.Default, onUpdate = {}) } }
    @org.junit.Ignore @Test fun set1() = settings("set1")
    @org.junit.Ignore @Test fun set2() = settings("set2", d, r, d, d)
    @org.junit.Ignore @Test fun set3() = settings("set3", d, d, r, d, d, r, left, left, r, u)
    @org.junit.Ignore @Test fun set4() = settings("set4", d, d, d, d, d, d)
    @org.junit.Ignore @Test fun set5() = settings("set5", d, d, d, d, r, d, d, d)

    private fun set(vm: HomeViewModel, name: String, v: Any) { val f = HomeViewModel::class.java.getDeclaredField(name + "\$delegate"); f.isAccessible = true; @Suppress("UNCHECKED_CAST") (f.get(vm) as androidx.compose.runtime.MutableState<Any>).value = v }
    private fun home(name: String, builtin: Boolean, at: Long) {
        start(); val vm = HomeViewModel(app)
        if (builtin) Wallpapers.select(Wallpapers.items.first { it.kind.name == "Builtin" }.id) else Wallpapers.select(Wallpapers.AUTO)
        lateinit var root: View; val c = Robolectric.buildActivity(ComponentActivity::class.java); compose.mainClock.autoAdvance = false
        fun go(ms: Long, sleep: Long = 0) { repeat((ms / 20).toInt()) { compose.mainClock.advanceTimeBy(20); compose.waitForIdle(); if (sleep > 0) Thread.sleep(sleep) } }
        compose.runOnUiThread { c.setup(); c.get().setContent { root = LocalView.current; HomeScreen(vm, { _, _ -> }, {}, {}, {}, {}) }; c.windowFocusChanged(true) }
        go(600, 40); compose.runOnUiThread { set(vm, "apps", apps()); set(vm, "loaded", false) }; go(100, 10); compose.runOnUiThread { set(vm, "resumed", true); set(vm, "loaded", true) }; go(4500, 20)
        fun key(k: Int) = compose.runOnUiThread { for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) c.get().dispatchKeyEvent(KeyEvent(a, k)) }
        key(r); go(700, 10); key(r); go(at)
        val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); compose.runOnUiThread { root.draw(Canvas(b)) }
        val s = b; val o = ByteArrayOutputStream(); s.compress(Bitmap.CompressFormat.JPEG, 90, o)
        Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP).chunked(4000).forEachIndexed { i, x -> println("SHOT $name $i $x") }
        compose.runOnUiThread { c.close() }
    }
    @org.junit.Ignore @Test fun homeA() = home("homeA", true, 120)
    @org.junit.Ignore @Test fun homeB() = home("homeB", true, 420)
    @org.junit.Ignore @Test fun homeC() = home("homeC", false, 440)

    private fun setIn(o: Any, name: String, v: Any?) { val f = o.javaClass.getDeclaredField(name + "\$delegate"); f.isAccessible = true; @Suppress("UNCHECKED_CAST") (f.get(o) as androidx.compose.runtime.MutableState<Any?>).value = v }
    private fun page(name: String, wall: String?, right: Int, panel: Boolean = false) {
        start(); val vm = HomeViewModel(app); AerialSettings.chooseShowStatus(false)
        Wallpapers.select(if (wall != null) Wallpapers.items.first { it.kind.name == "Builtin" }.id else Wallpapers.AUTO)
        lateinit var root: View; val c = Robolectric.buildActivity(ComponentActivity::class.java); compose.mainClock.autoAdvance = false
        fun go(ms: Long, sleep: Long = 0) { repeat((ms / 20).toInt()) { compose.mainClock.advanceTimeBy(20); compose.waitForIdle(); if (sleep > 0) Thread.sleep(sleep) } }
        compose.runOnUiThread { c.setup(); c.get().setContent { root = LocalView.current; HomeScreen(vm, { _, _ -> }, {}, {}, {}, {}) }; c.windowFocusChanged(true) }
        go(1500, 40)
        wall?.let { w ->
            val pic = android.graphics.BitmapFactory.decodeStream(javaClass.classLoader!!.getResourceAsStream(w))
            val frost = Images.frost(pic)
            compose.runOnUiThread { setIn(Wallpapers, "backdrop", pic.asImageBitmap()); setIn(Wallpapers, "frosted", frost.asImageBitmap()) }
        }
        compose.runOnUiThread { set(vm, "network", NetworkStatus(NetKind.Wifi)); set(vm, "apps", apps()); set(vm, "loaded", false) }
        go(100, 10); compose.runOnUiThread { set(vm, "resumed", true); set(vm, "loaded", true) }; go(2500, 20)
        fun key(k: Int) = compose.runOnUiThread { for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) c.get().dispatchKeyEvent(KeyEvent(a, k)) }
        repeat(right) { key(r); go(500, 10) }; go(700, 20)
        if (panel) { compose.runOnUiThread { vm.overlay = Overlay.ControlCenter() }; go(1500, 20) }
        val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); compose.runOnUiThread { root.draw(Canvas(b)) }
        val o = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 90, o)
        Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP).chunked(4000).forEachIndexed { i, x -> println("SHOT $name $i $x") }
        compose.runOnUiThread { c.close() }
    }
    @org.junit.Ignore @Test fun pTokyo() = page("tokyo", "tokyo.jpg", 1)
    @org.junit.Ignore @Test fun pCar() = page("car", "car.jpg", 2)
    @org.junit.Ignore @Test fun pBird() = page("bird", "bird.jpg", 0)
    @org.junit.Ignore @Test fun pStage() = page("follow", null, 2)
    @org.junit.Ignore @Test fun pPanel() = page("panel", "meadow.jpg", 1, panel = true)
    @org.junit.Ignore @Test fun pSet() = settings("settings", d, d, r, d)
    @org.junit.Ignore @Test fun pLib() { start(); val l = apps(); shot("library", settle = 15000) { Home(l, 1); MotionLibrarySheet(true, {}, {}) } }

    private val six = intArrayOf(d, d, d, d, d, d)
    @org.junit.Ignore @Test fun phLan() = settings("phlan", *six, r)
    @org.junit.Ignore @Test fun phOn() { setIn(PhoneHotspot, "state", PhoneHotspot.State.On("DIRECT-MO-MOMOTV", "48201937", "http://192.168.49.1:8790/k7m2pq4x/send")); phOwn("phon") }
    @org.junit.Ignore @Test fun phFail() = phOwn("phfail")
    private fun phOwn(name: String) { start()
        val keep = PhoneHotspot.state
        shot(name, waitMs = 600, keys = listOf(0) + six.toList() + listOf(r, r, KeyEvent.KEYCODE_DPAD_CENTER), last = { setIn(PhoneHotspot, "state", if (name == "phon") keep else PhoneHotspot.State.Failed(PhoneHotspot.Why.Unsupported)) }, after = 1500) {
            val show = androidx.compose.runtime.remember { mutableStateOf(false) }; androidx.compose.runtime.LaunchedEffect(Unit) { show.value = true }
            WallpaperSheet(visible = show.value, onDismiss = {}, hiddenCount = 0, onHiddenApps = {}, onMotion = {}, onHomeLock = {}, onStartScreensaver = {}, onPin = {}, onKids = {}, homeStatus = HomeStatus.Default, onUpdate = {}) } }

    private fun sky(name: String, wall: String, right: Int, choice: SkyChoice, kind: String = "Clear", day: Boolean = true, level: Int = 1, first: Long = 4000, frames: Int = 0) {
        start(); AerialSettings.chooseShowStatus(false); AerialSettings.chooseSky(choice)
        app.getSharedPreferences("weather", 0).edit().putString("kind", kind).putBoolean("day", day).putInt("level", level).commit()
        val f = Weather::class.java.getDeclaredField("started"); f.isAccessible = true; f.set(Weather, false); Weather.init(app)
        val vm = HomeViewModel(app)
        Wallpapers.select(Wallpapers.items.first { it.kind.name == "Builtin" }.id)
        lateinit var root: View; val c = Robolectric.buildActivity(ComponentActivity::class.java); compose.mainClock.autoAdvance = false
        fun go(ms: Long, sleep: Long = 0) { repeat((ms / 20).toInt()) { compose.mainClock.advanceTimeBy(20); compose.waitForIdle(); if (sleep > 0) Thread.sleep(sleep) } }
        compose.runOnUiThread { c.setup(); c.get().setContent { root = LocalView.current; HomeScreen(vm, { _, _ -> }, {}, {}, {}, {}) }; c.windowFocusChanged(true) }
        go(1500, 40)
        val pic = android.graphics.BitmapFactory.decodeStream(javaClass.classLoader!!.getResourceAsStream(wall)).copy(Bitmap.Config.ARGB_8888, true)
        if (wall == "meadow.jpg") Images.homeShade.let { s -> Canvas(pic).drawBitmap(s, null, android.graphics.Rect(0, 0, pic.width, pic.height), android.graphics.Paint(2)) }
        compose.runOnUiThread { setIn(Wallpapers, "backdrop", pic.asImageBitmap()); setIn(Wallpapers, "frosted", Images.frost(pic).asImageBitmap()) }
        compose.runOnUiThread { set(vm, "network", NetworkStatus(NetKind.Wifi)); set(vm, "apps", apps()); set(vm, "loaded", false) }
        go(100, 10); compose.runOnUiThread { set(vm, "resumed", true); set(vm, "loaded", true) }; go(2500, 20)
        fun key(k: Int) = compose.runOnUiThread { for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) c.get().dispatchKeyEvent(KeyEvent(a, k)) }
        fun snap(n: String, w: Int, q: Int) {
            val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); compose.runOnUiThread { root.draw(Canvas(b)) }
            val o = ByteArrayOutputStream(); Bitmap.createScaledBitmap(b, w, w * 9 / 16, true).compress(Bitmap.CompressFormat.JPEG, q, o)
            Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP).chunked(4000).forEachIndexed { i, x -> println("SHOT $n $i $x") }
        }
        repeat(right) { key(r); go(500, 10) }; go(first, 5)
        snap(name, 1920, 90)
        for (i in 0 until frames) { if (i == 24 || i == 50) key(r); if (i == 80 || i == 90) key(left); go(60); snap("$name-%03d".format(i), 960, 80) }
        compose.runOnUiThread { c.close() }
    }
    private val S = SkyChoice.Follow
    @Test fun sRain() = sky("srain", "tokyo.jpg", 1, S, "Rain", level = 2, first = 9000, frames = 100)
    @Test fun sSnow() = sky("ssnow", "tokyo.jpg", 2, S, "Snow", first = 9000, frames = 100)
    @Test fun sSun() = sky("ssun", "meadow.jpg", 0, S)
    @Test fun sPart() = sky("spart", "tokyo.jpg", 3, S, "PartlyCloudy")
    @Test fun sStorm() = sky("sstorm", "tokyo.jpg", 4, S, "Thunder", first = 1700)
    @Test fun sFog() = sky("sfog", "meadow.jpg", 1, S, "Fog")
    @Test fun sSun2() = sky("ssun2", "tokyo.jpg", 4, S)
    @Test fun sNight() = sky("snight", "car.jpg", 1, S, "Clear", day = false)
    @Test fun sWave() { AerialSettings.init(app); sky("swave", "car.jpg", 1, SkyChoice.Off, first = 60) }
}
