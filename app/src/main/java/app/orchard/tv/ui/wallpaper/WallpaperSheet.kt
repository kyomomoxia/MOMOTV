package app.orchard.tv.ui.wallpaper

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.orchard.tv.BuildConfig
import app.orchard.tv.WallpaperFocus
import app.orchard.tv.R
import app.orchard.tv.system.HomeStatus
import app.orchard.tv.update.Updates
import app.orchard.tv.guard.HomeGuardService
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.settings.ClockHours
import app.orchard.tv.settings.Restricted
import app.orchard.tv.settings.RestrictedKind
import app.orchard.tv.settings.FocusStyle
import app.orchard.tv.settings.PlateSwell
import app.orchard.tv.settings.SkyChoice
import app.orchard.tv.settings.SwitchEffect
import app.orchard.tv.settings.UiSounds
import app.orchard.tv.settings.Effects
import app.orchard.tv.system.Sounds
import app.orchard.tv.ui.components.Pressable
import app.orchard.tv.ui.components.consumeTaps
import app.orchard.tv.ui.components.liquidGlass
import app.orchard.tv.ui.components.smoothBackground
import app.orchard.tv.ui.components.smoothBorder
import app.orchard.tv.ui.components.smoothCut
import app.orchard.tv.ui.theme.Glyph
import app.orchard.tv.ui.theme.GlyphIcon
import app.orchard.tv.ui.theme.Motion
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.wallpaper.PhoneHotspot
import app.orchard.tv.wallpaper.PhoneInbox
import app.orchard.tv.wallpaper.PhoneServer
import app.orchard.tv.wallpaper.AerialFormats
import app.orchard.tv.wallpaper.AerialQuality
import app.orchard.tv.wallpaper.AerialSet
import app.orchard.tv.wallpaper.AerialStream
import app.orchard.tv.wallpaper.ScreensaverMode
import app.orchard.tv.system.SystemScreensaver
import app.orchard.tv.wallpaper.Wallpaper
import app.orchard.tv.wallpaper.WallpaperKind
import app.orchard.tv.wallpaper.Wallpapers
import app.orchard.tv.weather.Weather
import app.orchard.tv.weather.WeatherKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** The pages of MOMOTV's settings, in the order of the list on the left. */
private enum class Page(val title: Int, val glyph: Glyph) {
    Wallpaper(R.string.wp_wallpaper, Glyph.Photo),
    Home(R.string.st_page_home, Glyph.Home),
    Clock(R.string.st_page_clock, Glyph.CloudSun),
    Saver(R.string.wp_screensaver, Glyph.Moon),
    Feel(R.string.st_page_feel, Glyph.Speaker),
    Family(R.string.st_page_family, Glyph.Kids),
    Phone(R.string.st_page_phone, Glyph.Cast),
    About(R.string.cc_about, Glyph.Info),
}

/** The list's own item, where Left from the first control of a row leads. */
private val LocalPageList = compositionLocalOf { FocusRequester.Cancel }

