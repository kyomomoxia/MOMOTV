package app.orchard.tv.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import android.util.LruCache
import app.orchard.tv.web.Mirrors
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * MOMOTV's online library of moving wallpapers: a list, a picture and a film for each, on the web.
 * Nothing of it ships in the APK and looking keeps nothing on the TV: pictures are held in memory,
 * and the film being tried is a cache file that goes when its page closes. Only one the owner sets
 * as the wallpaper stays, among their own videos ([ScreensaverVideos]), and is deleted like them.
 *
 * The list is `wallpapers/index.json` in the repository; wallpapers/README.md says what may go in.
 */
object MotionLibrary {
    private const val TAG = "MomoMotion"

    private const val FOLDER = "wallpapers/"
    private const val MAX_INDEX_BYTES = 256 * 1024
    private const val MAX_POSTER_BYTES = 512 * 1024
    private const val MAX_FILM_BYTES = 80L * 1024 * 1024
    private const val INDEX_FRESH_MS = 30 * 60_000L

    class Category(val key: String, val name: String)

    class Item(
        val id: String,
        val category: String,
        val name: String,
        val film: String,
        val poster: String,
        val bytes: Long,
        val sha256: String,
        val posterSha256: String,
        /** Who made it, where its licence asks for that to be shown. */
        val credit: String?,
        /**
         * The branch its files are on. jsDelivr, the way that works best from China, serves nothing of a
         * branch over 50 MB, so the films are spread over several (wallpapers/README.md).
         */
        val ref: String = Mirrors.MAIN,
        /** The same film in 4K, for a TV that plays it. */
        val uhd: Film? = null,
    )

    class Film(val name: String, val bytes: Long, val sha256: String)

    /** [rev] goes up with every change: mirrors can be hours behind each other. */
    class Index(val categories: List<Category>, val items: List<Item>, val rev: Int = 0)

    private val ID = Regex("[a-z0-9][a-z0-9-]{0,47}")
    private val FILM = Regex("[a-z0-9][a-z0-9-]{0,60}\\.mp4")
    private val POSTER = Regex("[a-z0-9][a-z0-9-]{0,60}\\.jpg")
    private val SHA = Regex("[0-9a-f]{64}")
    private val REF = Regex("wall-[0-9]{1,3}")

    /**
     * Reads the list. An entry with anything unexpected in it is left out rather than failing the
     * rest, as are categories with nothing to show, so an empty one never appears on the TV.
     */
    internal fun parse(text: String, zh: Boolean): Index {
        val root = JSONObject(text)
        fun JSONObject.name() = optString(if (zh) "zh" else "en").ifBlank { optString("zh") }.trim().take(24)
        val items = buildList<Item> {
            val list = root.getJSONArray("items")
            for (i in 0 until list.length()) {
                val o = list.optJSONObject(i) ?: continue
                val item = Item(
                    id = o.optString("id"), category = o.optString("category"), name = o.name(),
                    film = o.optString("film"), poster = o.optString("poster"),
                    bytes = o.optLong("bytes"), sha256 = o.optString("sha256"), posterSha256 = o.optString("posterSha256"),
                    credit = o.optString("credit").trim().take(80).ifEmpty { null },
                    ref = o.optString("ref").ifEmpty { Mirrors.MAIN },
                    uhd = o.optJSONObject("uhd")?.let { Film(it.optString("film"), it.optLong("bytes"), it.optString("sha256")) }
                        ?.takeIf { FILM.matches(it.name) && SHA.matches(it.sha256) && it.bytes in 1..MAX_FILM_BYTES },
                )
                if (ID.matches(item.id) && FILM.matches(item.film) && POSTER.matches(item.poster) && SHA.matches(item.sha256) && SHA.matches(item.posterSha256) &&
                    item.bytes in 1..MAX_FILM_BYTES && item.name.isNotEmpty() && none { it.id == item.id } &&
                    (item.ref == Mirrors.MAIN || REF.matches(item.ref))
                ) add(item)
            }
        }
        val categories = buildList<Category> {
            val list = root.getJSONArray("categories")
            for (i in 0 until list.length()) {
                val o = list.optJSONObject(i) ?: continue
                val c = Category(o.optString("key"), o.name())
                if (c.name.isNotEmpty() && items.any { it.category == c.key } && none { it.key == c.key }) add(c)
            }
        }
        return Index(categories, items.filter { item -> categories.any { it.key == item.category } }, root.optInt("rev"))
    }

