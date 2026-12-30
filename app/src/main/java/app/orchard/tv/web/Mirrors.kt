package app.orchard.tv.web

import android.content.Context
import app.orchard.tv.update.LegacyUpdateTls
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The ways to MOMOTV's files. They all serve the same public GitHub repository; which of them works
 * from a home in China changes from month to month and from one network to the next, so none is
 * relied on: small files are asked of all at once, and the quickest to answer is used for the big ones.
 *
 * [Mirror.trusted]: run by GitHub or jsDelivr themselves. The others are run by strangers, and serve
 * only what is checked after the download: an APK by its signature, a film or picture by its hash.
 */
object Mirrors {
    private const val REPO = "kyomomoxia/MOMOTV"
    /** The branch the release build publishes the newest APKs, version.txt and notes.json to. */
    const val DIST = "dist"
    const val MAIN = "main"

    class Mirror(val name: String, val trusted: Boolean, private val at: (ref: String, path: String) -> String?) {
        fun url(ref: String, path: String): String? = at(ref, path)
        override fun toString() = name
    }

    private fun jsdelivr(host: String, trusted: Boolean = true) =
        Mirror(host, trusted) { ref, path -> "https://$host/gh/$REPO@$ref/$path" }

    val all = listOf(
        jsdelivr("cdn.jsdmirror.com", trusted = false),
        jsdelivr("testingcf.jsdelivr.net"),
        jsdelivr("fastly.jsdelivr.net"),
        jsdelivr("gcore.jsdelivr.net"),
        jsdelivr("cdn.jsdelivr.net"),
        Mirror("raw.githubusercontent.com", true) { ref, path -> "https://raw.githubusercontent.com/$REPO/$ref/$path" },
        Mirror("github.com", true) { ref, path -> if (ref == DIST) "https://github.com/$REPO/releases/latest/download/$path" else null },
        Mirror("gh-proxy.com", false) { ref, path -> "https://gh-proxy.com/https://raw.githubusercontent.com/$REPO/$ref/$path" },
    )

    /** Those that answered last, the quickest first. */
    @Volatile private var quickest: List<Mirror> = emptyList()

    /** Every mirror, the ones known to answer first. */
    fun ordered(): List<Mirror> = quickest + (all - quickest.toSet())

    class Reply<T>(val mirror: Mirror, val value: T)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Asks [mirrors] all at once and returns what came, in the order it came: once one has
     * answered, the others get [graceMs] more. A mirror's copy may be hours old, so the caller picks
     * the newest of them rather than the first. Those still hanging are left behind.
     */
    suspend fun <T : Any> gather(
        mirrors: List<Mirror> = all,
        graceMs: Long = 2_500,
        timeoutMs: Long = 15_000,
        read: suspend (Mirror) -> T,
    ): List<Reply<T>> {
        val answers = Channel<Result<Reply<T>>>(Channel.UNLIMITED)
        val jobs = mirrors.map { m -> scope.launch { answers.trySend(runCatching { Reply(m, read(m)) }) } }
        val got = ArrayList<Reply<T>>()
        var left = mirrors.size
        suspend fun next() { answers.receive().onSuccess { got += it }; left-- }
        try {
            withTimeoutOrNull(timeoutMs) {
                while (left > 0 && got.isEmpty()) next()
                withTimeoutOrNull(graceMs) { while (left > 0) next() }
            }
        } finally {
            jobs.forEach { it.cancel() }
        }
        if (got.isNotEmpty()) quickest = got.map { it.mirror }
        return got
    }

    // ---- Reading ----

    suspend fun open(context: Context, url: String, read: suspend (InputStream) -> Unit) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            LegacyUpdateTls.configure(context.applicationContext, c)
            c.connectTimeout = 8_000
            c.readTimeout = 15_000
            if (c.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${c.responseCode}")
            c.inputStream.use { read(it) }
        } finally {
            c.disconnect()
        }
    }

    suspend fun bytes(context: Context, url: String, max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        open(context, url) { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                if (out.size() + n > max) throw IOException("over $max bytes")
                out.write(buffer, 0, n)
            }
        }
        return out.toByteArray()
    }
}
