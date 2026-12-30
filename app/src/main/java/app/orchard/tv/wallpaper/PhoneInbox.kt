package app.orchard.tv.wallpaper

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.FilterInputStream
import java.io.InputStream

/** What a phone is sending just now and what came last, for the TV's phone page. Written on the server's threads. */
object PhoneInbox {
    class Arriving(val name: String, val fraction: Float)

    var arriving by mutableStateOf<Arriving?>(null); private set

    /** The last one in: its name, and whether it was kept. */
    var last by mutableStateOf<Pair<String, Boolean>?>(null); private set

    fun forget() { last = null }

    /** Something came that is no picture: the page has nothing to say of it. */
    fun over() { arriving = null }

    fun done(name: String, kept: Boolean) {
        arriving = null
        last = name to kept
    }

    /** [input], telling how far it has come; no more than a hundred times. */
    fun watch(input: InputStream, length: Long, name: String): InputStream {
        arriving = Arriving(name, 0f)
        return object : FilterInputStream(input) {
            var read = 0L
            var shown = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { n ->
                if (n > 0 && length > 0) {
                    read += n
                    val percent = (read * 100 / length).toInt()
                    if (percent != shown) { shown = percent; arriving = Arriving(name, percent / 100f) }
                }
            }
        }
    }
}
