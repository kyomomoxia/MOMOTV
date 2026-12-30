package app.orchard.tv.wallpaper

import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneHotspotTest {
    @Test fun theCodeJoinsTheWifi() =
        assertEquals("WIFI:T:WPA;S:DIRECT-MO-MOMOTV;P:12345678;;", PhoneHotspot.wifiCode("DIRECT-MO-MOMOTV", "12345678"))

    /** Firmwares name the group after the TV, with whatever is in its name. */
    @Test fun marksOfTheCodeItselfAreEscaped() =
        assertEquals("""WIFI:T:WPA;S:DIRECT-x\;客厅\:1;P:a\\b\"\,c;;""", PhoneHotspot.wifiCode("DIRECT-x;客厅:1", "a\\b\",c"))

    @Test fun arrivingFollowsTheFilm() {
        val input = PhoneInbox.watch(ByteArrayInputStream(ByteArray(1000)), 1000, "cat.mp4")
        assertEquals(0f, PhoneInbox.arriving!!.fraction)
        input.read(ByteArray(500), 0, 500)
        assertEquals(0.5f, PhoneInbox.arriving!!.fraction)
        PhoneInbox.done("cat.mp4", true)
        assertNull(PhoneInbox.arriving)
        assertEquals("cat.mp4" to true, PhoneInbox.last)
    }

    /** The page opens from the TV alone, on a phone with no internet: it may load nothing from elsewhere. */
    @Test fun theSendPageNeedsNothingElse() {
        val page = listOf(File("src/main/assets/web/send.html"), File("app/src/main/assets/web/send.html")).first { it.isFile }.readText()
        assertTrue(!Regex("""(src|href)=["'](https?:)?//|@import|url\(""").containsMatchIn(page))
    }
}
