package com.music.bitchord.ui.onboarding

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.ThemeMode
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.spotify_logo
import com.music.bitchord.sharedui.resources.ytmusic_logo
import com.music.bitchord.ui.StartCover
import com.music.bitchord.ui.components.AccentChoice
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.LocalAppBackdrop
import com.music.bitchord.ui.components.SquirclePillShape
import com.music.bitchord.ui.components.accentColor
import com.music.bitchord.ui.components.glassPress
import com.music.bitchord.ui.components.pageBackdrop
import com.music.bitchord.ui.components.rememberPageBackdrop
import com.music.bitchord.ui.components.shown
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.IllustrationCard
import com.music.bitchord.ui.screens.PreviewTiles
import com.music.bitchord.ui.screens.ROW_INSET
import com.music.bitchord.ui.screens.RowDivider
import com.music.bitchord.ui.screens.SettingsGroup
import com.music.bitchord.ui.screens.SettingsRow
import com.music.bitchord.ui.screens.TransferChooser
import com.music.bitchord.ui.screens.TransferDone
import com.music.bitchord.ui.screens.localizedLabel
import com.music.bitchord.ui.screens.themePreview
import com.music.bitchord.ui.screens.transitionPreview
import com.music.bitchord.ui.splash.LogoLanding
import com.music.bitchord.ui.welcome.WelcomePalette
import com.music.bitchord.ui.welcome.WelcomeVideo
import com.music.bitchord.ui.welcome.welcomePalette
import dev.auden.connect.ui.activity
import dev.auden.library.Service
import dev.auden.transfer.TransferSession
import dev.auden.transfer.services.ServiceConnect
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// The steps, in order.
private const val MUSIC = 0
private const val IMPORT = 1
private const val PROFILE = 2
private const val GREETING = 3
private const val PREFERENCES = 4
private const val DONE = 5

/** How long the last page is left alone before the app is built under it. */
private const val APP_PREPARE_DELAY_MS = 700L

/** Pages are read on a phone and stay that wide on a tablet. */
private val PageWidth = 560.dp

/** The app's one curve: a spring with no bounce. */
internal fun <T> settle(visibility: T? = null) = spring(dampingRatio = 1f, stiffness = 300f, visibilityThreshold = visibility)

/** Room for the bar over a page, under the status bar's. */
private val BarRoom = 72.dp

/**
 * The first-run setup: the listener's music, their profile, a greeting, a few preferences and the way in. The logo's clip
 * opens it and closes it, and its drops play behind the pages between, which are made of the app's own liquid glass over
 * them. The bar has the switch for that glass, so it is met in use and can be turned off there and then ([SetupBar]).
 *
 * One video is decoded at a time, and the app is not built underneath until the last page (see [StartCover]).
 */
