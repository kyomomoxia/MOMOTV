package app.orchard.tv.ui.home

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.orchard.tv.R
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.ui.components.FilmSlot
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.components.consumeTaps
import app.orchard.tv.ui.components.dismissOnTap
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.ui.components.smoothBackground
import app.orchard.tv.ui.components.smoothBorder
import app.orchard.tv.ui.components.smoothCut
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.GlyphIcon
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.wallpaper.MotionLibrary
import app.orchard.tv.wallpaper.ScreensaverVideo
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The online library of moving wallpapers ([MotionLibrary]): kinds along the top, pictures below.
 * OK on a picture plays it full screen; OK again there sets it as the wallpaper.
 */
@Composable
fun MotionLibrarySheet(visible: Boolean, onChosen: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var trying by remember { mutableStateOf<MotionLibrary.Item?>(null) }
    LaunchedEffect(visible) { if (!visible) trying = null }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200, easing = Motion.EaseOut)) + scaleIn(tween(300, easing = Motion.Drawer), initialScale = 0.96f),
        exit = fadeOut(tween(150, easing = Motion.EaseOut)) + scaleOut(tween(150, easing = Motion.EaseOut), targetScale = 0.98f),
        modifier = Modifier.fillMaxSize(),
    ) {
        BackHandler(enabled = visible && trying == null, onBack = onDismiss)
        var attempt by remember { mutableIntStateOf(0) }
        var loading by remember { mutableStateOf(true) }
        var index by remember { mutableStateOf<MotionLibrary.Index?>(null) }
        // Counted up as one is downloaded or deleted, for the marks on the cards.
        var changes by remember { mutableIntStateOf(0) }
        val installed by produceState(emptyMap<String, ScreensaverVideo>(), changes) { value = MotionLibrary.installed(context) }
        LaunchedEffect(attempt) {
            loading = true
            index = MotionLibrary.index(context)
            loading = false
        }
        // Nothing tried is left on the TV.
        LaunchedEffect(Unit) {
            try {
                kotlinx.coroutines.awaitCancellation()
            } finally {
                withContext(NonCancellable) { MotionLibrary.clearTried(context) }
            }
        }
        Box(Modifier.fillMaxSize().dismissOnTap(onDismiss).background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
            Column(Modifier.width(880.dp).height(492.dp).consumeTaps().liquidGlass(28.dp).padding(start = 28.dp, end = 28.dp, top = 24.dp)) {
                BasicText(stringResource(R.string.ml_title), style = Type.LargeTitle)
                BasicText(stringResource(R.string.ml_subtitle), style = Type.Callout, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
                val list = index
                when {
                    list != null && list.items.isNotEmpty() -> Library(list, installed, active = trying == null, onOpen = { trying = it })
                    loading -> BasicText(stringResource(R.string.ml_loading), style = Type.Body)
                    else -> {
                        val retry = remember { FocusRequester() }
                        LaunchedEffect(Unit) { withFrameNanos { }; runCatching { retry.requestFocus() } }
                        BasicText(stringResource(R.string.ml_offline), style = Type.Body, modifier = Modifier.padding(bottom = 16.dp))
                        PillButton(stringResource(R.string.ml_retry), null, focusRequester = retry) { attempt++ }
                    }
                }
            }
        }
        trying?.let { item ->
            TryOut(
                item, installed[item.id],
                onSet = onChosen,
                onRemoved = { changes++ },
                onBack = { trying = null },
            )
        }
    }
}

