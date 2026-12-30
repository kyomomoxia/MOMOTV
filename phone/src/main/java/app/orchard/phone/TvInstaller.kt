package app.orchard.phone

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import app.orchard.tv.setup.AdbKey
import app.orchard.tv.setup.LocalAdb
import app.orchard.tv.setup.SetupPlan
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** What the owner sees of the work. */
enum class Stage(val label: Int) {
    Connect(R.string.stage_connect), Allow(R.string.stage_allow), Download(R.string.stage_download),
    Send(R.string.stage_send), Install(R.string.stage_install), Setup(R.string.stage_setup),
}

/** What went wrong, in words the owner can act on. */
class Trouble(val say: Int, cause: Throwable? = null) : IOException("trouble", cause)

/** Installs on a TV over its ADB port, which the owner has opened and confirms on the TV's screen. Blocking: off the main thread. */
class TvInstaller(private val context: Context, private val ip: String, private val on: (Stage, Float?) -> Unit) {

    private fun <T> connected(work: (LocalAdb) -> T): T = try {
        on(Stage.Connect, null)
        LocalAdb.connect(key(), "MOMO-Phone", host = ip, onConfirm = { on(Stage.Allow, null) }).use(work)
    } catch (e: Trouble) {
        throw e
    } catch (e: LocalAdb.NotListening) {
        throw Trouble(R.string.e_off, e)
    } catch (e: LocalAdb.NeedsPairing) {
        throw Trouble(R.string.e_pairing, e)
    } catch (e: LocalAdb.NotAuthorized) {
        throw Trouble(R.string.e_denied, e)
    } catch (e: IOException) {
        throw Trouble(R.string.e_lost, e)
    }

    /** MOMOTV, newest release, made the TV's home screen. */
    fun installMomo() = connected { adb ->
        val sdk = adb.shell("getprop ro.build.version.sdk").output.trim().toIntOrNull() ?: 21
        val xiaomi = adb.shell("pm path com.mitv.tvhome").output.startsWith("package:")
        // Some TCL and Hisense firmwares take no app that declares itself a home screen: those get the other build.
        val flavor = try {
            put(adb, download("standard"), "momotv.apk")
            "standard"
        } catch (e: Trouble) {
            if (e.say !in RETRY_AS_GUARD) throw e
            put(adb, download("guard"), "momotv.apk")
            "guard"
        }
        on(Stage.Setup, null)
        val steps = SetupPlan.steps(
            pkg = MOMO, activity = "$MOMO/$CODE.MainActivity", listener = "$MOMO/$CODE.guard.RevivalListener",
            sdk = sdk, xiaomi = xiaomi, declaresHome = flavor == "standard",
        )
        val refused = steps.filter { step -> !adb.shell(step.command).ok && step.required }
        // Opened, MOMOTV turns its own guard on with what it was granted.
        adb.shell("am start -n $MOMO/$CODE.MainActivity")
        if (refused.isNotEmpty()) throw Trouble(R.string.e_grant)
    }

    /** An .apk from the phone. */
    fun installApp(file: File) = connected { adb -> put(adb, file, "momo-sent.apk") }

    /** Where the TV's page for phones is. Only ADB's shell is told. */
    fun managePage(): String = connected { adb ->
        fun ask() = pageIn(adb.shell("dumpsys activity $MOMO/$CODE.MainActivity phone").output, ip)
        ask() ?: run {
            adb.shell("am start -n $MOMO/$CODE.MainActivity")
            Thread.sleep(2500)
            ask()
        } ?: throw Trouble(R.string.e_manage)
    }

    private fun put(adb: LocalAdb, apk: File, name: String) {
        val path = "/data/local/tmp/$name"
        on(Stage.Send, 0f)
        val size = apk.length()
        var shown = -1
        try {
            apk.inputStream().use { input ->
                adb.push(input, size, path) { sent -> (sent * 100 / size).toInt().let { if (it != shown) { shown = it; on(Stage.Send, it / 100f) } } }
            }
        } catch (e: IOException) {
            throw Trouble(if (e.message.orEmpty().contains("space", ignoreCase = true)) R.string.e_room else R.string.e_lost, e)
        }
        on(Stage.Install, null)
        val said = adb.shell("pm install -r $path", quietMs = 300_000).output
        adb.shell("rm -f $path")
        if (!said.contains("Success")) throw Trouble(reason(said), IOException(said.take(300)))
    }