/** What the interface is drawn at, and the largest picture the screen takes. */
private fun screenSizes(context: android.content.Context): Pair<String, String> {
    val dm = context.resources.displayMetrics
    @Suppress("DEPRECATION")
    val display = (context.getSystemService(android.content.Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay
    val ui = "${dm.widthPixels}×${dm.heightPixels}"
    if (Build.VERSION.SDK_INT < 23) return ui to ui
    val best = display.supportedModes.maxByOrNull { it.physicalWidth.toLong() * it.physicalHeight } ?: return ui to ui
    return ui to "${maxOf(best.physicalWidth, best.physicalHeight)}×${minOf(best.physicalWidth, best.physicalHeight)}"
}

/**
 * MOMOTV's settings, a page of its own over the whole screen: the list on the left, the page of the
 * item in focus on the right. Right (or OK) goes into the page, Left comes back to the list, Back
 * closes. The phone page has the same settings, where sending photos and videos is easy.
 */
@Composable
fun WallpaperSheet(
    visible: Boolean,
    focusTarget: WallpaperFocus = WallpaperFocus.Default,
    onDismiss: () -> Unit,
    hiddenCount: Int,
    onHiddenApps: () -> Unit,
    /** The online library of moving wallpapers. */
    onMotion: () -> Unit,
    onHomeLock: (on: Boolean) -> Unit,
    onStartScreensaver: () -> Unit,
    onPin: (on: Boolean) -> Unit,
    /** Kids and Elders mode's setup (behind the PIN). */
    onKids: () -> Unit,
    /** Whether Aerial is the home screen or guarded, for the About group. */
    homeStatus: HomeStatus,
    /** Control Center's update page, for a new version. */
    onUpdate: () -> Unit,
    /** The settings are all the way in (true) or not: Home need not draw under them then. */
    onSettled: (Boolean) -> Unit = {},
    /** Draw them once, nearly clear, so that their first opening is not their first draw (HomeScreen). */
    warm: Boolean = false,
) {
    val context = LocalContext.current
    val hiddenAppsFocus = remember { FocusRequester() }
    val motionFocus = remember { FocusRequester() }
    val items = remember { Page.entries.associateWith { FocusRequester() } }
    // Kept while MOMOTV runs: coming back from the PIN or the hidden apps opens the same page.
    var page by remember { mutableStateOf(Page.Wallpaper) }
    var phoneUrl by remember { mutableStateOf<String?>(null) }
    var qr by remember { mutableStateOf<ImageBitmap?>(null) }

    BackHandler(enabled = visible, onBack = onDismiss)

    // The phone page listens all along (PhoneServer.listen); the address is read again each time,
    // as the TV's may have changed.
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        val url = withContext(Dispatchers.IO) { PhoneServer.start(context) }
        phoneUrl = url
        qr = url?.let { withContext(Dispatchers.Default) { PhoneServer.qr(it).asImageBitmap() } }
    }

    val shown = remember { MutableTransitionState(false) }
    shown.targetState = visible
    val settled = shown.isIdle && shown.currentState
    LaunchedEffect(settled) { onSettled(settled) }

    LaunchedEffect(visible, focusTarget) {
        if (visible) when (focusTarget) {
            WallpaperFocus.Motion -> page = Page.Wallpaper
            WallpaperFocus.HiddenApps -> page = Page.Home
            WallpaperFocus.Default -> Unit
        }
    }
    // Coming back to a control on a page: wait until the page has settled before asking for focus.
    LaunchedEffect(visible, focusTarget, settled) {
        if (!visible || !settled || focusTarget == WallpaperFocus.Default) return@LaunchedEffect
        withFrameNanos { }
        runCatching { (if (focusTarget == WallpaperFocus.Motion) motionFocus else hiddenAppsFocus).requestFocus() }
    }

    val rows: @Composable ColumnScope.(Page, FocusRequester) -> Unit = { which, entry ->
        when (which) {
            Page.Wallpaper -> {
                WallpaperRows(entry)
                Group { note ->
                    SettingRow(R.string.ml_title, stringResource(R.string.ml_hint), note, first = true) {
                        ActionChip(stringResource(R.string.ml_browse), Glyph.ChevronRight, onMotion, focusRequester = motionFocus)
                    }
                }
                // Only for the owner's videos: whether keys stop them. The aerial films always move.
                if (Wallpapers.isVideo()) Group { note ->
                    Choices(
                        R.string.st_play, stringResource(R.string.st_play_hint), note,
                        listOf(false to R.string.st_play_still, true to R.string.st_play_always),
                        AerialSettings.wallpaperAlwaysMoves, AerialSettings::chooseWallpaperAlwaysMoves, first = true,
                    )
                }
                // Only for "My Photos, in turn": how often the next photo comes (issue #1314).
                if (Wallpapers.selectedId == Wallpapers.ROTATE_PHOTOS) Group { note ->
                    Choices(
                        R.string.st_photo_every, stringResource(R.string.st_photo_every_hint), note,
                        AerialSettings.PHOTO_MINUTES.map { m ->
                            m to when {
                                m >= AerialSettings.DAY_MINUTES -> stringResource(R.string.st_photo_every_day)
                                m >= 60 -> stringResource(R.string.kids_h, m / 60)
                                else -> stringResource(R.string.kids_m, m)
                            }
                        },
                        AerialSettings.photoMinutes, { AerialSettings.choosePhotoMinutes(it); Wallpapers.rotateIfDue() }, first = true,
                    )
                }
            }
            Page.Home -> {
                // What is on Home and where; then the clock; then how the remote feels.
                Group { note ->
                    Choices(
                        R.string.st_layout, stringResource(R.string.st_home_layout_hint), note,
                        listOf(true to R.string.st_home_one_row, false to R.string.st_home_standard),
                        AerialSettings.oneRowHome, AerialSettings::chooseOneRowHome, first = true, entry = entry,
                    )
                    // Two rows show the second row whole; only one row has a peek to hide.
                    if (AerialSettings.oneRowHome) Choices(
                        R.string.st_peek, stringResource(R.string.st_peek_hint), note,
                        listOf(true to R.string.st_peek_show, false to R.string.st_peek_hide),
                        AerialSettings.peekNextRow, AerialSettings::choosePeekNextRow,
                    )
                    Choices(
                        R.string.st_columns, stringResource(R.string.st_columns_hint), note,
                        AerialSettings.HOME_COLUMNS.map { it to it.toString() },
                        AerialSettings.homeColumns, AerialSettings::chooseHomeColumns,
                    )
                    Choices(
                        R.string.st_plate, stringResource(R.string.st_plate_hint), note,
                        listOf(true to R.string.st_plate_glass, false to R.string.st_plate_none),
                        AerialSettings.homePlate, AerialSettings::chooseHomePlate,
                    )
                    if (AerialSettings.homePlate) Choices(
                        R.string.st_swell, stringResource(R.string.st_swell_hint), note,
                        listOf(PlateSwell.Wave to R.string.st_swell_wave, PlateSwell.Soft to R.string.st_swell_soft, PlateSwell.Off to R.string.st_off),
                        AerialSettings.plateSwell, AerialSettings::choosePlateSwell,
                    )
                    Choices(
                        R.string.st_names, stringResource(R.string.st_names_hint), note,
                        listOf(false to R.string.st_names_focused, true to R.string.st_names_all),
                        AerialSettings.showAllNames, AerialSettings::chooseShowAllNames,
                    )
                    Choices(
                        R.string.st_switch, null, note,
                        listOf(SwitchEffect.Sweep to R.string.st_switch_sweep, SwitchEffect.Bounce to R.string.st_switch_bounce, SwitchEffect.Calm to R.string.st_switch_calm),
                        AerialSettings.switchEffect, AerialSettings::chooseSwitchEffect,
                        hintOf = {
                            stringResource(
                                when (it) {
                                    SwitchEffect.Sweep -> R.string.st_switch_sweep_hint
                                    SwitchEffect.Bounce -> R.string.st_switch_bounce_hint
                                    SwitchEffect.Calm -> R.string.st_switch_calm_hint
                                },
                            )
                        },
                    )
                    Choices(
                        R.string.st_focus_style, null, note,
                        listOf(FocusStyle.HighContrast to R.string.st_focus_high, FocusStyle.Standard to R.string.st_focus_standard),
                        AerialSettings.focusStyle, AerialSettings::chooseFocusStyle,
                        hintOf = { stringResource(if (it == FocusStyle.HighContrast) R.string.st_focus_high_hint else R.string.st_focus_standard_hint) },
                    )
                    // Apps taken off Home are kept with the rest of how Home looks.
                    SettingRow(R.string.st_hidden_apps, stringResource(R.string.st_hidden_apps_hint), note) {
                        ActionChip(
                            if (hiddenCount == 0) stringResource(R.string.st_hidden_none) else stringResource(R.string.st_hidden_count, hiddenCount),
                            Glyph.ChevronRight,
                            onHiddenApps,
                            focusRequester = hiddenAppsFocus,
                        )
                    }
                    Choices(
                        R.string.st_home_lock, stringResource(R.string.st_home_lock_hint), note,
                        listOf(false to R.string.st_off, true to R.string.st_on),
                        AerialSettings.homeLocked, onHomeLock,
                    )
                }
            }
            Page.Clock -> {
                Group { note ->
                    Choices(
                        R.string.st_clock, stringResource(R.string.st_clock_hint), note,
                        listOf(false to R.string.st_clock_left, true to R.string.st_clock_right),
                        AerialSettings.clockRight, AerialSettings::chooseClockRight, first = true, entry = entry,
                    )
                    Choices(
                        R.string.st_clock_size, stringResource(R.string.st_clock_size_hint), note,
                        listOf(false to R.string.st_clock_small, true to R.string.st_clock_large),
                        AerialSettings.largeClock, AerialSettings::chooseLargeClock,
                    )
                    Choices(
                        R.string.st_clock_hours, stringResource(R.string.st_clock_hours_hint), note,
                        listOf(ClockHours.System to R.string.st_clock_hours_system, ClockHours.H24 to R.string.st_clock_hours_24, ClockHours.H12 to R.string.st_clock_hours_12),
                        AerialSettings.clockHours, AerialSettings::chooseClockHours,
                    )
                    Choices(
                        R.string.st_greeting, stringResource(R.string.st_greeting_hint), note,
                        listOf(true to R.string.st_on, false to R.string.st_off),
                        AerialSettings.greeting, AerialSettings::chooseGreeting,
                    )
                    Choices(
                        R.string.st_status, stringResource(R.string.st_status_hint), note,
                        listOf(true to R.string.st_on, false to R.string.st_off),
                        AerialSettings.showStatus, AerialSettings::chooseShowStatus,
                    )
                    Choices(
                        R.string.wp_weather, null, note,
                        listOf(true to R.string.st_on, false to R.string.st_off),
                        AerialSettings.showWeather, AerialSettings::chooseShowWeather,
                    )
                    Choices(
                        R.string.st_sky, stringResource(R.string.st_sky_hint), note,
                        listOf(
                            SkyChoice.Follow to R.string.st_sky_follow, SkyChoice.Rain to R.string.st_sky_rain, SkyChoice.Snow to R.string.st_sky_snow,
                            SkyChoice.Sun to R.string.st_sky_sun, SkyChoice.Off to R.string.st_off,
                        ),
                        AerialSettings.sky, AerialSettings::chooseSky,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Group(stringResource(if (Weather.chosen) R.string.wp_weather_chosen else R.string.wp_weather_guessed)) { note ->
                    SettingRow(R.string.wp_weather_city, null, note, first = true) { WeatherValue() }
                }
            }
            Page.Saver -> {
                Group { note ->
                    // The note is the focused chip's (the chosen one's on "Start Now"), issue #1782.
                    var focusedMode by remember { mutableStateOf<ScreensaverMode?>(null) }
                    val mode = focusedMode ?: Wallpapers.screensaver
                    SettingRow(
                        R.string.ss_kind,
                        when {
                            mode == ScreensaverMode.Videos -> stringResource(R.string.ss_videos_hint)
                            mode == ScreensaverMode.System -> stringResource(R.string.ss_system_hint)
                            mode == ScreensaverMode.Sleep -> stringResource(R.string.ss_sleep_hint)
                            // Following the wallpaper is what the chosen mode does until one is picked.
                            mode == Wallpapers.screensaver && Wallpapers.screensaverFollows -> stringResource(R.string.ss_follow_hint)
                            AerialSettings.backStartsScreensaver -> stringResource(R.string.ss_back_hint)
                            else -> null
                        },
                        note, first = true,
                    ) { ScreensaverChoice(onStartScreensaver, onFocusMode = { focusedMode = it }, entry = entry) }
                    // Only the qualities this TV can play; a 1080p-only TV has nothing to choose.
                    val qualities = remember { AerialFormats.supported(context) }
                    if (qualities.size > 1) {
                        // The films kept on the TV (AerialSet, AerialStream): how many, how much
                        // space at most, and how they change. In place of the quality's own note,
                        // as a note shows two lines at most.
                        val keeps = stringResource(
                            R.string.ss_aerial_keeps,
                            remember { android.text.format.Formatter.formatShortFileSize(context, AerialStream.keepLimit(context)) },
                            AerialSet.MAX,
                        )
                        Choices(
                            R.string.ss_quality, keeps, note,
                            listOf(AerialQuality.Auto to R.string.ss_quality_auto, AerialQuality.Hd to R.string.ss_quality_hd) +
                                listOf(AerialQuality.Uhd to R.string.ss_quality_uhd, AerialQuality.DolbyVision to R.string.ss_quality_dv)
                                    .filter { it.first in qualities },
                            AerialSettings.aerialQuality, AerialSettings::chooseAerialQuality,
                        )
                    }
                    // The clock screensaver is its clock, and the others show none.
                    if (Wallpapers.screensaver == ScreensaverMode.Aerial || Wallpapers.screensaver == ScreensaverMode.Photos) Choices(
                        R.string.ss_show_time, stringResource(R.string.ss_show_time_hint), note,
                        listOf(true to R.string.st_on, false to R.string.st_off),
                        AerialSettings.screensaverClock, AerialSettings::chooseScreensaverClock,
                    )
                    if (Wallpapers.screensaver == ScreensaverMode.Aerial || Wallpapers.screensaver == ScreensaverMode.Photos) Choices(
                        R.string.ss_show_caption, stringResource(R.string.ss_show_caption_hint), note,
                        listOf(true to R.string.st_on, false to R.string.st_off),
                        AerialSettings.screensaverCaption, AerialSettings::chooseScreensaverCaption,
                    )
                    // The firmware's screensaver starts on the firmware's timer: Aerial's delay
                    // did nothing there, and Xiaomi's 1 minute came before the 5 chosen (issue #675).
                    if (Wallpapers.screensaver == ScreensaverMode.System) SettingRow(R.string.ss_delay, null, note) {
                        val delay = remember { SystemScreensaver.firmwareDelayMs(context) }
                        BasicText(
                            when {
                                delay == null -> stringResource(R.string.ss_delay_system)
                                delay == 0L -> stringResource(R.string.ss_delay_system_off)
                                else -> stringResource(R.string.ss_delay_system_minutes, ((delay + 30_000) / 60_000).coerceAtLeast(1).toInt())
                            },
                            style = Type.Body.copy(color = Palette.SecondaryLabel),
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    } else Choices(
                        R.string.ss_delay, null, note,
                        AerialSettings.screensaverChoices.map {
                            it to if (it == AerialSettings.NEVER) stringResource(R.string.ss_never) else stringResource(R.string.ss_minutes, it)
                        },
                        AerialSettings.screensaverMinutes, AerialSettings::chooseScreensaverMinutes,
                    )
                    Choices(
                        R.string.ss_back, stringResource(R.string.ss_back_choice_hint), note,
                        listOf(true to R.string.ss_back_on, false to R.string.ss_back_off),
                        AerialSettings.backStartsScreensaver, AerialSettings::chooseBackStartsScreensaver,
                    )
                }
            }
            Page.Feel -> {
                Group { note ->
                    Choices(
                        R.string.st_sounds, null, note, first = true, entry = entry, options =
                        listOf(UiSounds.Tv to R.string.st_sounds_tv, UiSounds.Aerial to R.string.st_sounds_aerial, UiSounds.Off to R.string.st_off),
                        current = AerialSettings.uiSounds, choose = { AerialSettings.chooseUiSounds(it); Sounds.prepare() },
                        hintOf = {
                            when (it) {
                                UiSounds.Tv -> stringResource(R.string.st_sounds_tv_hint)
                                UiSounds.Aerial -> stringResource(R.string.st_sounds_hint)
                                UiSounds.Off -> null
                            }
                        },
                    )
                    Choices(
                        R.string.st_effects, null, note,
                        listOf(Effects.Auto to R.string.st_effects_auto, Effects.Full to R.string.st_effects_full, Effects.Lite to R.string.st_effects_lite),
                        AerialSettings.effects, AerialSettings::chooseEffects,
                        hintOf = {
                            stringResource(
                                if (it == Effects.Auto && AerialSettings.lowEnd) R.string.st_effects_auto_lite_hint
                                else R.string.st_effects_hint,
                            )
                        },
                    )
                    SettingRow(R.string.st_screen, stringResource(R.string.st_screen_hint), note) {
                        val sizes = remember { screenSizes(context) }
                        BasicText(
                            stringResource(R.string.st_screen_value, sizes.first, sizes.second),
                            style = Type.Body.copy(color = Palette.SecondaryLabel), modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                }
            }
            Page.Family -> {
                Group(stringResource(R.string.st_pin_hint)) { note ->
                    SettingRow(R.string.st_pin, null, note, first = true) {
                        // No scroll of its own here: About sits below now, and a scroll to the
                        // bottom after the focus's own made the sheet jump on every Up (#1606).
                        PinChoice(onPin, entry)
                    }
                    SettingRow(R.string.st_kids, stringResource(R.string.st_kids_hint), note) {
                        ActionChip(
                            when {
                                !Restricted.enabled -> stringResource(R.string.st_off)
                                Restricted.kind == RestrictedKind.Kids -> stringResource(R.string.kids_kind_kids)
                                else -> stringResource(R.string.kids_kind_elders)
                            },
                            Glyph.ChevronRight,
                            onKids,
                        )
                    }
                }
            }
            Page.Phone -> PhonePage(phoneUrl, qr, entry)
            Page.About -> {
                Group(stringResource(R.string.cc_about_version, Updates.current) + " · " + BuildConfig.FLAVOR + " · " + stringResource(R.string.cc_about_author)) { note ->
                    val latest = Updates.available
                    SettingRow(R.string.cc_about_update, null, note, first = true) {
                        run {
                            ActionChip(
                                latest?.let { stringResource(R.string.cc_update_to, it) } ?: stringResource(R.string.cc_update_check),
                                Glyph.ChevronRight,
                                // The update page looks for itself as it opens.
                                onClick = onUpdate, focusRequester = entry,
                            )
                        }
                    }
                    val (dot, label) = when (homeStatus) {
                        HomeStatus.Default -> Palette.Green to R.string.cc_home_default
                        HomeStatus.Guarded -> Palette.Green to R.string.cc_home_guarded
                        HomeStatus.NotDefault -> Palette.Orange to R.string.cc_home_not_default
                    }
                    // Not a control: shown as a row of the group, without focus.
                    Box(Modifier.padding(start = 18.dp).fillMaxWidth().height(1.dp).background(Palette.Hairline))
                    Row(Modifier.fillMaxWidth().height(58.dp).padding(start = 18.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicText(stringResource(label), style = Type.Body, modifier = Modifier.weight(1f), maxLines = 1)
                        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                    }
                }
            }
        }
    }

    // The settings as they open, or (takeFocus false) drawn once nearly clear for the warm-up.
    val sheet: @Composable (takeFocus: Boolean) -> Unit = { takeFocus ->
        val into = remember { FocusRequester() }
        // Follows the item in focus a moment behind, so running down the list does not build every page.
        var showing by remember { mutableStateOf(page) }
        LaunchedEffect(page) {
            if (showing != page) delay(PAGE_AFTER_MS)
            showing = page
        }
        if (takeFocus && focusTarget == WallpaperFocus.Default) LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { items.getValue(page).requestFocus() }
        }
        Row(
            Modifier
                .fillMaxSize()
                .consumeTaps()
                // Glass made from the wallpaper itself, opaque: the app grid must not show through.
                // In "Follow App" mode the glass is only a tint, so there is a floor under it.
                .background(Color(0xFF0A0C12))
                .liquidGlass(0.dp)
                .background(Color.Black.copy(alpha = 0.34f))
                .padding(start = 48.dp, end = 44.dp, top = 40.dp),
        ) {
            Column(Modifier.width(226.dp).fillMaxHeight()) {
                BasicText(stringResource(R.string.wp_title), style = Type.LargeTitle, modifier = Modifier.padding(start = 6.dp))
                Spacer(Modifier.height(18.dp))
                Page.entries.forEachIndexed { index, item ->
                    PageItem(
                        item, chosen = page == item, focusRequester = items.getValue(item),
                        modifier = Modifier.focusProperties {
                            left = FocusRequester.Cancel
                            right = into
                            if (index == 0) up = FocusRequester.Cancel
                            if (index == Page.entries.lastIndex) down = FocusRequester.Cancel
                        },
                        dot = item == Page.About && Updates.available != null,
                        onFocused = { page = item },
                    ) { runCatching { into.requestFocus() } }
                    Spacer(Modifier.height(6.dp))
                }
            }
            Spacer(Modifier.width(38.dp))
            CompositionLocalProvider(LocalPageList provides items.getValue(page)) {
                key(showing) {
                    val scroll = rememberScrollState()
                    val come = remember { Animatable(if (takeFocus) 0f else 1f) }
                    LaunchedEffect(Unit) { come.animateTo(1f, tween(220, easing = Motion.EaseOut)) }
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                alpha = come.value
                                translationY = (1f - come.value) * 10.dp.toPx()
                            }
                            // Up and Down stay in the page: from its ends they found the list.
                            .focusProperties {
                                onExit = {
                                    if (requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down) cancelFocusChange()
                                }
                            }
                            .focusGroup()
                            .verticalScroll(scroll)
                            .latestBringIntoView(scroll),
                    ) {
                        BasicText(stringResource(showing.title), style = Type.LargeTitle, modifier = Modifier.padding(start = 4.dp))
                        Spacer(Modifier.height(20.dp))
                        rows(showing, into)
                        Spacer(Modifier.height(30.dp))
                    }
                }
            }
        }
    }

    // The first opening composed all of it and gave the GPU its pictures, glyphs and shaders for
    // the first time (a sheet then: frames of 250 and 316 ms on Xiaomi MiTV-MFTR0). Drawn once at
    // 1% while Home is idle, without focus (HomeScreen, as Control Center), it is like the next.
    if (warm && !visible) Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.01f }) { sheet(false) }
    AnimatedVisibility(
        visibleState = shown,
        enter = fadeIn(tween(240, easing = Motion.EaseOut)) + slideInVertically(tween(380, easing = Motion.Drawer)) { it / 14 },
        exit = fadeOut(tween(180, easing = Motion.EaseOut)),
        modifier = Modifier.fillMaxSize(),
    ) { sheet(true) }
}

private const val PAGE_AFTER_MS = 110L

/** One page in the list: white in focus, and marked while its page is the one shown. */
@Composable
private fun PageItem(
    page: Page,
    chosen: Boolean,
    focusRequester: FocusRequester,
    modifier: Modifier,
    dot: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    Pressable(onClick = onClick, focusRequester = focusRequester, focusedScale = 1.03f, modifier = modifier) { state ->
        LaunchedEffect(state.focused) { if (state.focused) onFocused() }
        val bg by animateColorAsState(
            when {
                state.focused -> Palette.Focus
                chosen -> Palette.FillStrong
                else -> Color.White.copy(alpha = 0.05f)
            },
            tween(140, easing = Motion.EaseOut), label = "page-bg",
        )
        val fg = if (state.focused) Palette.OnFocus else Palette.Label
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).drawBehind { drawRect(bg) }.height(43.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphIcon(page.glyph, fg, 19.dp)
            Spacer(Modifier.width(13.dp))
            BasicText(stringResource(page.title), style = Type.Body.copy(color = fg), maxLines = 1, modifier = Modifier.weight(1f))
            if (dot) Box(Modifier.size(8.dp).clip(CircleShape).background(Palette.Blue))
        }
    }
}

/**
 * Every wallpaper in one row, in the order most people want them: the moving aerial, Bing's photo
 * of the day, the owner's own photos, then a few of the built-in pictures and "Follow App". Past
 * daily photos and the rest of the built-ins are left out unless one of them is the current
 * choice. The focused card's note is under the row, as under a group of settings.
 */
@Composable
private fun WallpaperRows(first: FocusRequester) {
    val items = Wallpapers.items
    val selected = Wallpapers.selectedId
    val dailyTitle = stringResource(R.string.wp_daily_latest)
    val rotateTitle = stringResource(R.string.wp_photos_rotate)
    val videosTitle = stringResource(R.string.wp_videos_rotate)
    val list = remember(items, selected, dailyTitle, rotateTitle, videosTitle) {
        buildList {
            addAll(items.filter { it.kind == WallpaperKind.Auto })
            addAll(items.filter { it.kind == WallpaperKind.Live })
            // Each video on its own, and with two or more one card that plays them in turn (#762).
            val videos = items.filter { it.kind == WallpaperKind.Video && it.id != Wallpapers.VIDEOS }
            if (videos.size > 1 || selected == Wallpapers.VIDEOS) add(Wallpaper(Wallpapers.VIDEOS, WallpaperKind.Video, videosTitle))
            addAll(videos)
            if (items.any { it.kind == WallpaperKind.Daily }) add(Wallpaper(Wallpapers.LATEST_DAILY, WallpaperKind.Daily, dailyTitle))
            addAll(items.filter { it.kind == WallpaperKind.Daily && it.id == selected })
            val photos = items.filter { it.kind == WallpaperKind.Photo }
            // With two or more, one card takes turns through all of them, one a day (#27).
            if (photos.size > 1) add(Wallpaper(Wallpapers.ROTATE_PHOTOS, WallpaperKind.Photo, rotateTitle))
            addAll(photos)
            addAll(items.filter { it.kind == WallpaperKind.Builtin && (it.id in Wallpapers.FEATURED_BUILTINS || it.id == selected) })
            // The inputs' pictures last: a choice for a home with a set-top box, not the usual one.
            addAll(items.filter { it.kind == WallpaperKind.Source })
        }
    }
    var note by remember { mutableStateOf<String?>(null) }
    // A row clips to its bounds, and the focused card grows by 8%: room on the left for that,
    // with the row moved back by as much so the cards still line up with the titles.
    LazyRow(
        modifier = Modifier.offset(x = (-10).dp).drawWithContent {
            // Keep the cards out of the phone column on old GPUs (#557), independently of the
            // scroll layer's clip. Leave vertical room for the focused card's 8% zoom.
            val focusRoom = 16.dp.toPx()
            clipRect(top = -focusRoom, bottom = size.height + focusRoom) {
                this@drawWithContent.drawContent()
            }
        },
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(start = 14.dp, end = 24.dp, top = 6.dp, bottom = 4.dp),
    ) {
        items(list, key = { it.id }) { wp ->
            val hint = wallpaperNote(wp)
            WallpaperCard(wp, if (wp === list.first()) first else null, onFocused = { note = hint })
        }
    }
    Box(Modifier.height(42.dp).padding(start = 4.dp, top = 8.dp)) {
        note?.let { BasicText(it, style = Type.Caption.copy(color = Palette.TertiaryLabel), maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}

/** What a wallpaper card is, for the note under the row; null where its picture says it all. */
@Composable
private fun wallpaperNote(wp: Wallpaper): String? = when {
    wp.kind == WallpaperKind.Live -> stringResource(R.string.wp_live)
    wp.id == Wallpapers.VIDEOS -> stringResource(R.string.wp_videos_note)
    wp.kind == WallpaperKind.Video -> stringResource(R.string.wp_video_note)
    wp.kind == WallpaperKind.Source -> stringResource(R.string.wp_source_note)
    wp.id == Wallpapers.LATEST_DAILY -> stringResource(R.string.wp_daily_note)
    wp.id == Wallpapers.ROTATE_PHOTOS -> stringResource(R.string.wp_photos_rotate_note)
    wp.kind == WallpaperKind.Photo -> stringResource(R.string.wp_photo_note)
    wp.kind == WallpaperKind.Auto -> stringResource(R.string.wp_auto_note)
    wp.kind == WallpaperKind.Daily -> wp.caption
    else -> null
}

private val CardCorner = 12.dp

@Composable
private fun WallpaperCard(wp: Wallpaper, focusRequester: FocusRequester?, onFocused: () -> Unit) {
    val selected = Wallpapers.selectedId == wp.id
    val list = LocalPageList.current
    // A moving wallpaper's card is made again when the frame it stopped on changes, also while the
    // sheet is open: the film stopped as the sheet opened is decoded seconds later (Xiaomi MiTV-MFTR0).
    val picture = if (wp.kind == WallpaperKind.Live || wp.kind == WallpaperKind.Video) Wallpapers.pictureVersion else 0
    // The picture is cut to the card's continuous outline once, at the size it is drawn, so the
    // card is one image draw and nothing is clipped (see SmoothCorners.kt).
    val density = LocalDensity.current
    val cardW = with(density) { 168.dp.roundToPx() }
    val cardH = with(density) { 94.dp.roundToPx() }
    val corner = with(density) { CardCorner.toPx() }
    val thumb by produceState<ImageBitmap?>(null, wp.id, Wallpapers.items, picture, cardW, cardH) {
        value = withContext(Dispatchers.Default) {
            Wallpapers.thumbnail(wp.id)?.let { smoothCut(it, cardW, cardH, corner).asImageBitmap() }
        }
    }
    Pressable(onClick = { Wallpapers.select(wp.id) }, focusRequester = focusRequester, focusedScale = 1.08f, modifier = if (focusRequester == null) Modifier else Modifier.focusProperties { left = list }) { state ->
        LaunchedEffect(state.focused) { if (state.focused) onFocused() }
        Column(Modifier.width(168.dp)) {
            Box(
                Modifier
                    .size(168.dp, 94.dp)
                    .smoothBackground(if (thumb == null) Palette.Fill else Color.Transparent, CardCorner)
                    .smoothBorder(
                        if (state.focused || selected) 3.dp else 1.dp,
                        when {
                            state.focused -> Palette.Focus
                            selected -> Palette.Focus.copy(alpha = 0.55f)
                            else -> Palette.Hairline
                        },
                        CardCorner,
                    ),
            ) {
                thumb?.let {
                    Canvas(Modifier.fillMaxSize()) {
                        drawImage(it, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
                    }
                }
                if (selected) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(7.dp).size(22.dp).clip(CircleShape).background(Palette.Focus),
                        contentAlignment = Alignment.Center,
                    ) { GlyphIcon(Glyph.Check, Palette.OnFocus, 13.dp) }
                }
                // The aerial wallpaper moves; its card shows the last frame it stopped on.
                if (wp.kind == WallpaperKind.Live || wp.kind == WallpaperKind.Video) {
                    GlyphIcon(Glyph.Play, Color.White, 22.dp, Modifier.align(Alignment.BottomStart).padding(7.dp))
                }
                // An input's picture cannot be copied for a card: its mark over the dark picture.
                if (wp.kind == WallpaperKind.Source) {
                    GlyphIcon(Glyph.Hdmi, Color.White, 34.dp, Modifier.align(Alignment.Center))
                }
            }
            Spacer(Modifier.height(6.dp))
            BasicText(
                wp.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = Type.Caption.copy(color = if (state.focused) Palette.Label else Palette.SecondaryLabel),
            )
        }
    }
}

/**
 * A card of setting rows, as in tvOS Settings, with one note under it: the focused row's, or
 * [note] when the row has none or focus is elsewhere. The note keeps two lines of room so the
 * sheet does not shift as focus moves.
 */
@Composable
private fun Group(note: String? = null, rows: @Composable ColumnScope.(note: (String?) -> Unit) -> Unit) {
    var focusedNote by remember { mutableStateOf<String?>(null) }
    var inside by remember { mutableStateOf(false) }
    var height by remember { mutableStateOf(0f) }
    // A focused row asks the sheet to show it from its top down to the group's note: the
    // screensaver's group sits at the sheet's bottom, and showing the row alone (on TV, Compose
    // keeps a focused row about a third down) left the quality's note below the screen. One
    // request, so the sheet scrolls once; a second scroll after the focus's own made the sheet
    // jump back and forth on every press (TCL MT5879).
    val withNote = remember {
        @OptIn(ExperimentalFoundationApi::class)
        object : BringIntoViewResponder {
            override fun calculateRectForParent(localRect: Rect) =
                Rect(localRect.left, localRect.top, localRect.right, maxOf(localRect.bottom, height))
            override suspend fun bringChildIntoView(localRect: () -> Rect?) {}
        }
    }
    @OptIn(ExperimentalFoundationApi::class)
    Column(Modifier.fillMaxWidth().onSizeChanged { height = it.height.toFloat() }.bringIntoViewResponder(withNote)) {
        Column(
            Modifier
                .fillMaxWidth()
                .smoothBackground(Color.White.copy(alpha = 0.05f), 16.dp)
                .onFocusChanged { inside = it.hasFocus },
        ) { rows { focusedNote = it } }
        Box(Modifier.height(38.dp).padding(start = 16.dp, top = 7.dp)) {
            (if (inside) focusedNote ?: note else note)?.let {
                BasicText(it, style = Type.Caption.copy(color = Palette.TertiaryLabel), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * One row: the setting's name on the left, its control on the right, a hairline above all but the first.
 * The note follows [hint] while the row has focus: a hint that describes one option changes as
 * focus moves along the chips or a chip is chosen (issue #1782: it stayed the one from when the
 * row took focus).
 */
@Composable
private fun SettingRow(label: Int, hint: String?, note: (String?) -> Unit, first: Boolean = false, control: @Composable () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused, hint) { if (focused) note(hint) }
    if (!first) Box(Modifier.padding(start = 18.dp).fillMaxWidth().height(1.dp).background(Palette.Hairline))
    Row(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .padding(start = 18.dp, end = 10.dp)
            .onFocusChanged {
                // At once as well, so the row above's note does not show for a frame under this row.
                if (it.hasFocus && !focused) note(hint)
                focused = it.hasFocus
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(stringResource(label), style = Type.Body, modifier = Modifier.weight(1f), maxLines = 1)
        control()
    }
}

/**
 * A row of chips for one of a few values. With [hintOf], the note is the focused chip's (the
 * chosen one's before a chip has focus), not one for the row.
 */
@Composable
private fun <T> Choices(
    label: Int,
    hint: String?,
    note: (String?) -> Unit,
    options: List<Pair<T, Any>>,
    current: T,
    choose: (T) -> Unit,
    first: Boolean = false,
    hintOf: (@Composable (T) -> String?)? = null,
    /** Where focus comes into the page: this row's first chip. */
    entry: FocusRequester? = null,
) {
    var focusedValue by remember { mutableStateOf<T?>(null) }
    val rowHint = if (hintOf != null) hintOf(focusedValue ?: current) else hint
    SettingRow(label, rowHint, note, first) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            options.forEachIndexed { index, (value, text) ->
                Chip(
                    if (text is Int) stringResource(text) else text.toString(),
                    on = current == value,
                    onFocused = if (hintOf != null) ({ focusedValue = value }) else null,
                    rowStart = index == 0,
                    rowEnd = index == options.lastIndex,
                    focusRequester = entry.takeIf { index == 0 },
                ) { choose(value) }
            }
        }
    }
}

/** Parental PIN on or off; either way goes through the PIN pad (issue #10). */
@Composable
private fun PinChoice(onPin: (on: Boolean) -> Unit, entry: FocusRequester) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(false to R.string.st_pin_off, true to R.string.st_pin_on).forEachIndexed { index, (on, label) ->
            Chip(
                stringResource(label), on = AerialSettings.pinSet == on,
                rowStart = index == 0, rowEnd = index == 1, focusRequester = entry.takeIf { index == 0 },
            ) {
                if (AerialSettings.pinSet != on) onPin(on)
            }
        }
    }
}

/** Where the weather is for and what it is now. The city is set on the phone page. */
@Composable
private fun WeatherValue() {
    val w = Weather.now
    val place = Weather.place
    val kind = w?.let {
        stringResource(
            when (it.kind) {
                WeatherKind.Clear -> R.string.wx_clear
                WeatherKind.PartlyCloudy -> R.string.wx_partly_cloudy
                WeatherKind.Cloudy -> R.string.wx_cloudy
                WeatherKind.Fog -> R.string.wx_fog
                WeatherKind.Rain -> R.string.wx_rain
                WeatherKind.Snow -> R.string.wx_snow
                WeatherKind.Thunder -> R.string.wx_thunder
            },
        )
    }
    BasicText(
        if (w != null) listOfNotNull(place, stringResource(R.string.weather_temperature, w.celsius) + " $kind").joinToString(" · ") else stringResource(R.string.wp_weather_none),
        style = Type.Body.copy(color = Palette.SecondaryLabel),
        modifier = Modifier.padding(end = 8.dp),
    )
}

/** A pill to pick one of a few options: a check on the chosen one, white when focused. */
@Composable
private fun Chip(
    label: String,
    on: Boolean,
    onFocused: (() -> Unit)? = null,
    compact: Boolean = false,
    rowStart: Boolean = false,
    rowEnd: Boolean = false,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    val list = LocalPageList.current
    Pressable(
        onClick = onClick, focusRequester = focusRequester, focusedScale = 1.06f,
        modifier = Modifier.focusProperties {
            if (rowStart) left = list
            if (rowEnd) right = FocusRequester.Cancel
        },
    ) { state ->
        if (onFocused != null) LaunchedEffect(state.focused) { if (state.focused) onFocused() }
        val bg by animateColorAsState(
            when {
                state.focused -> Palette.Focus
                on -> Palette.FillStrong
                else -> Palette.Fill
            },
            tween(140, easing = Motion.EaseOut), label = "chip-bg",
        )
        val fg = if (state.focused) Palette.OnFocus else Palette.Label
        Row(
            Modifier.clip(RoundedCornerShape(50)).drawBehind { drawRect(bg) }.height(40.dp).padding(horizontal = if (compact) 15.dp else 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
        ) {
            if (on) GlyphIcon(Glyph.Check, fg, 14.dp)
            BasicText(label, style = Type.Body.copy(color = fg))
        }
    }
}

/** A pill that does something rather than choosing a value: white when focused, a glyph after its label. */
@Composable
private fun ActionChip(label: String, glyph: Glyph, onClick: () -> Unit, focusRequester: FocusRequester? = null) {
    val list = LocalPageList.current
    Pressable(
        onClick = onClick, focusRequester = focusRequester, focusedScale = 1.06f,
        modifier = Modifier.focusProperties {
            left = list
            right = FocusRequester.Cancel
        },
    ) { state ->
        val bg by animateColorAsState(if (state.focused) Palette.Focus else Palette.FillStrong, tween(140, easing = Motion.EaseOut), label = "action-bg")
        val fg = if (state.focused) Palette.OnFocus else Palette.Label
        Row(
            Modifier.clip(RoundedCornerShape(50)).drawBehind { drawRect(bg) }.height(40.dp).padding(start = 20.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(label, style = Type.Body.copy(color = fg))
            GlyphIcon(glyph, fg, 18.dp)
        }
    }
}

@Composable
private fun ScreensaverChoice(onStart: () -> Unit, onFocusMode: (ScreensaverMode?) -> Unit, entry: FocusRequester) {
    // Standby only where the guard can put the TV to sleep (issue #1436), or still chosen.
    val sleep = remember { HomeGuardService.canSleep } || Wallpapers.screensaver == ScreensaverMode.Sleep
    val modes = listOf(
        ScreensaverMode.Aerial to R.string.ss_aerial,
        ScreensaverMode.Photos to R.string.ss_photos,
        ScreensaverMode.Clock to R.string.ss_clock,
        ScreensaverMode.Videos to R.string.ss_videos,
        ScreensaverMode.System to R.string.ss_system,
    ).let { if (sleep) it + (ScreensaverMode.Sleep to R.string.ss_sleep) else it }
    val hasStart = Wallpapers.screensaver != ScreensaverMode.Sleep
    // The choice first, then the action that tries it.
    // Six choices with Standby: narrower chips and gaps, so the row's label keeps its room.
    Row(horizontalArrangement = Arrangement.spacedBy(if (sleep) 8.dp else 10.dp)) {
        modes.forEachIndexed { index, (mode, label) ->
            Chip(
                stringResource(label), on = Wallpapers.screensaver == mode, compact = sleep,
                onFocused = { onFocusMode(mode) },
                rowStart = index == 0, rowEnd = !hasStart && index == modes.lastIndex, focusRequester = entry.takeIf { index == 0 },
            ) { Wallpapers.chooseScreensaver(mode) }
        }
        if (!sleep) Spacer(Modifier.width(6.dp))
        // Nothing to try with Standby: starting it puts the TV to sleep. With its chip the row has
        // no room for "Start Now" in words (it wrapped to two lines and pushed the row's label out,
        // TCL MT5879): the play glyph alone then, still read out by its name.
        val start = stringResource(R.string.ss_start)
        if (hasStart) Pressable(
            onClick = onStart, focusedScale = 1.06f, label = start,
            modifier = Modifier.focusProperties { right = FocusRequester.Cancel },
        ) { state ->
            LaunchedEffect(state.focused) { if (state.focused) onFocusMode(null) }
            val bg by animateColorAsState(if (state.focused) Palette.Focus else Palette.FillStrong, tween(140, easing = Motion.EaseOut), label = "ss-start")
            val fg = if (state.focused) Palette.OnFocus else Palette.Label
            Row(
                Modifier.clip(RoundedCornerShape(50)).drawBehind { drawRect(bg) }.height(40.dp).then(if (sleep) Modifier.width(40.dp) else Modifier.padding(horizontal = 20.dp)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (sleep) Arrangement.Center else Arrangement.spacedBy(8.dp),
            ) {
                GlyphIcon(Glyph.Play, fg, 14.dp)
                if (!sleep) BasicText(start, style = Type.Body.copy(color = fg), maxLines = 1)
            }
        }
    }
}

/**
 * Sending photos and videos from a phone: over the network both are on, or, for a phone that is on
 * another one or on none, over a Wi-Fi the TV opens itself ([PhoneHotspot]) while this page is up.
 */
@Composable
private fun PhonePage(url: String?, qr: ImageBitmap?, entry: FocusRequester) {
    val context = LocalContext.current
    var own by remember { mutableStateOf(false) }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) PhoneHotspot.start(context) else PhoneHotspot.refused()
    }
    fun open() {
        val permission = PhoneHotspot.permission
        if (permission == null || PhoneHotspot.allowed(context)) PhoneHotspot.start(context)
        else runCatching { allow.launch(permission) }.onFailure { PhoneHotspot.refused() }
    }
    DisposableEffect(Unit) {
        PhoneInbox.forget()
        onDispose { PhoneHotspot.stop() }
    }
    Group { note ->
        Choices(
            R.string.ph_way, null, note,
            listOf(false to R.string.ph_way_same, true to R.string.ph_way_own), own,
            { if (it != own) { own = it; if (it) open() else PhoneHotspot.stop() } }, first = true, entry = entry,
            hintOf = { stringResource(if (it) R.string.ph_way_own_hint else R.string.ph_way_same_hint) },
        )
    }
    Spacer(Modifier.height(4.dp))
    if (!own) Row(verticalAlignment = Alignment.CenterVertically) {
        CodeCard(qr, 200.dp)
        Spacer(Modifier.width(28.dp))
        Column(Modifier.weight(1f)) {
            BasicText(stringResource(R.string.wp_phone_title), style = Type.Title)
            Spacer(Modifier.height(8.dp))
            BasicText(stringResource(if (url != null) R.string.wp_phone_body else R.string.wp_phone_offline), style = Type.Body.copy(color = Palette.SecondaryLabel, lineHeight = 21.sp))
            if (url != null) {
                Spacer(Modifier.height(12.dp))
                // The whole address, token and all, to type into a computer's browser.
                BasicText(url.removePrefix("http://"), style = Type.Body)
            }
        }
    } else when (val state = PhoneHotspot.state) {
        is PhoneHotspot.State.On -> HotspotCodes(state)
        is PhoneHotspot.State.Failed -> HotspotFailed(state.why) {
            // The button goes as it opens: focus must not go with it.
            runCatching { entry.requestFocus() }
            PhoneHotspot.stop()
            open()
        }
        else -> BasicText(stringResource(R.string.ph_starting), style = Type.Title, modifier = Modifier.padding(start = 4.dp, top = 24.dp))
    }
    Spacer(Modifier.height(14.dp))
    val arriving = PhoneInbox.arriving
    val last = PhoneInbox.last
    when {
        arriving != null -> {
            BasicText(stringResource(R.string.ph_arriving, arriving.name, (arriving.fraction * 100).roundToInt()), style = Type.Body, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Palette.Fill)) {
                Box(Modifier.fillMaxWidth(arriving.fraction).fillMaxHeight().background(Palette.Blue))
            }
        }
        last != null -> Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(if (last.second) Glyph.Check else Glyph.Info, if (last.second) Palette.Green else Palette.Orange, 18.dp)
            Spacer(Modifier.width(8.dp))
            BasicText(stringResource(if (last.second) R.string.ph_kept else R.string.ph_not_kept), style = Type.Body)
        }
    }
}

/** The two codes, in the order they are scanned. */
@Composable
private fun HotspotCodes(on: PhoneHotspot.State.On) {
    val codes by produceState<Pair<ImageBitmap, ImageBitmap>?>(null, on) {
        value = withContext(Dispatchers.Default) {
            PhoneServer.qr(PhoneHotspot.wifiCode(on.ssid, on.password)).asImageBitmap() to PhoneServer.qr(on.address).asImageBitmap()
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(30.dp)) {
        Column(Modifier.weight(1f)) {
            Step(1, stringResource(R.string.ph_step_join))
            CodeCard(codes?.first, 158.dp)
            Spacer(Modifier.height(9.dp))
            BasicText(stringResource(R.string.ph_network, on.ssid), style = Type.Callout, maxLines = 1)
            BasicText(stringResource(R.string.ph_password, on.password), style = Type.Callout, maxLines = 1)
        }
        Column(Modifier.weight(1f)) {
            Step(2, stringResource(R.string.ph_step_open))
            CodeCard(codes?.second, 158.dp)
            Spacer(Modifier.height(9.dp))
            BasicText(on.address.removePrefix("http://"), style = Type.Callout, maxLines = 1)
        }
    }
    // Once a file comes the phone has got through, and the room is for how far it is.
    if (PhoneInbox.arriving != null || PhoneInbox.last != null) return
    Spacer(Modifier.height(10.dp))
    BasicText(stringResource(R.string.ph_no_internet), style = Type.Callout.copy(color = Palette.Orange, lineHeight = 18.sp))
}

@Composable
private fun Step(number: Int, text: String) {
    Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(Palette.Blue), contentAlignment = Alignment.Center) {
            BasicText(number.toString(), style = Type.Body)
        }
        Spacer(Modifier.width(9.dp))
        BasicText(text, style = Type.Headline, maxLines = 1)
    }
}

@Composable
private fun HotspotFailed(why: PhoneHotspot.Why, retry: () -> Unit) {
    val context = LocalContext.current
    val list = LocalPageList.current
    BasicText(
        stringResource(
            when (why) {
                PhoneHotspot.Why.Permission -> R.string.ph_failed_permission
                PhoneHotspot.Why.WifiOff -> R.string.ph_failed_wifi
                PhoneHotspot.Why.Location -> R.string.ph_failed_location
                PhoneHotspot.Why.Unsupported -> R.string.ph_failed_unsupported
            },
        ),
        style = Type.Body.copy(lineHeight = 22.sp), modifier = Modifier.padding(start = 4.dp, top = 10.dp),
    )
    Spacer(Modifier.height(14.dp))
    val settings = when (why) {
        PhoneHotspot.Why.Permission -> android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
        PhoneHotspot.Why.WifiOff, PhoneHotspot.Why.Unsupported -> android.provider.Settings.ACTION_WIFI_SETTINGS
        PhoneHotspot.Why.Location -> android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PhoneButton(stringResource(R.string.ph_retry), Modifier.focusProperties { left = list }) { retry() }
        PhoneButton(stringResource(R.string.ph_settings), Modifier) {
            val intent = android.content.Intent(settings).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            if (why == PhoneHotspot.Why.Permission) intent.data = android.net.Uri.fromParts("package", context.packageName, null)
            runCatching { context.startActivity(intent) }
        }
    }
}

@Composable
private fun PhoneButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    Pressable(onClick = onClick, focusedScale = 1.06f, modifier = modifier) { state ->
        val bg by animateColorAsState(if (state.focused) Palette.Focus else Palette.FillStrong, tween(140, easing = Motion.EaseOut), label = "phone-button")
        Row(Modifier.clip(RoundedCornerShape(50)).drawBehind { drawRect(bg) }.height(42.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(label, style = Type.Body.copy(color = if (state.focused) Palette.OnFocus else Palette.Label))
        }
    }
}

@Composable
private fun CodeCard(qr: ImageBitmap?, size: Dp) {
    Box(
        Modifier.size(size).smoothBackground(Color.White, 16.dp).padding(13.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (qr != null) {
            Image(qr, contentDescription = null, contentScale = ContentScale.Fit, filterQuality = FilterQuality.None, modifier = Modifier.fillMaxSize())
        } else {
            GlyphIcon(Glyph.Offline, Color.Black.copy(alpha = 0.35f), 40.dp)
        }
    }
}
