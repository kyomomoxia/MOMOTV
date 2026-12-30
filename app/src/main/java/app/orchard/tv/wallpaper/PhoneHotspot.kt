package app.orchard.tv.wallpaper

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import app.orchard.tv.system.DiagLog
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A Wi-Fi of the TV's own, for a phone that is not on the TV's network (on mobile data, on another
 * router, or with no router at all): the phone joins it and opens the phone page ([PhoneServer])
 * straight from the TV. Nothing goes through the internet or anyone's server.
 *
 * Wi-Fi Direct first: a group the TV owns is an ordinary WPA2 network to any phone, iPhones too,
 * Android has had it since long before 5.0, and the TV mostly stays on its own Wi-Fi meanwhile.
 * Where the firmware has none, the hotspot without internet of Android 8.
 *
 * On only while its page is open ([stop]). Main thread.
 */
object PhoneHotspot {
    sealed interface State {
        data object Off : State
        data object Starting : State
        /** Join [ssid] with [password], then open the page at [address]. */
        data class On(val ssid: String, val password: String, val address: String) : State
        data class Failed(val why: Why) : State
    }

    enum class Why {
        /** The owner has not let MOMOTV see Wi-Fi devices nearby. */
        Permission,
        WifiOff,
        /** This Android gives no app a hotspot while its location setting is off. */
        Location,
        Unsupported,
    }

    var state by mutableStateOf<State>(State.Off); private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var close: (() -> Unit)? = null

    /** What Android asks the owner about before a hotspot, on this version; null where nothing. */
    val permission: String? = when {
        Build.VERSION.SDK_INT >= 33 -> Manifest.permission.NEARBY_WIFI_DEVICES
        Build.VERSION.SDK_INT >= 23 -> Manifest.permission.ACCESS_FINE_LOCATION
        else -> null
    }

    fun allowed(context: Context): Boolean =
        permission == null || ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun refused() { state = State.Failed(Why.Permission) }

    fun start(context: Context) {
        if (state is State.On || state == State.Starting) return
        val app = context.applicationContext
        if (!allowed(app)) { refused(); return }
        state = State.Starting
        job = scope.launch {
            val opened = try {
                open(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DiagLog.i("phone hotspot: ${e.javaClass.simpleName}: ${e.message}")
                State.Failed(Why.Unsupported)
            }
            DiagLog.i("phone hotspot: ${if (opened is State.On) "on" else opened.toString()}")
            state = opened
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        close?.let { runCatching(it) }
        close = null
        state = State.Off
    }

    private suspend fun open(app: Context): State {
        val wifi = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return State.Failed(Why.Unsupported)
        if (!wifi.isWifiEnabled) {
            // Android 10 and later leave that to the owner; before, a TV on a cable has it off.
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 29) runCatching { wifi.isWifiEnabled = true }
            withTimeoutOrNull(WIFI_ON_MS) { while (!wifi.isWifiEnabled) delay(200) } ?: return State.Failed(Why.WifiOff)
        }
        direct(app)?.let { return it }
        if (Build.VERSION.SDK_INT >= 26) {
            local(app, wifi)?.let { return it }
            val location = app.getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager
            if (Build.VERSION.SDK_INT in 28..32 && location?.isLocationEnabled == false) return State.Failed(Why.Location)
        }
        return State.Failed(Why.Unsupported)
    }

    // ---- Wi-Fi Direct ----

    @SuppressLint("MissingPermission") // [start] has checked.
    private suspend fun direct(app: Context): State.On? {
        if (!app.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)) return null
        val p2p = app.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager ?: return null
        val channel = p2p.initialize(app, Looper.getMainLooper(), null) ?: return null
        fun shut() {
            runCatching { p2p.removeGroup(channel, null) }
            if (Build.VERSION.SDK_INT >= 27) runCatching { channel.close() }
        }
        close = ::shut
        // One left from before, by this app or by the firmware's screen casting.
        p2p.ask { removeGroup(channel, it) }
        var named: Pair<String, String>? = null
        if (Build.VERSION.SDK_INT >= 29) {
            // A name to recognise and a password to type, where the version lets the app choose them.
            val ssid = "DIRECT-MO-MOMOTV"
            val password = digits(8)
            val config = WifiP2pConfig.Builder().setNetworkName(ssid).setPassphrase(password).build()
            if (p2p.ask { createGroup(channel, config, it) }) named = ssid to password
        }
        if (named == null && !p2p.ask { createGroup(channel, it) }) { shut(); close = null; return null }
        val on = withTimeoutOrNull(GROUP_MS) {
            while (true) {
                val name = named ?: p2p.group(channel)
                val ip = p2p.ownAddress(channel) ?: address { it.startsWith("p2p") }
                if (name != null && ip != null) return@withTimeoutOrNull page(app, name.first, name.second, ip)
                delay(300)
            }
            @Suppress("UNREACHABLE_CODE") null
        }
        if (on == null) { shut(); close = null }
        return on
    }

