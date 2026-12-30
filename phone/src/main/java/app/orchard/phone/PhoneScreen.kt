package app.orchard.phone

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun PhoneScreen(onPick: () -> Unit, onGuide: () -> Unit) {
    val l = look()
    Box(Modifier.fillMaxSize().background(l.ground).systemBarsPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        AnimatedContent(Phone.page, transitionSpec = { fadeIn() togetherWith fadeOut() }, contentKey = { it::class }, label = "page") { page ->
            when (page) {
                Phone.Page.Home -> Scroll { Home() }
                is Phone.Page.OneTv -> Scroll { OneTv(page.ip, onPick, onGuide) }
                Phone.Page.Working -> Scroll { Phone.work?.let { Working(it) } }
                is Phone.Page.Manage -> Manage(page.url)
            }
        }
    }
}

@Composable
private fun Scroll(content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp), content = content)
}

@Composable
private fun ColumnScope.Home() {
    val l = look()
    val context = LocalContext.current
    // A TV on the brand's own light, with the shelf MOMOTV has.
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(l.brush).padding(24.dp)) {
        Box(Modifier.fillMaxWidth().height(118.dp).drawBehind {
            val w = size.height * 1.62f
            val x = size.width - w
            drawRoundRect(Color(0x33000000), Offset(x, 6.dp.toPx()), Size(w, size.height - 14.dp.toPx()), CornerRadius(14.dp.toPx()))
            drawRoundRect(Color(0xFF241A38), Offset(x, 0f), Size(w, size.height - 14.dp.toPx()), CornerRadius(14.dp.toPx()))
            val pad = 9.dp.toPx()
            val th = 25.dp.toPx()
            val top = size.height - 14.dp.toPx() - pad - th - 6.dp.toPx()
            drawRoundRect(Color(0x2EFFFFFF), Offset(x + pad, top - 6.dp.toPx()), Size(w - pad * 2, th + 12.dp.toPx()), CornerRadius(11.dp.toPx()))
            val gap = 6.dp.toPx()
            val tw = (w - pad * 2 - gap * 5) / 4
            listOf(0xFF3E8BFF, 0xFFFF9D5C, 0xFF35C48D, 0xFFFF6F7D).forEachIndexed { i, c ->
                val grow = if (i == 1) 2.dp.toPx() else 0f
                val at = Offset(x + pad + gap + i * (tw + gap) - grow, top - grow)
                if (i == 1) drawRoundRect(Color.White, at - Offset(2.dp.toPx(), 2.dp.toPx()), Size(tw + grow * 2 + 4.dp.toPx(), th + grow * 2 + 4.dp.toPx()), CornerRadius(8.dp.toPx()))
                drawRoundRect(Color(c), at, Size(tw + grow * 2, th + grow * 2), CornerRadius(6.dp.toPx()))
            }
            drawRoundRect(Color(0xF2FFFFFF), Offset(x + pad + 3.dp.toPx(), 13.dp.toPx()), Size(44.dp.toPx(), 13.dp.toPx()), CornerRadius(4.dp.toPx()))
            drawRoundRect(Color(0x80FFFFFF), Offset(x + pad + 3.dp.toPx(), 32.dp.toPx()), Size(66.dp.toPx(), 5.dp.toPx()), CornerRadius(3.dp.toPx()))
        })
        Spacer(Modifier.height(6.dp))
        Say(stringResource(R.string.hero_title), size = 26, color = Color.White, bold = true)
        Spacer(Modifier.height(8.dp))
        Say(stringResource(R.string.hero_text), size = 15, color = Color.White)
    }
    Spacer(Modifier.height(26.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Say(stringResource(R.string.tvs), Modifier.weight(1f), size = 20, bold = true)
        if (Phone.searching) Say(stringResource(R.string.searching), size = 14, color = l.soft)
        else Box(Modifier.tap { Phone.search(context) }.heightIn(min = 44.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
            Say(stringResource(R.string.search_again), size = 15, color = l.accent, bold = true)
        }
    }
    Spacer(Modifier.height(10.dp))
    if (Phone.tvs.isEmpty()) {
        if (!Phone.searching) Card {
            Column(Modifier.padding(20.dp)) {
                Say(stringResource(if (Phone.noLan) R.string.no_lan else R.string.none_title), size = 17, bold = true)
                Spacer(Modifier.height(6.dp))
                Say(stringResource(if (Phone.noLan) R.string.no_lan_text else R.string.none_text), size = 15, color = l.soft)
            }
        } else Card { Column(Modifier.padding(20.dp)) { Say(stringResource(R.string.none_text), size = 15, color = l.soft) } }
    } else Card {
        Phone.tvs.forEachIndexed { i, tv ->
            if (i > 0) Line()
            TvRow(tv) {
                val sent = Phone.waiting
                if (sent != null && tv.adb) { Phone.waiting = null; Phone.installApp(context, tv.ip, sent) } else Phone.page = Phone.Page.OneTv(tv.ip)
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    AddressField()
    Spacer(Modifier.height(28.dp))
    Say(stringResource(R.string.footer), Modifier.align(Alignment.CenterHorizontally), size = 13, color = l.soft)
}

@Composable
private fun Line() = Box(Modifier.fillMaxWidth().padding(start = 60.dp).height(1.dp).background(look().line))

@Composable
private fun TvRow(tv: Tv, onClick: () -> Unit) {
    val l = look()
    Row(Modifier.fillMaxWidth().tap(onClick).padding(horizontal = 18.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Glyph(Icon.Tv, l.accent, Modifier.size(26.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Say(tv.name ?: stringResource(R.string.tv_unnamed), size = 17, bold = true, lines = 1)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Status(tv)
                Spacer(Modifier.width(8.dp))
                Say(tv.ip, size = 13, color = l.soft, lines = 1)
            }
        }
        Glyph(Icon.Next, l.soft, Modifier.size(16.dp))
    }
}

@Composable
private fun Status(tv: Tv) {
    val l = look()
    when {
        tv.momo != null -> Tag(stringResource(R.string.tag_momo, tv.momo).trim(), l.good)
        tv.adb -> Tag(stringResource(R.string.tag_ready), l.good)
        else -> Tag(stringResource(R.string.tag_closed), l.warn)
    }
}

@Composable
private fun AddressField() {
    val l = look()
    var open by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    fun go() {
        val ip = Tvs.address(text)
        bad = ip == null
        if (ip != null) Phone.look(ip) { Phone.page = Phone.Page.OneTv(ip) }
    }
    if (!open) Box(Modifier.tap { open = true }.heightIn(min = 44.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
        Say(stringResource(R.string.enter_ip), size = 15, color = l.accent, bold = true)
    } else Card {
        Row(Modifier.padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).padding(vertical = 17.dp)) {
                if (text.isEmpty()) Say(stringResource(R.string.ip_hint), size = 17, color = l.soft)
                BasicTextField(
                    text, { text = it.take(20); bad = false }, Modifier.fillMaxWidth(), singleLine = true,
                    textStyle = TextStyle(color = l.ink, fontSize = 17.sp), cursorBrush = SolidColor(l.accent),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { go() }),
                )
            }
            Box(Modifier.tap(::go).heightIn(min = 44.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Say(stringResource(if (bad) R.string.ip_bad else R.string.connect), size = 16, color = if (bad) l.warn else l.accent, bold = true)
            }
        }
    }
}

@Composable
private fun Top(title: String, onBack: () -> Unit) {
    val back = stringResource(R.string.back)
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.tap(onBack).size(44.dp).clip(CircleShape).background(look().card).semantics(back),
            contentAlignment = Alignment.Center,
        ) { Glyph(Icon.Back, look().ink, Modifier.size(20.dp)) }
        Spacer(Modifier.width(14.dp))
        Say(title, size = 22, bold = true, lines = 1)
    }
}

@Composable
private fun ColumnScope.OneTv(ip: String, onPick: () -> Unit, onGuide: () -> Unit) {
    val l = look()
    val context = LocalContext.current
    val tv = Phone.tvs.firstOrNull { it.ip == ip } ?: Tv(ip)
    Top(tv.name ?: stringResource(R.string.tv_unnamed)) { Phone.page = Phone.Page.Home }
    Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Status(tv)
        Spacer(Modifier.width(8.dp))
        Say(ip, size = 14, color = l.soft)
    }
    Spacer(Modifier.height(18.dp))
    if (!tv.adb) {
        Card {
            Column(Modifier.padding(20.dp)) {
                Say(stringResource(R.string.adb_title), size = 19, bold = true)
                Spacer(Modifier.height(6.dp))
                Say(stringResource(R.string.adb_text), size = 15, color = l.soft)
            }
            for ((name, how) in BRANDS) { Line(); Brand(stringResource(name), stringResource(how)) }
            Line()
            Box(Modifier.fillMaxWidth().tap(onGuide).padding(horizontal = 20.dp, vertical = 15.dp)) { Say(stringResource(R.string.adb_more), size = 15, color = l.accent, bold = true) }
        }
        Spacer(Modifier.height(16.dp))
        BigButton(stringResource(R.string.adb_check)) { Phone.look(ip) }
        return
    }
    Card {
        Column(Modifier.padding(20.dp)) {
            Say(stringResource(R.string.install_momo_text), size = 15, color = l.soft)
            Spacer(Modifier.height(14.dp))
            BigButton(stringResource(if (tv.momo != null) R.string.update_momo else R.string.install_momo)) { Phone.installMomo(context, ip) }
        }
    }
    Spacer(Modifier.height(16.dp))
    Card {
        ActionRow(Icon.Box, stringResource(R.string.push_app), stringResource(R.string.push_app_text), onPick)
        if (tv.momo != null) {
            Line()
            ActionRow(Icon.Tune, stringResource(R.string.manage), stringResource(R.string.manage_text)) { Phone.manage(context, ip) }
        }
    }
}

private val BRANDS = listOf(
    R.string.brand_xiaomi to R.string.brand_xiaomi_how, R.string.brand_tcl to R.string.brand_tcl_how,
    R.string.brand_google to R.string.brand_google_how, R.string.brand_hisense to R.string.brand_hisense_how,
)

@Composable
private fun Brand(name: String, how: String) {
    val l = look()
    var open by rememberSaveable(name) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().tap { open = !open }.padding(horizontal = 20.dp, vertical = 15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Say(name, Modifier.weight(1f), size = 17, bold = open)
            Glyph(Icon.Next, l.soft, Modifier.size(15.dp).turned(open))
        }
        if (open) how.split('\n').forEachIndexed { i, step ->
            Spacer(Modifier.height(8.dp))
            Row {
                if ('\n' in how) Say("${i + 1}.", Modifier.width(22.dp), size = 15, color = l.accent, bold = true)
                Say(step, size = 15, color = l.soft)
            }
        }
    }
}