@Composable
fun OnboardingScreen(
    initialName: String,
    initialPhoto: String?,
    spotifyConnected: Boolean,
    youtubeConnected: Boolean,
    authInProgress: Boolean,
    smartFade: Boolean,
    reduceBlur: Boolean,
    reduceMotion: Boolean,
    importBusy: Boolean,
    onConnectSpotify: () -> Unit,
    onConnectYoutube: () -> Unit,
    onImportBackup: () -> Unit,
    onImportPlaylist: () -> Unit,
    onRequestMusicPermission: () -> Unit,
    onChoosePhoto: () -> Unit,
    onSaveName: (String) -> Unit,
    onSaveSmartFade: (Boolean) -> Unit,
    onSaveReduceBlur: (Boolean) -> Unit,
    onFinish: () -> Unit,
) {
    var page by rememberSaveable { mutableIntStateOf(MUSIC) }
    var name by rememberSaveable { mutableStateOf(initialName) }
    var nameEdited by rememberSaveable { mutableStateOf(false) }
    var photo by rememberSaveable { mutableStateOf(initialPhoto) }
    var pendingService by rememberSaveable { mutableStateOf("") }
    var authWasOpened by rememberSaveable { mutableStateOf(false) }
    // Where Profile's Back leads: the import page when the music came from there, else the choice before it.
    var cameFromImport by rememberSaveable { mutableStateOf(false) }
    fun back(from: Int) = if (from == PROFILE && !cameFromImport) MUSIC else (from - 1).coerceAtLeast(MUSIC)
    LaunchedEffect(initialPhoto) { photo = initialPhoto }
    // A restored backup can bring a name with it; it fills the field until the listener types their own.
    LaunchedEffect(initialName) { if (!nameEdited) name = initialName }
    val p = welcomePalette()
    com.music.bitchord.ui.theme.SystemBarIcons(dark = p.light)
    val context = LocalContext.current
    val transfer by TransferSession.state.collectAsState()
    val selection by TransferSession.selection.collectAsState()
    // A sign-in opened from here comes back here: connected, it goes straight on to choosing what to bring; closed
    // without connecting, it leaves the listener on the sources they were looking at.
    LaunchedEffect(spotifyConnected, youtubeConnected, pendingService, authInProgress) {
        when {
            pendingService == "spotify" && spotifyConnected -> { pendingService = ""; authWasOpened = false; TransferSession.open(Service.SPOTIFY) }
            pendingService == "youtube" && youtubeConnected -> { pendingService = ""; authWasOpened = false; TransferSession.open(Service.YT_MUSIC) }
            authInProgress -> authWasOpened = true
            pendingService.isNotEmpty() && authWasOpened && !authInProgress -> { pendingService = ""; authWasOpened = false }
        }
    }
    DisposableEffect(Unit) { onDispose { StartCover.setupEnds() } }
    LaunchedEffect(page) {
        if (page != MUSIC) {
            // Once the next page has come in.
            delay(APP_PREPARE_DELAY_MS)
            StartCover.setupOpened()
        }
        if (page == DONE) {
            StartCover.appWanted = true
            StartCover.setupEnds()
        }
    }
    val locked = importBusy || transfer is TransferSession.State.Running
    val choosing = page == IMPORT && transfer is TransferSession.State.Choosing
    var forward by remember { mutableStateOf(true) }
    fun go(to: Int) { forward = to > page; page = to }
    fun goBack() {
        if (locked) return
        if (choosing) TransferSession.reset() else go(back(page))
    }
    BackHandler(enabled = locked || page > MUSIC) { goBack() }
    // The pages make their own room for the keyboard; left to itself the window would also move up, and twice as far.
    val window = remember(context) { context.activity()?.window }
    DisposableEffect(window) {
        val before = window?.attributes?.softInputMode
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        onDispose { if (before != null) window.setSoftInputMode(before) }
    }
    val dropScope = rememberCoroutineScope()
    val drop = remember { PortraitDrop(dropScope) }
    // The one of its two pages the listener's picture is on, or was on last.
    var portraitPage by remember { mutableIntStateOf(if (page == GREETING) GREETING else PROFILE) }
    if (page == PROFILE || page == GREETING) portraitPage = page
    val onDrop = animateFloatAsState(if (page == PROFILE || page == GREETING) 1f else 0f, settle(), label = "drop")
    // Two pictures of the page: what is under its glass, and all of it, for the bar that lies over both.
    val stage = rememberPageBackdrop(p.bg)
    val whole = rememberPageBackdrop(p.bg)

    Box(
        Modifier
            .fillMaxSize()
            .background(p.bg)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Box(Modifier.fillMaxSize().pageBackdrop(whole)) {
            // The logo's clip opens the setup and closes it; the drops play behind everything between, and stand back a
            // little behind the pages with more to read.
            val dim = animateFloatAsState(if (page == IMPORT || page == PREFERENCES) 0.6f else 1f, settle(), label = "dim")
            Box(Modifier.fillMaxSize().pageBackdrop(stage)) {
                ClipStage(
                    clip = if (page == MUSIC || page == DONE) p.logoLoop else p.dropsLoop,
                    p = p,
                    withIntro = page == MUSIC,
                    still = reduceMotion,
                    covered = authInProgress || choosing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = ClipTop)
                        .graphicsLayer {
                            alpha = dim.value
                            // Its drop stays behind the listener's picture, wherever the keyboard leaves room for that.
                            val scale = 1f + (drop.scale - 1f) * onDrop.value
                            scaleX = scale
                            scaleY = scale
                            translationY = drop.shift.toPx() * onDrop.value
                        },
                )
            }
            CompositionLocalProvider(LocalSetupStage provides stage) {
                if (choosing) {
                    Chooser((transfer as TransferSession.State.Choosing).offer, selection.count, p) { TransferSession.startSelected(context) }
                } else {
                    AnimatedContent(
                        targetState = page,
                        transitionSpec = {
                            if (reduceMotion) {
                                fadeIn(settle()) togetherWith fadeOut(settle())
                            } else {
                                val dir = if (forward) 1 else -1
                                (slideInHorizontally(settle(IntOffset.VisibilityThreshold)) { it / 3 * dir } + fadeIn(settle())) togetherWith
                                    (slideOutHorizontally(settle(IntOffset.VisibilityThreshold)) { -it / 3 * dir } + fadeOut(settle()))
                            }
                        },
                        label = "onboarding",
                        modifier = Modifier.fillMaxSize(),
                    ) { step ->
                        when (step) {
                            MUSIC -> LogoPage(
                                p = p,
                                text = stringResource(R.string.setup_welcome_title),
                                detail = stringResource(R.string.setup_music_body),
                            ) {
                                OnboardingButton(stringResource(R.string.setup_bring_music), onClick = { go(IMPORT) })
                                GlassButton(stringResource(R.string.setup_start_fresh)) { cameFromImport = false; go(PROFILE) }
                            }
                            IMPORT -> ImportPage(
                                p = p,
                                transfer = transfer,
                                spotifyConnected = spotifyConnected,
                                youtubeConnected = youtubeConnected,
                                onSpotify = { if (spotifyConnected) TransferSession.open(Service.SPOTIFY) else { pendingService = "spotify"; onConnectSpotify() } },
                                onYoutube = { if (youtubeConnected) TransferSession.open(Service.YT_MUSIC) else { pendingService = "youtube"; onConnectYoutube() } },
                                onBackup = onImportBackup,
                                onPlaylist = onImportPlaylist,
                                onPhone = onRequestMusicPermission,
                                onContinue = { TransferSession.reset(); cameFromImport = true; go(PROFILE) },
                            )
                            PROFILE -> {
                                val focus = LocalFocusManager.current
                                val submit = {
                                    val n = name.trim()
                                    if (n.isNotEmpty()) { focus.clearFocus(); name = n; onSaveName(n); go(GREETING) }
                                }
                                PortraitPage(
                                    p = p,
                                    title = stringResource(R.string.setup_profile_title),
                                    body = stringResource(R.string.setup_profile_body),
                                    drop = drop.takeIf { page == PROFILE },
                                    footer = {
                                        NameField(name, onChange = { nameEdited = true; name = it.take(40) }, onDone = submit)
                                        OnboardingButton(stringResource(R.string.setup_continue), onClick = submit, enabled = name.isNotBlank())
                                    },
                                )
                            }
                            GREETING -> PortraitPage(
                                p = p,
                                title = stringResource(R.string.setup_greeting, name.trim()),
                                body = stringResource(R.string.setup_greeting_body),
                                drop = drop.takeIf { page == GREETING },
                                footer = { OnboardingButton(stringResource(R.string.setup_continue), onClick = { go(PREFERENCES) }) },
                            )
                            PREFERENCES -> FormPage(
                                p = p,
                                title = stringResource(R.string.setup_preferences_title),
                                body = stringResource(R.string.setup_preferences_body),
                                footer = { OnboardingButton(stringResource(R.string.setup_continue), onClick = { go(DONE) }) },
                            ) {
                                GlassShelf(still = reduceMotion)
                                PreferenceCards(smartFade, onSaveSmartFade)
                            }
                            else -> LogoPage(
                                p = p,
                                text = stringResource(R.string.setup_done_title, name.trim()),
                                detail = stringResource(R.string.setup_done_body),
                            ) { OnboardingButton(stringResource(R.string.setup_enter_auden), onFinish) }
                        }
                    }
                    // One picture for the two pages about the listener: it stays while their words slide past under it, and comes
                    // and goes with the first and the last of them.
                    val dir = if (forward) 1 else -1
                    AnimatedVisibility(
                        visible = page == PROFILE || page == GREETING,
                        enter = if (reduceMotion) fadeIn(settle()) else slideInHorizontally(settle(IntOffset.VisibilityThreshold)) { it / 3 * dir } + fadeIn(settle()),
                        exit = if (reduceMotion) fadeOut(settle()) else slideOutHorizontally(settle(IntOffset.VisibilityThreshold)) { -it / 3 * dir } + fadeOut(settle()),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
                            val size = drop.size
                            if (size > 0.dp) {
                                Box(Modifier.offset { IntOffset(0, (drop.middle - size / 2).roundToPx()) }) {
                                    Portrait(name, photo, size, onEdit = onChoosePhoto.takeIf { portraitPage == PROFILE })
                                }
                            }
                        }
                    }
                }
            }
        }

        CompositionLocalProvider(LocalAppBackdrop provides whole) {
            SetupBar(
                shown = page > MUSIC,
                canGoBack = !locked,
                solid = reduceBlur,
                onSolid = onSaveReduceBlur,
                onBack = ::goBack,
                modifier = Modifier.align(Alignment.TopCenter).widthIn(max = PageWidth),
            )
        }

        AnimatedVisibility(importBusy, enter = fadeIn(settle()), exit = fadeOut(settle()), modifier = Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize().background(p.bg.copy(alpha = 0.7f)).pointerInput(Unit) { detectTapGestures { } },
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.widthIn(max = 320.dp)) {
                    SettingsGroup(topSpacing = 0.dp) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(stringResource(R.string.transfer_loading), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                            Bar(null)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The clip behind the pages. Going from one to another the first is taken off before the second is put on, so there is
 * never more than one being decoded, and a clip is not shown until it has a picture.
 */
@Composable
private fun ClipStage(clip: Int?, p: WelcomePalette, withIntro: Boolean, still: Boolean, covered: Boolean, modifier: Modifier) {
    var shown by remember { mutableStateOf<Int?>(null) }
    var stage by remember { mutableStateOf(p) }
    var hasPicture by remember { mutableStateOf(false) }
    var introSeen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(withIntro) { if (!withIntro) introSeen = true }
    val alpha = remember { Animatable(0f) }
    // The launch splash has a video of its own: this one is set up under it but takes no decoder until it is over. Then the splash brings its logo to where
    // the intro has it, and the intro goes on from that frame once the splash is gone (see [LogoLanding]).
    val wanted = clip.takeUnless { StartCover.splashing && !LogoLanding.isExpected }
    var landsOnIntro by remember { mutableStateOf(false) }
    LaunchedEffect(wanted, p) {
        if (shown != wanted) {
            // A clip of the other theme would show as a square on the new page, so it does not fade.
            if (stage !== p) alpha.snapTo(0f) else alpha.animateTo(0f, settle())
            hasPicture = false
            landsOnIntro = StartCover.splashing && withIntro
            shown = wanted
            stage = p
        }
        if (shown != null) {
            snapshotFlow { hasPicture }.first { it }
            if (landsOnIntro && StartCover.splashing) {
                LogoLanding.isClipReady = true
                snapshotFlow { LogoLanding.hasLanded || !StartCover.splashing }.first { it }
                alpha.snapTo(1f)
            }
            alpha.animateTo(1f, settle())
        }
    }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    Box(modifier.fillMaxWidth().aspectRatio(1f).onGloballyPositioned { LogoLanding.clip = it.boundsInRoot() }) {
        shown?.let { res ->
            key(res) {
                WelcomeVideo(
                    // Standing still, the loop's first picture is the logo; the intro's is an empty page.
                    intro = if (withIntro && !introSeen && !still) stage.intro else null,
                    loop = res,
                    play = !still && !covered && !StartCover.splashing && lifecycle.isAtLeast(Lifecycle.State.STARTED),
                    load = !StartCover.splashing || LogoLanding.isClipWanted,
                    startMs = if (landsOnIntro) LogoLanding.INTRO_FROM_MS else 0L,
                    onFirstFrame = { hasPicture = true },
                    modifier = Modifier.graphicsLayer { this.alpha = alpha.value },
                )
            }
        }
    }
}

/** What a page is there to do: the capsule the app's alerts answer with, in the accent, moving under a finger as the glass does. */
@Composable
private fun OnboardingButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    val fill = accentColor()
    val shape = remember { SquirclePillShape() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .then(if (enabled) Modifier.glassPress(shape) else Modifier)
            .background(fill, shape)
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        ButtonLabel(text, if (fill.luminance() > 0.55f) Color.Black else Color.White)
    }
}

/** The other thing a page can do: the same capsule, a drop of glass. */
@Composable
private fun GlassButton(text: String, onClick: () -> Unit) {
    GlassDrops(1) { drop ->
        Box(
            drop(0)
                .fillMaxWidth()
                .height(54.dp)
                .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { ButtonLabel(text, MaterialTheme.colorScheme.onBackground) }
    }
}

@Composable
private fun ButtonLabel(text: String, ink: Color) =
    Text(text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600), color = ink)

@Composable
private fun Footer(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.widthIn(max = PageWidth).fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** A page's large title and the line under it, in the middle. */
@Composable
private fun CentredWords(p: WelcomePalette, title: String, body: String) {
    Text(title, style = MaterialTheme.typography.displayLarge, color = p.fg, textAlign = TextAlign.Center)
    Text(
        body,
        style = MaterialTheme.typography.bodyLarge,
        color = p.fg.copy(alpha = 0.66f),
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
    )
}

/** A page the logo's clip has to itself, with its words at the foot. */
@Composable
private fun LogoPage(p: WelcomePalette, text: String, detail: String, footer: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.weight(1f).widthIn(max = PageWidth).fillMaxWidth().wrapContentHeight(Alignment.Bottom).padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { CentredWords(p, text, detail) }
        Footer(footer)
    }
}

/**
 * Where the listener's picture is, as the page it is on has room for it: its [size] and its [middle], down from the status
 * bar. The clip lies so that its drop is there too. From one page to the other it goes from where it was.
 */
@Stable
private class PortraitDrop(private val scope: CoroutineScope) {
    private var restSize by mutableStateOf(0.dp)
    private var restMiddle by mutableStateOf(0.dp)
    private var whole by mutableStateOf(0.dp)
    private var natural by mutableStateOf(0.dp)

    /** What is left of the way from the other page's place, as a share of how far that was. */
    private var left by mutableFloatStateOf(0f)
    private var fromSize = 0.dp
    private var fromMiddle = 0.dp
    private var page: Any? = null
    private var going: Job? = null

    val size: Dp get() = restSize + fromSize * left
    val middle: Dp get() = restMiddle + fromMiddle * left

    /** How far down the clip is moved, and how many times its size it is. */
    val shift: Dp get() = middle - natural
    val scale: Float get() = if (whole > 0.dp) size / whole else 1f

    /** [whole] and [natural] are the size and the middle of the drop in a clip that is left alone. */
    fun rest(page: Any, size: Dp, middle: Dp, whole: Dp, natural: Dp) {
        if (this.page != null && this.page !== page) {
            fromSize = this.size - size
            fromMiddle = this.middle - middle
            left = 1f
            going?.cancel()
            going = scope.launch { animate(1f, 0f, animationSpec = settle()) { value, _ -> left = value } }
        }
        this.page = page
        restSize = size
        restMiddle = middle
        this.whole = whole
        this.natural = natural
    }
}

/** The clip's top, under the status bar, and the size of its drop as it hangs in the middle of it, before it bursts. */
private val ClipTop = 24.dp
private const val DROP_SHARE = 482f / 1080f

/**
 * A page about the listener, with room for their picture, which is not on it but over both ([PortraitDrop]); the page the
 * listener is on is given [drop] to say where that is. The picture is the drop in the clip behind, of its size and in its place, so the drop is born
 * round it and its ring opens out of it. With the keyboard up both move up together, and shrink if there is less room yet.
 */
@Composable
private fun PortraitPage(
    p: WelcomePalette,
    title: String,
    body: String,
    drop: PortraitDrop?,
    footer: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val here = remember { Any() }
    val isTyping by remember(density) { derivedStateOf { ime.getBottom(density) > 0 } }
    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().statusBarsPadding().padding(top = BarRoom),
        ) {
            val whole = maxWidth * DROP_SHARE
            val size = minOf(whole, maxHeight - 12.dp).coerceAtLeast(48.dp)
            val rest = ClipTop + maxWidth / 2 - BarRoom
            val middle = rest.coerceAtMost(maxHeight - size / 2 - 8.dp).coerceAtLeast(size / 2)
            SideEffect { drop?.rest(here, size, middle + BarRoom, whole, rest + BarRoom) }
        }
        Column(Modifier.widthIn(max = PageWidth).padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.displayLarge, color = p.fg, textAlign = TextAlign.Center)
            // What it says has been read by the time the name is typed, and the picture needs the room more.
            AnimatedVisibility(
                !isTyping,
                enter = expandVertically(settle(IntSize.VisibilityThreshold)) + fadeIn(settle()),
                exit = shrinkVertically(settle(IntSize.VisibilityThreshold)) + fadeOut(settle()),
            ) {
                Text(
                    body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = p.fg.copy(alpha = 0.66f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                )
            }
        }
        Footer(footer)
    }
}