    /** One of the manager's calls, and whether it was accepted. Some firmwares never answer. */
    private suspend fun WifiP2pManager.ask(call: WifiP2pManager.(WifiP2pManager.ActionListener) -> Unit): Boolean = withTimeoutOrNull(ANSWER_MS) {
        suspendCancellableCoroutine { c ->
            call(object : WifiP2pManager.ActionListener {
                override fun onSuccess() { if (c.isActive) c.resume(true) }
                override fun onFailure(reason: Int) {
                    DiagLog.i("phone hotspot: Wi-Fi Direct refused ($reason)")
                    if (c.isActive) c.resume(false)
                }
            })
        }
    } ?: false

    @SuppressLint("MissingPermission")
    private suspend fun WifiP2pManager.group(channel: WifiP2pManager.Channel): Pair<String, String>? = withTimeoutOrNull(ANSWER_MS) {
        suspendCancellableCoroutine { c ->
            requestGroupInfo(channel) { g ->
                val name = g?.networkName
                val password = g?.passphrase
                if (c.isActive) c.resume(if (g?.isGroupOwner == true && !name.isNullOrEmpty() && !password.isNullOrEmpty()) name to password else null)
            }
        }
    }

    private suspend fun WifiP2pManager.ownAddress(channel: WifiP2pManager.Channel): String? = withTimeoutOrNull(ANSWER_MS) {
        suspendCancellableCoroutine { c ->
            requestConnectionInfo(channel) { i ->
                if (c.isActive) c.resume(i?.takeIf { it.groupFormed && it.isGroupOwner }?.groupOwnerAddress?.hostAddress)
            }
        }
    }

    // ---- Android 8's hotspot without internet ----

    @RequiresApi(26)
    @SuppressLint("MissingPermission")
    private suspend fun local(app: Context, wifi: WifiManager): State.On? {
        val before = addresses().values.toSet()
        val got = withTimeoutOrNull(GROUP_MS) {
            suspendCancellableCoroutine<WifiManager.LocalOnlyHotspotReservation?> { c ->
                wifi.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                    override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation?) {
                        if (c.isActive) c.resume(reservation) else reservation?.close()
                    }
                    override fun onStopped() { if (state is State.On) state = State.Failed(Why.Unsupported) }
                    override fun onFailed(reason: Int) {
                        DiagLog.i("phone hotspot: local-only refused ($reason)")
                        if (c.isActive) c.resume(null)
                    }
                }, Handler(Looper.getMainLooper()))
            }
        } ?: return null
        close = { got.close() }
        val name = named(got)
        // Its address is on an interface that was not there before; the firmware picks both.
        val ip = withTimeoutOrNull(GROUP_MS) {
            var found: String? = null
            while (found == null) { found = addresses().values.firstOrNull { it !in before }; if (found == null) delay(300) }
            found
        }
        if (name == null || ip == null) { got.close(); close = null; return null }
        return page(app, name.first, name.second, ip)
    }

    @RequiresApi(26)
    @Suppress("DEPRECATION")
    private fun named(r: WifiManager.LocalOnlyHotspotReservation): Pair<String, String>? {
        if (Build.VERSION.SDK_INT >= 30) {
            val c = r.softApConfiguration
            val ssid = (if (Build.VERSION.SDK_INT >= 33) c.wifiSsid?.toString()?.removeSurrounding("\"") else c.ssid) ?: return null
            return ssid to (c.passphrase ?: return null)
        }
        val c = r.wifiConfiguration ?: return null
        return (c.SSID ?: return null).removeSurrounding("\"") to (c.preSharedKey ?: return null).removeSurrounding("\"")
    }

    // ---- Shared ----

    private suspend fun page(app: Context, ssid: String, password: String, ip: String): State.On? =
        withContext(Dispatchers.IO) { PhoneServer.at(app, ip) }?.let { State.On(ssid, password, it) }

    private fun addresses(): Map<String, String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.mapNotNull { n ->
            n.inetAddresses.toList().firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress?.let { n.name to it }
        }.toMap()
    }.getOrDefault(emptyMap())

    private fun address(on: (String) -> Boolean): String? = addresses().entries.firstOrNull { on(it.key) }?.value

    private fun digits(n: Int): String { val r = SecureRandom(); return (1..n).map { '0' + r.nextInt(10) }.joinToString("") }

    /** What a phone's camera reads to join a Wi-Fi. */
    internal fun wifiCode(ssid: String, password: String): String {
        fun esc(s: String) = buildString { for (c in s) { if (c in "\\;,:\"") append('\\'); append(c) } }
        return "WIFI:T:WPA;S:${esc(ssid)};P:${esc(password)};;"
    }

    private const val WIFI_ON_MS = 6_000L
    private const val ANSWER_MS = 4_000L
    private const val GROUP_MS = 10_000L
}