@Composable
private fun Library(
    index: MotionLibrary.Index,
    installed: Map<String, ScreensaverVideo>,
    /** False under the film being tried; true again, focus goes back to its card. */
    active: Boolean,
    onOpen: (MotionLibrary.Item) -> Unit,
) {
    var category by remember { mutableStateOf<String?>(null) }
    var opened by remember { mutableStateOf<String?>(null) }
    val shown = remember(index, category) { index.items.filter { category == null || it.category == category } }
    val card = remember { FocusRequester() }
    val focusOn = opened?.takeIf { id -> shown.any { it.id == id } } ?: shown.firstOrNull()?.id
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        runCatching { card.requestFocus() }
    }
    // Room for the focused chip and card to grow, which the scrolling rows would cut off.
    LazyRow(
        Modifier.offset(x = (-8).dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    ) {
        item { PillButton(stringResource(R.string.ml_all), if (category == null) Glyph.Check else null) { category = null } }
        items(index.categories, key = { it.key }) { c ->
            PillButton(c.name, if (category == c.key) Glyph.Check else null) { category = c.key }
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = Modifier.offset(x = (-12).dp).width(848.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
    ) {
        items(shown, key = { it.id }) { item ->
            Card(item, item.id in installed, if (item.id == focusOn) card else null) { opened = item.id; onOpen(item) }
        }
    }
}

private val CardCorner = 14.dp

@Composable
private fun Card(item: MotionLibrary.Item, kept: Boolean, focusRequester: FocusRequester?, onClick: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val w = with(density) { 191.dp.roundToPx() }
    val h = with(density) { 107.dp.roundToPx() }
    val corner = with(density) { CardCorner.toPx() }
    val picture by produceState<ImageBitmap?>(null, item.poster, w, h) {
        val poster = MotionLibrary.poster(context, item) ?: return@produceState
        value = withContext(Dispatchers.Default) { smoothCut(poster, w, h, corner).asImageBitmap() }
    }
    Pressable(onClick = onClick, focusRequester = focusRequester, focusedScale = 1.07f) { state ->
        Column(Modifier.width(191.dp)) {
            Box(
                Modifier.size(191.dp, 107.dp)
                    .smoothBackground(if (picture == null) Palette.Fill else Color.Transparent, CardCorner)
                    .smoothBorder(if (state.focused) 3.dp else 1.dp, if (state.focused) Palette.Focus else Palette.Hairline, CardCorner),
            ) {
                picture?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
                if (kept) Box(
                    Modifier.align(Alignment.TopEnd).padding(7.dp).size(20.dp).clip(CircleShape).background(Palette.Focus),
                    contentAlignment = Alignment.Center,
                ) { GlyphIcon(Glyph.Check, Palette.OnFocus, 12.dp) }
            }
            Spacer(Modifier.height(7.dp))
            BasicText(
                item.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = Type.Caption.copy(color = if (state.focused) Palette.Label else Palette.SecondaryLabel),
            )
        }
    }
}

/** One wallpaper, full screen as it would be on Home, with what can be done with it along the bottom. */
@OptIn(UnstableApi::class)
@Composable
private fun TryOut(
    item: MotionLibrary.Item,
    kept: ScreensaverVideo?,
    onSet: () -> Unit,
    onRemoved: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(0f) }
    var film by remember { mutableStateOf<File?>(null) }
    var failed by remember { mutableStateOf<Int?>(null) }
    var working by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val poster by produceState<ImageBitmap?>(null, item.poster) { value = MotionLibrary.poster(context, item)?.asImageBitmap() }
    val main = remember { FocusRequester() }
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { main.requestFocus() } }

    LaunchedEffect(attempt) {
        failed = null
        // Downloaded before: from the TV, no web needed.
        film = kept?.file?.takeIf { it.isFile } ?: MotionLibrary.fetch(context, item) { progress = it }
        if (film == null) failed = R.string.ml_failed
    }
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
            repeatMode = Player.REPEAT_MODE_ONE
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            videoChangeFrameRateStrategy = C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { playing = true }
            override fun onPlayerError(error: PlaybackException) { playing = false; failed = R.string.ml_unplayable }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }
    LaunchedEffect(film) {
        val file = film ?: return@LaunchedEffect
        player.setMediaItem(MediaItem.fromUri(file.toUri()))
        player.prepare()
    }

    Box(Modifier.fillMaxSize().consumeTaps()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { FilmSlot(it).also { slot -> player.setVideoSurfaceView(slot.surface) } },
            onRelease = { player.clearVideoSurfaceView(it.surface) },
        )
        // The picture until the film's first frame, never the empty video plane.
        if (!playing) Box(Modifier.fillMaxSize().background(Color.Black)) {
            poster?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                .padding(start = 48.dp, end = 48.dp, top = 72.dp, bottom = 34.dp),
        ) {
            BasicText(item.name, style = Type.LargeTitle)
            val size = remember(item) { Formatter.formatShortFileSize(context, item.bytes) }
            BasicText(
                failed?.let { stringResource(it) } ?: listOfNotNull(
                    if (kept != null) stringResource(R.string.ml_kept, size) else stringResource(R.string.ml_size, size),
                    item.credit,
                ).joinToString(" · "),
                style = Type.Callout, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(
                    when {
                        working -> stringResource(R.string.ml_setting)
                        failed != null -> stringResource(R.string.ml_retry)
                        film == null -> stringResource(R.string.ml_fetching, (progress * 100).toInt())
                        else -> stringResource(R.string.ml_use)
                    },
                    if (film != null && failed == null) Glyph.Photo else null,
                    focusRequester = main,
                ) {
                    val ready = film
                    if (working) return@PillButton
                    if (failed != null) { film = null; progress = 0f; attempt++; return@PillButton }
                    if (ready == null) return@PillButton
                    working = true
                    scope.launch {
                        // The film is moved from under the player, which has it open.
                        player.stop()
                        if (MotionLibrary.use(context, item, ready)) {
                            // Chosen for its movement: always moving, except where the TV is too slow for that.
                            if (!AerialSettings.lite) AerialSettings.chooseWallpaperAlwaysMoves(true)
                            onSet()
                        } else {
                            working = false
                            failed = R.string.ml_no_room
                        }
                    }
                }
                if (kept != null && !working) PillButton(stringResource(R.string.ml_delete), Glyph.Trash) {
                    working = true
                    scope.launch {
                        player.stop()
                        MotionLibrary.remove(context, kept)
                        onRemoved()
                        onBack()
                    }
                }
            }
        }
    }
}

/** A pill, white when focused. */
@Composable
private fun PillButton(label: String, glyph: Glyph?, focusRequester: FocusRequester? = null, onClick: () -> Unit) {
    Pressable(onClick = onClick, focusRequester = focusRequester, focusedScale = 1.06f) { state ->
        val bg by animateColorAsState(if (state.focused) Palette.Focus else Palette.FillStrong, tween(140, easing = Motion.EaseOut), label = "pill-bg")
        val fg = if (state.focused) Palette.OnFocus else Palette.Label
        Row(
            Modifier.clip(RoundedCornerShape(50)).drawBehind { drawRect(bg) }.height(38.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            glyph?.let { GlyphIcon(it, fg, 14.dp) }
            BasicText(label, style = Type.Body.copy(color = fg), maxLines = 1)
        }
    }
}
