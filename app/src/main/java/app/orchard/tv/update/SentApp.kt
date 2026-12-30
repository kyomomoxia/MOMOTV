package app.orchard.tv.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import app.orchard.tv.guard.GuardSetup
import java.io.File
import java.io.InputStream

/**
 * An app the owner sends from the phone (PhoneServer's /api/apk). It goes to the TV's own installer,
 * which shows what it is and asks: nothing installs by itself.
 */
object SentApp {
    private const val TAG = "MomoSentApp"
    private const val MAX_BYTES = 1024L * 1024 * 1024

    sealed interface Got {
        class Ready(val file: File, val label: String) : Got
        data object NoRoom : Got
        data object NotAnApp : Got
        data object Broken : Got
    }

    private fun folder(context: Context): File {
        // As the update does: Android 5 and 6 installers open the file itself.
        val dir = if (Build.VERSION.SDK_INT >= 24) context.cacheDir else context.externalCacheDir ?: context.cacheDir
        return File(dir, "updates")
    }

    fun receive(context: Context, input: InputStream, length: Long): Got {
        if (length <= 0) return Got.Broken
        val dir = folder(context)
        if (!dir.isDirectory && !dir.mkdirs()) return Got.Broken
        val file = File(dir, "sent.apk")
        file.delete()
        // The installer copies it once more.
        if (length > MAX_BYTES || length * 2 + 50_000_000L > dir.usableSpace) return Got.NoRoom
        try {
            file.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var left = length
                while (left > 0) {
                    val n = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    left -= n
                }
                if (left > 0) { file.delete(); return Got.Broken }
            }
        } catch (e: java.io.IOException) {
            Log.w(TAG, "transfer broke off", e)
            file.delete()
            return Got.Broken
        }
        if (Build.VERSION.SDK_INT < 24) file.setReadable(true, false)
        val pm = context.packageManager
        val info = runCatching { pm.getPackageArchiveInfo(file.path, 0) }.getOrNull()
        if (info == null) { file.delete(); return Got.NotAnApp }
        val label = info.applicationInfo?.let { a ->
            a.sourceDir = file.path
            a.publicSourceDir = file.path
            runCatching { a.loadLabel(pm).toString() }.getOrNull()
        } ?: info.packageName
        return Got.Ready(file, label)
    }

    /** Main thread. False where the firmware has no installer to open. */
    fun install(context: Context, file: File): Boolean = runCatching {
        val uri = if (Build.VERSION.SDK_INT >= 24) FileProvider.getUriForFile(context, "${context.packageName}.files", file) else Uri.fromFile(file)
        GuardSetup.noteInstallerOpened(context)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure { Log.w(TAG, "no installer", it) }.isSuccess
}