/** A page that asks for something: the app's large title, its cards at the foot where the thumb is, and the button under them. */
@Composable
private fun FormPage(
    p: WelcomePalette,
    title: String,
    body: String?,
    footer: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier
                .weight(1f)
                .widthIn(max = PageWidth)
                .fillMaxWidth()
                .wrapContentHeight(Alignment.Bottom)
                // Its room for the bar scrolls with it, so what goes up passes under the bar's glass.
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(top = BarRoom),
        ) {
            Text(title, style = MaterialTheme.typography.displayLarge, color = p.fg, modifier = Modifier.padding(horizontal = 20.dp))
            if (body != null) {
                Text(
                    body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = p.fg.copy(alpha = 0.66f),
                    modifier = Modifier.padding(horizontal = 20.dp).padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
            content()
        }
        Footer(footer)
    }
}

// ---- Music ----

/** What a service has, to tick what comes over, with the button that starts it held at the foot. */
@Composable
private fun Chooser(offer: TransferSession.Offer, count: Int, p: WelcomePalette, onStart: () -> Unit) {
    Box(Modifier.fillMaxSize().background(p.bg)) {
        TransferChooser(
            offer,
            contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + BarRoom),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(p.bg.copy(alpha = 0f), p.bg)))
                .padding(top = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Footer { OnboardingButton(stringResource(R.string.transfer_start_count, count), onStart, enabled = count > 0) }
        }
    }
}

