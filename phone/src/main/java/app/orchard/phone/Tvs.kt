package app.orchard.phone

import android.content.Context
import android.net.wifi.WifiManager
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** A TV on the home network. */
data class Tv(
    val ip: String,
    val name: String? = null,
    /** ADB debugging answers: the phone can install on it. */
    val adb: Boolean = false,
    /** MOMOTV runs on it; its version where it says so (0.6.0 on), else empty. */
    val momo: String? = null,
)

/** Finds TVs: every address of the home network is asked for ADB and MOMOTV, and TVs that announce themselves (as they do for casting) give their name. */
object Tvs {
    const val ADB = 5555
    const val MOMO = 8790

    /** This phone's addresses on a home network or its own hotspot. */
    fun ownAddresses(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { n -> n.isUp && !n.isLoopback && !n.isPointToPoint && NOT_HOME.none { n.name.startsWith(it) } }
            .flatMap { it.inetAddresses.toList() }
            .filter { it is Inet4Address && it.isSiteLocalAddress }
            .mapNotNull { it.hostAddress }
    }.getOrDefault(emptyList())

    /** Mobile data and VPN tunnels: never where the TV is. */
    private val NOT_HOME = listOf("rmnet", "ccmni", "tun", "ppp", "dummy", "v4-", "clat", "pdp")

    /** [found] hears of each TV as it turns up and again as more is known of it. */
    suspend fun search(context: Context, found: (Tv) -> Unit) = coroutineScope {
        val own = ownAddresses()
        val known = java.util.concurrent.ConcurrentHashMap<String, Tv>()
        fun learn(ip: String, more: (Tv) -> Tv) {
            if (ip in own) return
            val tv = synchronized(known) { more(known[ip] ?: Tv(ip)).also { known[ip] = it } }
            found(tv)
        }
        launch(Dispatchers.IO) { announced(context) { ip, name -> learn(ip) { it.copy(name = name) } } }
        val gate = Semaphore(56)
        own.map { it.substringBeforeLast('.') }.distinct().flatMap { net -> (1..254).map { "$net.$it" } }.filter { it !in own }.map { ip ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    if (opens(ip, ADB)) learn(ip) { it.copy(adb = true) }
                    if (opens(ip, MOMO)) hello(ip)?.let { (version, model) -> learn(ip) { it.copy(momo = version, name = it.name ?: model) } }
                }
            }
        }.awaitAll()
    }

    /** What is at [ip] just now. */
    suspend fun look(ip: String): Tv = withContext(Dispatchers.IO) {
        val adb = async { opens(ip, ADB, 1500) }
        val momo = async { if (opens(ip, MOMO, 1500)) hello(ip) else null }
        val m = momo.await()
        Tv(ip, m?.second, adb.await(), m?.first)
    }

    private fun opens(ip: String, port: Int, ms: Int = 450): Boolean =
        runCatching { Socket().use { it.connect(InetSocketAddress(ip, port), ms) } }.isSuccess

    /** MOMOTV's version and the TV's model; an empty version for one before 0.6.0, null for something else on the port. */
    private fun hello(ip: String): Pair<String, String?>? = runCatching {
        val c = URL("http://$ip:$MOMO/hello").openConnection() as HttpURLConnection
        c.connectTimeout = 1500
        c.readTimeout = 2500
        try {
            when (c.responseCode) {
                200 -> JSONObject(c.inputStream.bufferedReader().use { it.readText().take(2000) }).takeIf { it.optString("app") == "MOMOTV" }
                    ?.let { it.optString("version") to it.optString("tv").ifBlank { null } }
                404 -> if (c.errorStream?.bufferedReader()?.use { it.readText().take(50) } == "Not found") "" to null else null
                else -> null
            }
        } finally { c.disconnect() }
    }.getOrNull()

    /** TVs answer a search for something that plays media with where their description is, which holds their name. */
    private fun announced(context: Context, named: (String, String) -> Unit) {
        val lock = runCatching { context.applicationContext.getSystemService(WifiManager::class.java)?.createMulticastLock("momo")?.apply { acquire() } }.getOrNull()
        try {
            DatagramSocket().use { s ->
                s.soTimeout = 700
                val ask = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n".toByteArray()
                val to = InetAddress.getByName("239.255.255.250")
                val seen = HashSet<String>()
                val until = System.currentTimeMillis() + 4500
                repeat(2) { runCatching { s.send(DatagramPacket(ask, ask.size, to, 1900)) } }
                val buffer = ByteArray(2048)
                while (System.currentTimeMillis() < until) {
                    val p = DatagramPacket(buffer, buffer.size)
                    try { s.receive(p) } catch (e: SocketTimeoutException) { continue }
                    val ip = p.address.hostAddress ?: continue
                    val at = locationOf(String(p.data, 0, p.length)) ?: continue
                    // Its own page only, once.
                    if (runCatching { URL(at).host }.getOrNull() != ip || !seen.add(ip)) continue
                    val name = runCatching {
                        val c = URL(at).openConnection() as HttpURLConnection
                        c.connectTimeout = 1500
                        c.readTimeout = 1500
                        try { nameOf(c.inputStream.bufferedReader().use { r -> CharArray(8000).let { b -> String(b, 0, r.read(b).coerceAtLeast(0)) } }) } finally { c.disconnect() }
                    }.getOrNull() ?: continue
                    named(ip, name)
                }
            }
        } catch (e: java.io.IOException) {
            // No network to ask on.
        } finally {
            runCatching { lock?.release() }
        }
    }

    internal fun locationOf(reply: String): String? =
        reply.lineSequence().firstOrNull { it.startsWith("location:", ignoreCase = true) }?.substringAfter(':')?.trim()?.takeIf { it.startsWith("http://") }

    internal fun nameOf(xml: String): String? =
        Regex("<friendlyName>([^<]{1,80})</friendlyName>").find(xml)?.groupValues?.get(1)?.trim()
            ?.replace("&lt;", "<")?.replace("&gt;", ">")?.replace("&quot;", "\"")?.replace("&apos;", "'")?.replace("&#39;", "'")?.replace("&amp;", "&")?.ifBlank { null }

    /** [text] as an IPv4 address, or null. */
    internal fun address(text: String): String? = text.trim().replace('。', '.').split('.')
        .takeIf { p -> p.size == 4 && p.all { x -> x.length in 1..3 && x.all(Char::isDigit) && x.toInt() <= 255 } }
        ?.joinToString(".") { it.toInt().toString() }
}
