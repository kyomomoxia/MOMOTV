package app.orchard.tv.setup

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import app.orchard.tv.BuildConfig
import app.orchard.tv.MainActivity
import app.orchard.tv.guard.GuardSetup
import app.orchard.tv.guard.HomeGuardService
import app.orchard.tv.guard.RevivalListener
import app.orchard.tv.system.HomeStatus
import app.orchard.tv.system.SystemProbe
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Makes MOMOTV the home screen from the TV itself, with no computer and no phone: the owner turns
 * ADB debugging on in the TV's settings, starts this, and allows the TV's own "Allow debugging?"
 * dialog. [LocalAdb] then gives this app, and only this app, the grants in [SetupPlan].
 *
 * ADB is needed for this alone. Afterwards the owner may turn debugging off again: the guard keeps
 * itself on with WRITE_SECURE_SETTINGS, so nothing here keeps ADB open.
 */
object SelfSetup {
    private const val TAG = "MomoSetup"
    private const val KEY_FILE = "adb_key"

    enum class Failure {
        /** ADB debugging is off (nothing on port 5555). */
        AdbOff,
        /** The TV has only TLS wireless debugging, which needs a pairing code. */
        NeedsPairing,
        /** Cancel, or no answer, in the TV's dialog. */
        NotAllowed,
        /** The shell may not give the grant on this firmware. */
        GrantRefused,
        /** Everything was granted, yet Android did not start the guard. */
        GuardNotStarted,
        Other,
    }

    sealed interface State {
        data object Idle : State
        data object Connecting : State
        /** The TV is asking the owner to allow debugging. */
        data object Confirm : State
        data object Working : State
        data object Done : State
        data class Failed(val why: Failure) : State
    }

    var state by mutableStateOf<State>(State.Idle); private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val running: Boolean get() = state == State.Connecting || state == State.Confirm || state == State.Working

    /** Whether the TV is a Xiaomi one, whose way to ADB debugging the page can spell out. */
    fun isXiaomi(context: Context): Boolean = installed(context, "com.mitv.tvhome") || installed(context, "com.xiaomi.mitv.settings")

    /** Back to the first page, unless it is at work. */
    fun reset() { if (!running) state = State.Idle }

    fun start(context: Context) {
        if (running) return
        val app = context.applicationContext
        state = State.Connecting
        scope.launch {
            state = try {
                withContext(Dispatchers.IO) { grant(app) }
                if (turnOn(app)) State.Done else State.Failed(Failure.GuardNotStarted)
            } catch (e: Exception) {
                Log.w(TAG, "setup failed", e)
                State.Failed(
                    when (e) {
                        is LocalAdb.NotListening -> Failure.AdbOff
                        is LocalAdb.NeedsPairing -> Failure.NeedsPairing
                        is LocalAdb.NotAuthorized -> Failure.NotAllowed
                        is Refused -> Failure.GrantRefused
                        else -> Failure.Other
                    },
                )
            }
        }
    }

    private class Refused(message: String) : IOException(message)

    private fun grant(app: Context) {
        val steps = SetupPlan.steps(
            pkg = app.packageName,
            activity = ComponentName(app, MainActivity::class.java).flattenToString(),
            listener = ComponentName(app, RevivalListener::class.java).flattenToString(),
            sdk = Build.VERSION.SDK_INT,
            xiaomi = installed(app, "com.mitv.tvhome"),
            declaresHome = BuildConfig.FLAVOR == "standard",
        )
        LocalAdb.connect(key(app), "MOMOTV", onConfirm = { scope.launch { state = State.Confirm } }).use { adb ->
            scope.launch { state = State.Working }
            for (step in steps) {
                val result = adb.shell(step.command)
                Log.i(TAG, "${step.command}: ${result.exitCode} ${result.output.take(200)}")
                if (step.required && !result.ok) throw Refused(result.output)
            }
        }
        // Some firmwares report success and grant nothing.
        if (!canWriteSecureSettings(app)) throw Refused("WRITE_SECURE_SETTINGS is still not granted")
        if (Build.VERSION.SDK_INT in 24..26) allowListener(app)
    }

    /** Android 7 and 8.0 have no `cmd notification allow_listener`; older ones are GuardSetup's. */
    private fun allowListener(app: Context) {
        val me = ComponentName(app, RevivalListener::class.java).flattenToString()
        val current = Settings.Secure.getString(app.contentResolver, "enabled_notification_listeners").orEmpty()
        if (current.split(':').any { it == me }) return
        runCatching {
            Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", if (current.isEmpty()) me else "$current:$me")
        }.onFailure { Log.w(TAG, "could not allow the notification listener", it) }
    }

    /** The guard on, and seen running. Where MOMOTV became the default Home it need not run. */
    private suspend fun turnOn(app: Context): Boolean {
        withContext(Dispatchers.Default) { GuardSetup.ensureEnabled(app) }
        repeat(20) {
            if (HomeGuardService.isRunning) return true
            delay(500)
        }
        return withContext(Dispatchers.Default) { SystemProbe.homeStatus(app) } == HomeStatus.Default
    }

    /** One key for the life of the install, so that the TV asks only once. Private to the app. */
    private fun key(app: Context): AdbKey {
        val file = File(app.noBackupFilesDir, KEY_FILE)
        runCatching { AdbKey.load(file.readText()) }.getOrNull()?.let { return it }
        return AdbKey.generate().also { file.writeText(it.save()) }
    }

    private fun canWriteSecureSettings(app: Context) =
        ContextCompat.checkSelfPermission(app, Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    private fun installed(context: Context, pkg: String): Boolean =
        runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
}
