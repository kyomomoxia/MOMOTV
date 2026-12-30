package app.orchard.tv.wallpaper

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MotionLibraryTest {
    private val sha = "a".repeat(64)
    private fun item(
        id: String = "lake", category: String = "scenery", film: String = "lake.mp4", poster: String = "lake.jpg",
        bytes: Long = 1000, sha256: String = sha, zh: String = "湖", more: String = "",
    ) = """{"id":"$id","category":"$category","zh":"$zh","en":"Lake","film":"$film","poster":"$poster","bytes":$bytes,"sha256":"$sha256","posterSha256":"$sha"$more}"""
    private fun index(vararg items: String) =
        """{"categories":[{"key":"scenery","zh":"风景","en":"Scenery"},{"key":"cars","zh":"跑车","en":"Cars"}],"items":[${items.joinToString(",")}]}"""

    @Test fun namesFollowTheLanguage() {
        val zh = MotionLibrary.parse(index(item()), zh = true)
        assertEquals("湖", zh.items.single().name)
        assertEquals("风景", zh.categories.single().name)
        assertEquals("Lake", MotionLibrary.parse(index(item()), zh = false).items.single().name)
    }

    @Test fun emptyCategoriesAreNotShown() =
        assertEquals(listOf("scenery"), MotionLibrary.parse(index(item()), true).categories.map { it.key })

    @Test fun aBadEntryDoesNotTakeTheRestWithIt() {
        val bad = arrayOf(
            item(id = "a", film = "../../evil.mp4"), item(id = "b", film = "https://x.y/z.mp4"), item(id = "c", poster = "p.png"),
            item(id = "d", sha256 = "short"), item(id = "e", bytes = 0), item(id = "f", bytes = 1L shl 40), item(id = "G"),
            item(id = "h", zh = ""), item(id = "i", category = "unknown"), "null", "7",
        )
        assertEquals(listOf("lake", "h"), MotionLibrary.parse(index(item(), *bad, item()), zh = false).items.map { it.id })
        assertEquals(listOf("lake"), MotionLibrary.parse(index(*bad, item()), zh = true).items.map { it.id })
    }

    @Test fun creditOnlyWhereGiven() {
        assertNull(MotionLibrary.parse(index(item()), true).items.single().credit)
        assertEquals("© Blender Foundation", MotionLibrary.parse(index(item(more = ""","credit":"© Blender Foundation"""")), true).items.single().credit)
    }

    @Test fun otherBranchesAndFourK() {
        val sha = "a".repeat(64)
        val it = MotionLibrary.parse(index(item(more = ""","ref":"wall-1","uhd":{"film":"lake-4k.mp4","bytes":9,"sha256":"$sha"}""")), true).items.single()
        assertEquals("wall-1", it.ref)
        assertEquals("lake-4k.mp4", it.uhd?.name)
        assertEquals("main", MotionLibrary.parse(index(item()), true).items.single().ref)
        assertEquals(0, MotionLibrary.parse(index(item(more = ""","ref":"../x"""")), true).items.size)
        assertNull(MotionLibrary.parse(index(item(more = ""","uhd":{"film":"/etc/x.mp4","bytes":9,"sha256":"$sha"}""")), true).items.single().uhd)
    }

    @Test fun somethingElseIsNotAList() {
        assertThrows(org.json.JSONException::class.java) { MotionLibrary.parse("<html>", true) }
    }

    /** The list the TVs read: every entry in it must be one the app takes. */
    @Test fun theRealListIsWhole() {
        val file = listOf(File("wallpapers/index.json"), File("../wallpapers/index.json")).first { it.isFile }
        val text = file.readText()
        val listed = org.json.JSONObject(text).getJSONArray("items").length()
        assertTrue(listed > 0)
        for (zh in listOf(true, false)) assertEquals(listed, MotionLibrary.parse(text, zh).items.size)
    }
}
