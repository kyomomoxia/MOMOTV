package app.orchard.tv.web

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MirrorsTest {
    private fun mirror(name: String) = Mirrors.Mirror(name, true) { ref, path -> "https://$name/$ref/$path" }

    @Test fun oneDeadMirrorHoldsNobodyUp() = runBlocking {
        val began = System.nanoTime()
        val got = Mirrors.gather(listOf(mirror("dead"), mirror("refuses"), mirror("slow"), mirror("quick")), graceMs = 200) {
            when (it.name) {
                "dead" -> { delay(60_000); "never" }
                "refuses" -> error("HTTP 403")
                "slow" -> { delay(80); "old" }
                else -> "new"
            }
        }
        assertEquals(listOf("quick", "slow"), got.map { it.mirror.name })
        assertTrue((System.nanoTime() - began) / 1e6 < 5_000)
        // The next big download starts with the one that was quickest.
        assertEquals("quick", Mirrors.ordered().first().name)
        assertEquals(Mirrors.all.size + 2, Mirrors.ordered().size)
    }

    @Test fun nobodyAnswers() = runBlocking {
        assertTrue(Mirrors.gather(listOf(mirror("a"), mirror("b")), timeoutMs = 300) { if (it.name == "a") error("no") else { delay(60_000); 1 } }.isEmpty())
    }

    @Test fun everyMirrorIsHttpsAndOurs() {
        for (m in Mirrors.all) for (ref in listOf(Mirrors.DIST, Mirrors.MAIN)) {
            val url = m.url(ref, "version.txt") ?: continue
            assertTrue(url, url.startsWith("https://") && "kyomomoxia/MOMOTV" in url && url.endsWith("/version.txt"))
        }
        // Releases hold no wallpapers.
        assertNull(Mirrors.all.single { it.name == "github.com" }.url(Mirrors.MAIN, "x"))
        assertFalse(Mirrors.all.single { it.name == "gh-proxy.com" }.trusted)
    }
}