    /** From whichever mirror answers; kept only with MOMOTV's own signature. */
    private fun download(flavor: String): File {
        val dir = File(context.cacheDir, "momotv").apply { mkdirs() }
        val file = File(dir, "momotv-$flavor.apk")
        var forged = false
        for (base in MIRRORS) {
            on(Stage.Download, 0f)
            val ok = runCatching { fetch("$base/momotv-$flavor.apk", file) }.isSuccess
            if (!ok) continue
            if (signedByMomo(file)) return file
            forged = true
            file.delete()
        }
        throw Trouble(if (forged) R.string.e_signature else R.string.e_download)
    }

    private fun fetch(url: String, file: File) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val total = c.contentLength.toLong()
            var done = 0L
            var shown = -1
            // A line that lets a few bytes through now and then never times out by itself.
            var windowAt = System.currentTimeMillis()
            var windowFrom = 0L
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - windowAt > 15_000) {
                            if (done - windowFrom < 150_000) throw IOException("stalled")
                            windowAt = now
                            windowFrom = done
                        }
                        if (total > 0) (done * 100 / total).toInt().let { if (it != shown) { shown = it; on(Stage.Download, it / 100f) } }
                    }
                }
            }
            if (total > 0 && done != total) throw IOException("got $done of $total bytes")
        } finally {
            c.disconnect()
        }
    }

    @Suppress("DEPRECATION")
    private fun signedByMomo(file: File): Boolean {
        val flags = PackageManager.GET_SIGNATURES or if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else 0
        val info = runCatching { context.packageManager.getPackageArchiveInfo(file.path, flags) }.getOrNull() ?: return false
        val certs = (if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else null) ?: info.signatures ?: return false
        return info.packageName == MOMO && certs.size == 1 &&
            MessageDigest.getInstance("SHA-256").digest(certs[0].toByteArray()).joinToString("") { "%02x".format(it) } == SIGNER
    }

    /** One key for the life of the install, so that the TV asks once. */
    private fun key(): AdbKey {
        val file = File(context.noBackupFilesDir, "adb_key")
        runCatching { AdbKey.load(file.readText()) }.getOrNull()?.let { return it }
        return AdbKey.generate().also { file.writeText(it.save()) }
    }

    companion object {
        const val MOMO = "io.github.kyomomoxia.momotv"
        private const val CODE = "app.orchard.tv"
        /** The certificate every MOMOTV release is signed with. */
        private const val SIGNER = "27693fb61e6804b22438255bf84488a3df78c01d3aa61c48de81b124645eab8b"

        /** As the TV's own update has them (Mirrors). */
        private val MIRRORS = listOf("cdn.jsdmirror.com", "testingcf.jsdelivr.net", "fastly.jsdelivr.net", "gcore.jsdelivr.net", "cdn.jsdelivr.net")
            .map { "https://$it/gh/kyomomoxia/MOMOTV@dist" } + listOf(
            "https://github.com/kyomomoxia/MOMOTV/releases/latest/download",
            "https://raw.githubusercontent.com/kyomomoxia/MOMOTV/dist",
            "https://gh-proxy.com/https://raw.githubusercontent.com/kyomomoxia/MOMOTV/dist",
        )

        private val RETRY_AS_GUARD = setOf(R.string.e_refused)

        /** What `pm install` said, as something to tell the owner. */
        internal fun reason(said: String): Int = when {
            "UPDATE_INCOMPATIBLE" in said || "SHARED_USER_INCOMPATIBLE" in said || "signatures do not match" in said -> R.string.e_other_signer
            "VERSION_DOWNGRADE" in said -> R.string.e_newer
            "INSUFFICIENT_STORAGE" in said || "MEDIA_UNAVAILABLE" in said || "not enough space" in said -> R.string.e_room
            "NO_MATCHING_ABIS" in said || "OLDER_SDK" in said || "CPU_ABI" in said || "MISSING_SHARED_LIBRARY" in said -> R.string.e_unfit
            "INVALID_APK" in said || "PARSE_FAILED" in said || "MISSING_SPLIT" in said -> R.string.e_not_apk
            else -> R.string.e_refused
        }

        /** The page's address out of what the TV printed, at the address the phone reached it by. */
        internal fun pageIn(output: String, ip: String): String? =
            Regex("""MOMOTV_PHONE=http://[0-9.]+:(\d+)/([a-z0-9]{6,20})\b""").find(output)?.let { "http://$ip:${it.groupValues[1]}/${it.groupValues[2]}/" }
    }
}