/** Where the music comes from, the transfer as it runs, and what it brought. */
@Composable
private fun ImportPage(
    p: WelcomePalette,
    transfer: TransferSession.State,
    spotifyConnected: Boolean,
    youtubeConnected: Boolean,
    onSpotify: () -> Unit,
    onYoutube: () -> Unit,
    onBackup: () -> Unit,
    onPlaylist: () -> Unit,
    onPhone: () -> Unit,
    onContinue: () -> Unit,
) {
    AnimatedContent(transfer, contentKey = { it::class }, transitionSpec = { fadeIn(settle()) togetherWith fadeOut(settle()) }, label = "music") { state ->
        when (state) {
            is TransferSession.State.Loading -> FormPage(
                p = p,
                title = stringResource(R.string.setup_transfer_reading_title),
                body = null,
                footer = { Spacer(Modifier.height(54.dp)) },
            ) { ProgressCard(null, null) }
            is TransferSession.State.Running -> FormPage(
                p = p,
                title = stringResource(R.string.setup_transfer_running_title),
                body = stringResource(R.string.setup_transfer_wait),
                footer = { Spacer(Modifier.height(54.dp)) },
            ) {
                // Read live rather than from the state that opened the page, so the bar follows the transfer.
                val live = transfer as? TransferSession.State.Running
                ProgressCard(live?.fraction ?: 1f, live?.progress?.title)
            }
            is TransferSession.State.Done -> FormPage(
                p = p,
                title = stringResource(R.string.setup_transfer_done),
                body = stringResource(R.string.setup_transfer_done_body),
                footer = {
                    OnboardingButton(stringResource(R.string.setup_continue), onContinue)
                    GlassButton(stringResource(R.string.setup_import_more)) { TransferSession.reset() }
                },
            ) { TransferDone(state) }
            is TransferSession.State.Failed -> FormPage(
                p = p,
                title = stringResource(R.string.setup_transfer_failed_title),
                body = stringResource(R.string.transfer_failed),
                footer = {
                    OnboardingButton(stringResource(R.string.try_again), onClick = { TransferSession.open(state.service) })
                    GlassButton(stringResource(R.string.onboarding_back)) { TransferSession.reset() }
                },
            ) { }
            else -> FormPage(
                p = p,
                title = stringResource(R.string.setup_import_title),
                body = stringResource(R.string.setup_import_body),
                footer = { OnboardingButton(stringResource(R.string.setup_continue), onContinue) },
            ) {
                // Read through their web players: the sign-in is a sheet over this page, and what it connects goes on to the chooser.
                val webConnected by ServiceConnect.connected.collectAsState()
                GlassDrops(4, Modifier.padding(horizontal = 16.dp)) { drop ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ServiceDrop(
                                org.jetbrains.compose.resources.painterResource(Res.drawable.spotify_logo),
                                stringResource(R.string.setup_spotify), spotifyConnected, drop(0).weight(1f), onSpotify,
                            )
                            ServiceDrop(
                                org.jetbrains.compose.resources.painterResource(Res.drawable.ytmusic_logo),
                                stringResource(R.string.setup_youtube), youtubeConnected, drop(1).weight(1f), onYoutube,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ServiceDrop(
                                painterResource(R.drawable.apple_music_logo),
                                stringResource(R.string.apple_music), Service.APPLE_MUSIC in webConnected, drop(2).weight(1f),
                            ) { webService(Service.APPLE_MUSIC) }
                            ServiceDrop(
                                rememberVectorPainter(com.music.bitchord.ui.icons.ServiceGlyphs.Tidal),
                                stringResource(R.string.tidal), Service.TIDAL in webConnected, drop(3).weight(1f),
                            ) { webService(Service.TIDAL) }
                        }
                    }
                }
                SettingsGroup(topSpacing = 14.dp) {
                    SettingsRow(icon = SfIcons.MusicNote, title = stringResource(R.string.setup_phone_music), onClick = onPhone)
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.PlaylistPlay,
                        title = stringResource(R.string.setup_playlist_file),
                        subtitle = stringResource(R.string.setup_playlist_sub),
                        onClick = onPlaylist,
                    )
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.History,
                        title = stringResource(R.string.setup_backup),
                        subtitle = stringResource(R.string.setup_backup_sub),
                        onClick = onBackup,
                    )
                }
            }
        }
    }
}