@Composable
private fun ColumnScope.Working(work: Phone.Work) {
    val l = look()
    Spacer(Modifier.height(24.dp))
    val trouble = work.trouble
    Say(
        when {
            trouble != null -> stringResource(R.string.failed)
            work.done && work.momo -> stringResource(R.string.done_momo)
            work.done -> stringResource(R.string.done_app, work.name)
            else -> stringResource(work.stage.label)
        },
        size = 26, bold = true,
    )
    if (trouble != null) { Spacer(Modifier.height(10.dp)); Say(stringResource(trouble), size = 16, color = l.soft) }
    if (work.done && work.momo) { Spacer(Modifier.height(10.dp)); Say(stringResource(R.string.done_momo_text), size = 16, color = l.soft) }
    Spacer(Modifier.height(24.dp))
    Card {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            val at = work.stages.indexOf(work.stage)
            work.stages.forEachIndexed { i, stage ->
                val past = work.done || i < at
                val now = !work.done && i == at
                Row(Modifier.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(if (past) l.good.copy(alpha = 0.15f) else if (now) l.accent.copy(alpha = 0.15f) else l.line), contentAlignment = Alignment.Center) {
                        if (past) Glyph(Icon.Check, l.good, Modifier.size(15.dp))
                        else if (now && trouble != null) Glyph(Icon.Cross, l.accent, Modifier.size(14.dp))
                        else Say("${i + 1}", size = 13, color = if (now) l.accent else l.soft, bold = now)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Say(stringResource(stage.label), size = 16, color = if (now || past) l.ink else l.soft, bold = now)
                        val f = work.fraction
                        if (now && f != null && trouble == null) { Spacer(Modifier.height(8.dp)); Bar(f) }
                    }
                    if (now && work.fraction != null && trouble == null) { Spacer(Modifier.width(12.dp)); Say("${(work.fraction!! * 100).toInt()}%", size = 14, color = l.soft) }
                }
            }
        }
    }
    Spacer(Modifier.height(20.dp))
    if (trouble != null) { BigButton(stringResource(R.string.again), onClick = work.again); Spacer(Modifier.height(10.dp)) }
    BigButton(stringResource(if (work.done) R.string.close else if (trouble != null) R.string.back else R.string.stop), quiet = !work.done, onClick = Phone::leaveWork)
}

/** The TV's own page for phones, as a browser shows it; it stays on the TV. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun Manage(url: String) {
    val l = look()
    var chosen by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var lost by remember { mutableStateOf(false) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { chosen?.onReceiveValue(it.toTypedArray()); chosen = null }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp)) { Top(stringResource(R.string.manage)) { Phone.page = Phone.Page.Home } }
        if (lost) Box(Modifier.padding(22.dp)) { Say(stringResource(R.string.e_page), color = l.soft) }
        else AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = true
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            if (request.url.toString().startsWith(url)) return false
                            runCatching { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, request.url)) }
                            return true
                        }

                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) { if (request.isForMainFrame) lost = true }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                            chosen?.onReceiveValue(null)
                            chosen = callback
                            val types = params.acceptTypes.filter { '/' in it }.toTypedArray().ifEmpty { arrayOf("*/*") }
                            return runCatching { files.launch(types) }.isSuccess
                        }
                    }
                    loadUrl(url)
                }
            },
            onRelease = { it.destroy() },
        )
    }
}

