package app.orchard.phone

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the app is at. One for the process, so that turning the phone or leaving for a moment stops nothing. */
object Phone {
    sealed interface Page {
        data object Home : Page
        data class OneTv(val ip: String) : Page
        data object Working : Page
        data class Manage(val url: String) : Page
    }

    /** Work on a TV: the [stages] it goes through, where it is, and how it ended. */
    class Work(val stages: List<Stage>, val momo: Boolean, val again: () -> Unit) {
        var stage by mutableStateOf(stages.first())
        var fraction by mutableStateOf<Float?>(null)
        var trouble by mutableStateOf<Int?>(null)
        var done by mutableStateOf(false)
        var name by mutableStateOf("")
    }

    var page by mutableStateOf<Page>(Page.Home)
    val tvs = mutableStateListOf<Tv>()
    var searching by mutableStateOf(false)
    var noLan by mutableStateOf(false)
    var work by mutableStateOf<Work?>(null)
    /** An .apk shared to the app, waiting for a TV to be chosen. */
    var waiting by mutableStateOf<Uri?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var search: Job? = null
    private var running: Job? = null

    fun search(context: Context) {
        search?.cancel()
        tvs.clear()
        noLan = Tvs.ownAddresses().isEmpty()
        searching = !noLan
        if (noLan) return
        search = scope.launch {
            Tvs.search(context.applicationContext) { tv -> scope.launch { put(tv) } }
            searching = false
        }
    }

    private fun put(tv: Tv) {
        val at = tvs.indexOfFirst { it.ip == tv.ip }
        if (at >= 0) tvs[at] = tv else tvs += tv
        tvs.sortWith(compareBy({ it.momo == null }, { !it.adb }, { it.name == null }, { it.ip.substringAfterLast('.').toIntOrNull() ?: 0 }))
    }

    /** Asks the TV again what it has open. */
    fun look(ip: String, then: (Tv) -> Unit = {}) {
        scope.launch {
            val now = Tvs.look(ip)
            val tv = now.copy(name = tvs.firstOrNull { it.ip == ip }?.name ?: now.name)
            put(tv)
            then(tv)
        }
    }

    private fun begin(context: Context, ip: String, work: Work, act: (TvInstaller) -> Unit) {
        running?.cancel()
        this.work = work
        page = Page.Working
        running = scope.launch {
            val installer = TvInstaller(context.applicationContext, ip) { stage, fraction ->
                scope.launch { if (this@Phone.work === work && !work.done && work.trouble == null) { work.stage = stage; work.fraction = fraction } }
            }
            val trouble = withContext(Dispatchers.IO) { runCatching { act(installer) }.exceptionOrNull() }
            if (this@Phone.work !== work) return@launch
            if (trouble == null) work.done = true
            else {
                android.util.Log.w("MomoPhone", "stopped at ${work.stage}", trouble)
                work.trouble = (trouble as? Trouble)?.say ?: R.string.e_lost
            }
            look(ip)
        }
    }

    fun installMomo(context: Context, ip: String) {
        val stages = listOf(Stage.Connect, Stage.Allow, Stage.Download, Stage.Send, Stage.Install, Stage.Setup)
        begin(context, ip, Work(stages, momo = true) { installMomo(context, ip) }) { it.installMomo() }
    }

    fun installApp(context: Context, ip: String, uri: Uri) {
        val stages = listOf(Stage.Connect, Stage.Allow, Stage.Send, Stage.Install)
        val work = Work(stages, momo = false) { installApp(context, ip, uri) }
        val app = context.applicationContext
        begin(context, ip, work) { installer ->
            val (file, name) = copied(app, uri)
            scope.launch { work.name = name }
            try { installer.installApp(file) } finally { file.delete() }
        }
    }

    fun manage(context: Context, ip: String) {
        val work = Work(listOf(Stage.Connect, Stage.Allow), momo = false) { manage(context, ip) }
        begin(context, ip, work) { installer ->
            val url = installer.managePage()
            scope.launch { if (this@Phone.work === work) { this@Phone.work = null; page = Page.Manage(url) } }
        }
    }

    fun leaveWork() {
        work = null
        // The TV may be holding its dialog up: the thread ends with its own time limit, and nothing hears it.
        running?.cancel()
        page = Page.Home
    }

    /** The chosen file in the app's own space, and what the app in it is called. Off the main thread. */
    private fun copied(context: Context, uri: Uri): Pair<File, String> {
        val file = File(context.cacheDir, "sent.apk")
        val shown = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull().orEmpty()
        try {
            context.contentResolver.openInputStream(uri)!!.use { i -> file.outputStream().use { o -> i.copyTo(o) } }
        } catch (e: Exception) {
            throw Trouble(R.string.e_not_apk, e)
        }
        val pm = context.packageManager
        val info = runCatching { pm.getPackageArchiveInfo(file.path, 0) }.getOrNull()
        // One this phone is too old or too new for may still suit the TV: go by the name then.
        if (info == null && !shown.endsWith(".apk", ignoreCase = true)) { file.delete(); throw Trouble(R.string.e_not_apk) }
        val label = info?.applicationInfo?.let { a -> a.sourceDir = file.path; a.publicSourceDir = file.path; runCatching { a.loadLabel(pm).toString() }.getOrNull() }
        return file to (label ?: shown.removeSuffix(".apk"))
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) taken(intent)
        if (Phone.tvs.isEmpty()) Phone.search(this)
        setContent {
            val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                val ip = (Phone.page as? Phone.Page.OneTv)?.ip
                if (uri != null && ip != null) Phone.installApp(this, ip, uri)
            }
            BackHandler(Phone.page != Phone.Page.Home) {
                if (Phone.page == Phone.Page.Working) Phone.leaveWork() else Phone.page = Phone.Page.Home
            }
            PhoneScreen(
                onPick = { pick.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) },
                onGuide = { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GUIDE))) } },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        taken(intent)
    }

    @Suppress("DEPRECATION")
    private fun taken(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        Phone.waiting = intent.getParcelableExtra(Intent.EXTRA_STREAM)
        if (Phone.page !is Phone.Page.Working) Phone.page = Phone.Page.Home
    }

    private companion object {
        const val GUIDE = "https://github.com/kyomomoxia/MOMOTV/blob/main/docs/devices/adb-by-brand.md"
    }
}