    @Volatile private var cached: Index? = null
    @Volatile private var cachedAt = 0L
    @Volatile private var cachedZh = false
    private val posters = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** The list, read again after half an hour. Null when it cannot be reached. */
    suspend fun index(context: Context): Index? = withContext(Dispatchers.IO) {
        val zh = Locale.getDefault().language == "zh"
        val now = SystemClock.elapsedRealtime()
        cached?.takeIf { cachedZh == zh && now - cachedAt < INDEX_FRESH_MS }?.let { return@withContext it }
        // The list says what is shown, so only from mirrors that can be believed; the rest is checked against it.
        Mirrors.gather(Mirrors.all.filter { it.trusted && it.url(Mirrors.MAIN, FOLDER) != null }) { m ->
            parse(Mirrors.bytes(context, m.url(Mirrors.MAIN, FOLDER + "index.json")!!, MAX_INDEX_BYTES).decodeToString(), zh)
        }.map { it.value }.maxByOrNull { it.rev }
            ?.also { cached = it; cachedAt = now; cachedZh = zh }
            ?: cached
    }

    suspend fun poster(context: Context, item: Item): Bitmap? {
        posters.get(item.poster)?.let { return it }
        return withContext(Dispatchers.IO) {
            fromAny(item.ref, item.poster) { url ->
                val data = Mirrors.bytes(context, url, MAX_POSTER_BYTES)
                if (hex(MessageDigest.getInstance("SHA-256").digest(data)) != item.posterSha256) throw IOException("not the picture listed")
                BitmapFactory.decodeByteArray(data, 0, data.size) ?: throw IOException("not a picture")
            }?.also { posters.put(item.poster, it) }
        }
    }

    private fun directory(context: Context) = File(context.cacheDir, "motion")

    /** The film tried goes when the library closes. */
    suspend fun clearTried(context: Context) {
        withContext(Dispatchers.IO) { directory(context).deleteRecursively() }
    }

    /**
     * Fetches [item]'s film to try it: whole first, so that it loops without a wait and setting it
     * afterwards takes no second download. [onProgress] from 0 to 1. Null when no address delivers
     * the very film the list names.
     */
    suspend fun fetch(context: Context, item: Item, onProgress: (Float) -> Unit): File? = withContext(Dispatchers.IO) {
        val hd = Film(item.film, item.bytes, item.sha256)
        val uhd = item.uhd?.takeIf { AerialQuality.Uhd in AerialFormats.supported(context) }
        (if (uhd != null) fetch(context, item, uhd, onProgress) else null) ?: fetch(context, item, hd, onProgress)
    }

    private suspend fun fetch(context: Context, item: Item, film: Film, onProgress: (Float) -> Unit): File? {
        val dir = directory(context)
        // One at a time: looking through the library must not fill the TV.
        dir.listFiles()?.forEach { if (it.name != film.name) it.delete() }
        val file = File(dir, film.name)
        if (file.length() == film.bytes) return file
        dir.mkdirs()
        if (dir.usableSpace < film.bytes + 32L * 1024 * 1024) {
            Log.w(TAG, "no room to try ${item.id}")
            return null
        }
        val part = File(dir, film.name + ".part")
        try {
            return fromAny(item.ref, film.name) { url ->
                val digest = MessageDigest.getInstance("SHA-256")
                var done = 0L
                part.outputStream().use { out ->
                    Mirrors.open(context, url) { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            done += n
                            if (done > film.bytes) throw IOException("longer than listed")
                            out.write(buffer, 0, n)
                            digest.update(buffer, 0, n)
                            onProgress(done.toFloat() / film.bytes)
                        }
                    }
                }
                val sum = hex(digest.digest())
                if (done != film.bytes || sum != film.sha256) throw IOException("not the film listed ($done bytes)")
                if (!part.renameTo(file)) throw IOException("could not keep the film")
                file
            }
        } finally {
            part.delete()
        }
    }

    /** What was downloaded before, by the library's id. */
    suspend fun installed(context: Context): Map<String, ScreensaverVideo> = withContext(Dispatchers.IO) {
        ScreensaverVideos.all(context).mapNotNull { v -> v.library?.let { it to v } }.toMap()
    }

    /** Keeps the film that was tried and makes it the wallpaper. False when the TV has no room or cannot read it. */
    suspend fun use(context: Context, item: Item, tried: File?): Boolean {
        val video = installed(context)[item.id]
            ?: withContext(Dispatchers.IO) { tried?.let { ScreensaverVideos.add(context, it, item.name + ".mp4", library = item.id) } }
            ?: return false
        withContext(Dispatchers.Main) {
            Wallpapers.videosChanged()
            Wallpapers.select(Wallpapers.VIDEO_PREFIX + video.id)
        }
        return true
    }

    suspend fun remove(context: Context, video: ScreensaverVideo) {
        withContext(Dispatchers.IO) { ScreensaverVideos.delete(context, video.id) }
        withContext(Dispatchers.Main) { Wallpapers.videosChanged() }
    }

    // ---- The web ----

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    /** One mirror after the other, the quickest to have answered first. */
    private suspend fun <T : Any> fromAny(ref: String, name: String, read: suspend (String) -> T): T? {
        for (mirror in Mirrors.ordered()) {
            val url = mirror.url(ref, FOLDER + name) ?: continue
            try {
                return read(url)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "could not read $url", e)
            }
        }
        return null
    }
}