/** A service, on a drop of glass: its mark and its name, and a tick once it is connected. */
@Composable
private fun ServiceDrop(logo: Painter, name: String, connected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    val state = stringResource(if (connected) R.string.transfer_connected else R.string.transfer_connect)
    Row(
        modifier
            .height(64.dp)
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
            .semantics { stateDescription = state }
            .padding(start = 18.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(logo, null, tint = ink, modifier = Modifier.size(26.dp))
        Text(
            name,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 11.dp),
        )
        if (connected) Icon(SfIcons.Check, null, tint = accentColor(), modifier = Modifier.size(18.dp))
    }
}

/** Opens the chooser for a connected service, or asks for its sign-in first. */
private fun webService(service: Service) {
    if (ServiceConnect.isConnected(service)) TransferSession.open(service) else ServiceConnect.request(service)
}

/** How far a transfer has got and what it is on, or that it is being read when [fraction] is null. */
@Composable
private fun ProgressCard(fraction: Float?, item: String?) {
    SettingsGroup(topSpacing = 0.dp) {
        Column(Modifier.padding(horizontal = ROW_INSET, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item ?: stringResource(R.string.transfer_loading).takeIf { fraction == null }.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (fraction != null) {
                    Text(
                        "${(fraction.coerceIn(0f, 1f) * 100).toInt()}%",
                        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
            Bar(fraction)
        }
    }
}

@Composable
private fun Bar(fraction: Float?) {
    val accent = accentColor()
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val shape = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
    if (fraction == null) {
        LinearProgressIndicator(shape, color = accent, trackColor = track)
    } else {
        val shown = animateFloatAsState(fraction.coerceIn(0f, 1f), settle(), label = "transfer")
        LinearProgressIndicator({ shown.value }, shape, color = accent, trackColor = track)
    }
}

// ---- Profile ----

/**
 * The listener's picture held in a drop of glass, or their initial until there is one. While it can be changed ([onEdit]) a
 * smaller drop hangs from it with the button for that, the two of them one liquid.
 */
@Composable
private fun Portrait(name: String, photo: String?, size: Dp, onEdit: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val label = stringResource(if (photo == null) R.string.setup_photo_optional else R.string.setup_change_photo)
    val silent = remember { MutableInteractionSource() }
    val tap = if (onEdit != null) Modifier.clickable(silent, indication = null, role = Role.Button, onClickLabel = label, onClick = onEdit) else Modifier
    // The button is let out of the picture and taken into it again.
    val out = animateFloatAsState(if (onEdit != null) 1f else 0f, settle(), label = "edit")
    GlassDrops(2, Modifier.size(size), reach = 22.dp) { drop ->
        Box(drop(0).fillMaxSize().then(tap), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().padding(size * 0.075f).clip(CircleShape), contentAlignment = Alignment.Center) {
                val initial = name.trim().take(1).uppercase()
                when {
                    photo != null -> AsyncImage(dev.auden.profile.ProfilePhoto.model(photo), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    initial.isNotEmpty() -> Text(initial, fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.SemiBold, color = scheme.onBackground)
                    else -> Icon(SfIcons.Person, null, tint = scheme.onBackground, modifier = Modifier.size(size * 0.4f))
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset { ((4.dp - EDIT_WAY * (1f - out.value)).roundToPx()).let { IntOffset(it, it) } }
                .layout { measurable, _ ->
                    val whole = EDIT_SIZE.roundToPx()
                    val now = (whole * out.value).roundToInt().coerceAtLeast(0)
                    val button = measurable.measure(Constraints.fixed(now, now))
                    layout(whole, whole) { button.place((whole - now) / 2, (whole - now) / 2) }
                }
                .then(drop(1))
                .then(tap),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (photo == null) SfIcons.Add else SfIcons.Pencil,
                label.takeIf { onEdit != null },
                tint = scheme.onBackground,
                modifier = Modifier.requiredSize(20.dp).graphicsLayer {
                    alpha = out.value.coerceIn(0f, 1f)
                    scaleX = out.value
                    scaleY = out.value
                },
            )
        }
    }
}

private val EDIT_SIZE = 48.dp

/** How far into the picture the button goes, each way. */
private val EDIT_WAY = 22.dp

/** The name, typed on a drop of glass the size of the button under it. */
@Composable
private fun NameField(name: String, onChange: (String) -> Unit, onDone: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center)
    GlassDrops(1) { drop ->
        BasicTextField(
            value = name,
            onValueChange = onChange,
            singleLine = true,
            cursorBrush = SolidColor(accentColor()),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            textStyle = style.copy(color = scheme.onBackground),
            modifier = drop(0).fillMaxWidth().height(58.dp),
            decorationBox = { field ->
                Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                    if (name.isEmpty()) Text(stringResource(R.string.setup_name_hint), style = style, color = scheme.onSurfaceVariant)
                    field()
                }
            },
        )
    }
}

// ---- Look and sound ----

/** The few settings worth meeting on the first day. Each is applied as it is touched, so this page is its own preview. */
@Composable
private fun PreferenceCards(smartFade: Boolean, onSmartFade: (Boolean) -> Unit) {
    val theme by AppSettings.themeMode.collectAsStateWithLifecycle()
    val accent by AppSettings.accentColor.collectAsStateWithLifecycle()
    val ink = MaterialTheme.colorScheme.onSurface
    SettingsGroup(topSpacing = 14.dp) {
        SettingsRow(title = stringResource(R.string.theme))
        PreviewTiles(
            items = ThemeMode.entries.toList(),
            selected = theme,
            label = { it.localizedLabel() },
            onSelect = AppSettings::setThemeMode,
            ratio = 1.2f,
            preview = { themePreview(it) },
        )
        RowDivider(start = ROW_INSET)
        SettingsRow(title = stringResource(R.string.accent_color))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = ROW_INSET - 6.dp, end = ROW_INSET - 6.dp, bottom = 12.dp),
        ) {
            AccentChoice.entries.forEach { choice ->
                val on = choice == accent
                val color = choice.shown()
                val label = choice.localizedLabel()
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.RadioButton) { AppSettings.setAccentColor(choice) }
                        .semantics { selected = on; contentDescription = label }
                        .padding(4.dp)
                        .then(if (on) Modifier.border(2.dp, color, CircleShape) else Modifier)
                        .padding(5.dp)
                        .background(color, CircleShape),
                )
            }
        }
    }
    SettingsGroup(topSpacing = 12.dp) {
        SettingsRow(
            title = stringResource(R.string.setup_automix),
            subtitle = stringResource(R.string.setup_automix_sub),
            onClick = { onSmartFade(!smartFade) },
            trailing = { IosSwitch(checked = smartFade, onCheckedChange = onSmartFade) },
        )
        IllustrationCard(height = 64.dp) { transitionPreview(seconds = if (smartFade) 6 else 0, smart = smartFade, ink = ink) }
    }
}
