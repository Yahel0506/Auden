package com.music.bitchord.ui.screens.playereditor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.CoverMode
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.ui.player.PlayerZone
import com.music.bitchord.ui.player.fullBleedArtworkAvailable
import com.music.bitchord.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.delay

/** Where the frame's parts sit on the 390 x 844 phone before the player has said, in the player's own dp. */
private fun defaultRect(zone: PlayerZone): Rect = when (zone) {
    PlayerZone.TOP_BAR -> Rect(0f, 28f, 390f, 76f)
    PlayerZone.COVER -> Rect(30f, 92f, 360f, 422f)
    PlayerZone.MINI_LYRICS -> Rect(30f, 620f, 360f, 654f)
    PlayerZone.VOLUME -> Rect(30f, 726f, 360f, 758f)
    PlayerZone.LYRICS_PANEL -> Rect(24f, 108f, 366f, 620f)
}

private val MainZones = listOf(PlayerZone.TOP_BAR, PlayerZone.COVER, PlayerZone.MINI_LYRICS, PlayerZone.VOLUME)

private fun PlayerZone.editorZone() = when (this) {
    PlayerZone.TOP_BAR -> PlayerEditorZone.TOP_BAR
    PlayerZone.COVER -> PlayerEditorZone.COVER
    PlayerZone.MINI_LYRICS -> PlayerEditorZone.MINI_LYRICS
    PlayerZone.VOLUME -> PlayerEditorZone.VOLUME
    PlayerZone.LYRICS_PANEL -> PlayerEditorZone.LYRICS
}

/**
 * The editor: the player, drawn as it is with the song that is playing, filling a dark stage that carries the cover's
 * colour, with the parts that can be changed outlined on it. Tapping a part opens its options in a panel; the options
 * that are not a part of the picture are a strip of cards under it, one showing at a time. Each change is written to the
 * settings as it is made, so the preview (which reads the same ones) answers at once. While a panel is up the frame moves
 * and shrinks so the part stays in view above it.
 */
@Composable
fun PlayerEditorScreen(
    data: PlayerPreviewData,
    windowWidth: Dp,
    initialZone: PlayerEditorZone?,
    initialOption: PlayerEditorOption?,
    onClose: () -> Unit,
    onLyricsSources: () -> Unit,
    onTranslationLanguage: () -> Unit,
    onSpotifyCanvasAuth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appScheme = MaterialTheme.colorScheme
    // The stage is dark whatever the app is; only the player in the frame keeps the app's own colours.
    MaterialTheme(
        colorScheme = editorColorScheme(appScheme),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
    ) {
        EditorStage(data, windowWidth, initialZone, initialOption, appScheme, onClose, onLyricsSources, onTranslationLanguage, onSpotifyCanvasAuth, modifier)
    }
}

@Composable
private fun EditorStage(
    data: PlayerPreviewData,
    windowWidth: Dp,
    initialZone: PlayerEditorZone?,
    initialOption: PlayerEditorOption?,
    appScheme: androidx.compose.material3.ColorScheme,
    onClose: () -> Unit,
    onLyricsSources: () -> Unit,
    onTranslationLanguage: () -> Unit,
    onSpotifyCanvasAuth: () -> Unit,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val hideHandle by AppSettings.hidePlayerHandle.collectAsStateWithLifecycle()
    val hideStatus by AppSettings.hideSongStatus.collectAsStateWithLifecycle()
    val hideMini by AppSettings.hideMiniLyrics.collectAsStateWithLifecycle()
    val hideVolume by AppSettings.hideVolumeBar.collectAsStateWithLifecycle()
    val coverMode by AppSettings.coverMode.collectAsStateWithLifecycle()

    var tab by rememberSaveable {
        mutableIntStateOf(if (initialZone == PlayerEditorZone.LYRICS || initialOption?.onLyrics == true) 1 else 0)
    }
    // A part's own panel, over everything; the options sheet stays at the foot, up or down.
    var panel by remember { mutableStateOf<PanelTarget.Zone?>(null) }
    val openZone = panel?.zone
    var sheetOpen by remember { mutableStateOf(false) }
    var sheetHighlight by remember { mutableStateOf<PlayerEditorOption?>(null) }
    var sheetExpandedHeight by remember { mutableIntStateOf(0) }
    // 0 down, 1 up: held by a finger while it pulls, on a spring otherwise.
    val sheetProgress = remember { Animatable(0f) }
    var sheetPulling by remember { mutableStateOf(false) }
    // The last place each part was seen, kept for when a setting takes it off the screen.
    val rects = remember { mutableStateMapOf<PlayerZone, Rect>() }
    val onZoneBounds = remember<(PlayerZone, Rect?) -> Unit> { { zone, rect -> if (rect != null) rects[zone] = rect } }
    var zoneCenter by remember { mutableFloatStateOf(0f) }
    var panelHeight by remember { mutableIntStateOf(0) }
    // How far up the panel is, 0 to 1: pulled by a finger, or let go to settle on a spring.
    val panelProgress = remember { Animatable(0f) }
    var pulling by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // The glow behind the frame: the cover's own colour, as it changes with the song.
    val glow = rememberArtworkPalette(data.song.thumbnailUrl, dark = true).accent

    LaunchedEffect(panel, pulling, reduceAnimation) {
        if (!pulling) {
            val to = if (panel != null) 1f else 0f
            if (reduceAnimation) panelProgress.snapTo(to) else panelProgress.animateTo(to, spring(dampingRatio = 1f, stiffness = 300f))
        }
    }

    LaunchedEffect(sheetOpen, sheetPulling, reduceAnimation) {
        if (!sheetPulling) {
            val to = if (sheetOpen) 1f else 0f
            if (reduceAnimation) sheetProgress.snapTo(to) else sheetProgress.animateTo(to, spring(dampingRatio = 1f, stiffness = 300f))
        }
    }

    BackHandler(enabled = panel != null || sheetOpen) {
        if (panel != null) panel = null else sheetOpen = false
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(Stage)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(glow.copy(alpha = 0.35f), Color.Transparent),
                        center = Offset(size.width / 2f, size.height * 0.4f),
                        radius = size.maxDimension * 0.7f,
                    ),
                )
            }
            .pointerInput(Unit) { detectTapGestures { panel = null; sheetOpen = false } },
    ) {
        val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val topReserved = topInset + 8.dp + 40.dp + 8.dp
        val stripHeight = StackCollapsedHeight
        val bottomReserved = bottomInset + 8.dp + stripHeight + 8.dp
        val maxHeightPx = with(density) { maxHeight.toPx() }

        // As tall as the room between the controls and the strip allows, as wide as a phone is of its height.
        val room = maxHeight - topReserved - bottomReserved
        val frameHeight = minOf(room, (maxWidth - 24.dp) * (PREVIEW_HEIGHT_DP / PREVIEW_WIDTH_DP))
        val frameTop = topReserved + (room - frameHeight) / 2
        val frameHeightPx = with(density) { frameHeight.toPx() }
        val frameTopPx = with(density) { frameTop.toPx() }
        val frameWidthPx = frameHeightPx * (PREVIEW_WIDTH_DP / PREVIEW_HEIGHT_DP)
        val scale = frameHeightPx / with(density) { PREVIEW_HEIGHT_DP.dp.toPx() }

        fun open(zone: PlayerEditorZone, centerY: Float) {
            zoneCenter = centerY
            sheetOpen = false
            panel = PanelTarget.Zone(zone)
        }

        // How far, and how small, the frame goes for something [coverPx] tall at the foot of the stage, the part being
        // edited kept in view above it.
        val visibleTop = with(density) { (topInset + 8.dp + 40.dp + 4.dp).toPx() }
        fun liftFor(coverPx: Float, center: Float): Pair<Float, Float> {
            val visibleBottom = maxHeightPx - coverPx
            val region = (visibleBottom - visibleTop).coerceAtLeast(1f)
            val s = (region * 0.97f / frameHeightPx).coerceIn(0.4f, 1f)
            val shown = s * frameHeightPx
            val c = if (shown <= region) {
                (visibleTop + visibleBottom) / 2
            } else {
                ((visibleTop + visibleBottom) / 2 - (center - frameHeightPx / 2) * s)
                    .coerceIn(visibleBottom - shown / 2, visibleTop + shown / 2)
            }
            return s to c - (frameTopPx + frameHeightPx / 2)
        }
        val pad = with(density) { (bottomInset + 20.dp).toPx() }
        val (zoneScale, zoneShift) = liftFor(if (panelHeight > 0) panelHeight + pad else maxHeightPx * 0.42f, zoneCenter)
        val (sheetScale, sheetShift) = liftFor(
            if (sheetExpandedHeight > 0) sheetExpandedHeight + pad else maxHeightPx * 0.45f,
            frameHeightPx / 2,
        )
        val spec = if (reduceAnimation) snap<Float>() else spring(dampingRatio = 1f, stiffness = 300f)
        val zoneLift = animateFloatAsState(if (panel != null) 1f else 0f, spec, label = "editorZoneLift")
        // A part's panel wins over the sheet; both read in the layer, so a pull moves the frame without recomposing.
        fun sheetShare() = sheetProgress.value.coerceIn(0f, 1f) * (1f - zoneLift.value)
        fun liftedScale() = 1f + (zoneScale - 1f) * zoneLift.value + (sheetScale - 1f) * sheetShare()
        fun liftedShift() = zoneShift * zoneLift.value + sheetShift * sheetShare()

        LaunchedEffect(Unit) {
            if (initialZone != null) {
                // A moment for the player to lay itself out, so the frame lifts to where the part really is.
                delay(450)
                val center = rects[initialZone.playerZone()]?.takeIf { initialZone != PlayerEditorZone.BACKGROUND }
                    ?.let { (it.top + it.bottom) / 2 * scale }
                    ?: (frameHeightPx / 2)
                open(initialZone, center)
            }
        }

        // The frame.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = frameTop)
                .graphicsLayer {
                    transformOrigin = TransformOrigin.Center
                    val k = liftedScale()
                    scaleX = k
                    scaleY = k
                    translationY = liftedShift()
                },
        ) {
            val inset = with(density) { 5.dp.toPx() }
            val frameShape = RoundedCornerShape(34.dp)
            MaterialTheme(colorScheme = appScheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
                PlayerPreview(
                    blockInput = true,
                    data = data,
                    screen = if (tab == 1) LastPlayerScreen.LYRICS else LastPlayerScreen.MAIN,
                    height = frameHeight,
                    modifier = Modifier.shadow(28.dp, frameShape, clip = false, ambientColor = Color.Black, spotColor = Color.Black),
                    corner = 34.dp,
                    rim = Color.White.copy(alpha = 0.12f),
                    onZoneBounds = onZoneBounds,
                ) { s ->
                    // The lyrics screen is shown bare: its options are the list below. The cards of the main screen come
                    // in anew each time it is shown again.
                    if (tab == 0) key(tab) {
                        val hiddenLabel = stringResource(R.string.zone_hidden)
                        fun emphasis(zone: PlayerEditorZone) = when (openZone) {
                            null -> ZoneEmphasis.NORMAL
                            zone -> ZoneEmphasis.SELECTED
                            else -> ZoneEmphasis.DIMMED
                        }
                        // The background first, so every other card sits over it.
                        val backgroundInset = with(density) { 6.dp.toPx() }
                        ZoneCard(
                            rect = Rect(backgroundInset, backgroundInset, frameWidthPx - backgroundInset, frameHeightPx - backgroundInset),
                            label = PlayerEditorZone.BACKGROUND.title(),
                            hidden = false,
                            hiddenLabel = hiddenLabel,
                            onClick = { open(PlayerEditorZone.BACKGROUND, frameHeightPx / 2) },
                            animate = !reduceAnimation,
                            chipAtBottom = true,
                            chipCentered = true,
                            index = 0,
                            chipScale = 1f / liftedScale(),
                            emphasis = emphasis(PlayerEditorZone.BACKGROUND),
                        )
                        MainZones.forEachIndexed { i, zone ->
                            val r = rects[zone] ?: defaultRect(zone).let {
                                // The defaults are in dp of the player's own phone, the reported rectangles in its pixels.
                                val px = with(density) { 1.dp.toPx() }
                                Rect(it.left * px, it.top * px, it.right * px, it.bottom * px)
                            }
                            val hidden = when (zone) {
                                PlayerZone.TOP_BAR -> hideHandle && hideStatus
                                PlayerZone.MINI_LYRICS -> hideMini
                                PlayerZone.VOLUME -> hideVolume
                                else -> false
                            }
                            // A full-bleed cover is the banner from the frame's top edge to the sleeve's bottom, whatever its slot.
                            // Under Automatic it is whichever the song in the preview has, by how wide it is drawn.
                            val banner = zone == PlayerZone.COVER && fullBleedArtworkAvailable(PREVIEW_WIDTH_DP.dp) && when (coverMode) {
                                CoverMode.FULL -> true
                                CoverMode.CARD -> false
                                CoverMode.AUTO -> r.width * s >= frameWidthPx * 0.98f
                            }
                            // Kept inside the frame, so no outline is cut by its rounded corners.
                            val edge = with(density) { 6.dp.toPx() }
                            val card = if (banner) {
                                // Under the top bar's card, not over it, and a step in from the background's outline.
                                val side = with(density) { 14.dp.toPx() }
                                val below = (rects[PlayerZone.TOP_BAR] ?: defaultRect(PlayerZone.TOP_BAR).let {
                                    val px = with(density) { 1.dp.toPx() }
                                    Rect(it.left * px, it.top * px, it.right * px, it.bottom * px)
                                }).bottom * s + inset + with(density) { 10.dp.toPx() }
                                Rect(side, below, frameWidthPx - side, (r.bottom * s + inset).coerceAtMost(frameHeightPx - edge))
                            } else if (zone == PlayerZone.TOP_BAR) {
                                // Only the handle and its caption are up there, a narrow thing in the middle of the strip.
                                val dp = with(density) { 1.dp.toPx() } * s
                                val cx = frameWidthPx / 2
                                val cy = (r.top + r.bottom) / 2 * s - 6 * dp
                                Rect(cx - 70 * dp, cy - 20 * dp, cx + 70 * dp, cy + 20 * dp)
                            } else {
                                Rect(
                                    (r.left * s - inset).coerceAtLeast(edge),
                                    (r.top * s - inset).coerceAtLeast(edge),
                                    (r.right * s + inset).coerceAtMost(frameWidthPx - edge),
                                    (r.bottom * s + inset).coerceAtMost(frameHeightPx - edge),
                                )
                            }
                            ZoneCard(
                                rect = card,
                                label = zone.editorZone().title(),
                                hidden = hidden,
                                hiddenLabel = hiddenLabel,
                                onClick = { open(zone.editorZone(), (card.top + card.bottom) / 2) },
                                animate = !reduceAnimation,
                                index = i + 1,
                                chipScale = 1f / liftedScale(),
                                emphasis = emphasis(zone.editorZone()),
                            )
                        }
                    }
                }
            }
        }

        // The controls, over the stage.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = topInset + 8.dp, start = 16.dp, end = 16.dp)
                .height(40.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.align(Alignment.CenterStart)) { CloseButton(onClose, stringResource(R.string.close)) }
            ScreenSelector(
                labels = listOf(stringResource(R.string.now_playing), stringResource(R.string.settings_block_lyrics)),
                selected = tab,
                onSelect = {
                    tab = it
                    panel = null
                    sheetOpen = false
                },
                reduce = reduceAnimation,
            )
            Box(Modifier.align(Alignment.CenterEnd)) { DonePill(stringResource(R.string.done), onClose) }
        }

        // The options that are no part of the picture: a list of which one card shows, the rest a swipe away.
        val leave = EditorActions(
            windowWidth = windowWidth,
            // A panel covers the stage, and what it opens is over it: leave the panel first.
            onLyricsSources = { panel = null; onLyricsSources() },
            onTranslationLanguage = { panel = null; onTranslationLanguage() },
            onSpotifyCanvasAuth = { panel = null; onSpotifyCanvasAuth() },
        )
        val cards = optionCards(tab == 1, leave)
        // A search that came for one of the options lands on it, the sheet up and the row lit.
        LaunchedEffect(Unit) {
            if (initialOption != null) {
                delay(450)
                sheetHighlight = initialOption
                sheetOpen = true
            }
        }
        // The sheet holds the screen's own options: changing screens puts it down.
        LaunchedEffect(tab) { sheetHighlight = null }
        OptionsStack(
            title = stringResource(if (tab == 1) R.string.settings_block_lyrics else R.string.player_editor_settings),
            cards = cards,
            highlight = sheetHighlight,
            bottomInset = bottomInset,
            reduce = reduceAnimation,
            progress = sheetProgress.value,
            hidden = panel != null,
            onToggle = { sheetOpen = !sheetOpen },
            onDragStart = { sheetPulling = true },
            onDrag = { delta -> scope.launch { sheetProgress.snapTo((sheetProgress.value + delta).coerceIn(0f, 1f)) } },
            onDragEnd = { towardsOpen ->
                sheetOpen = towardsOpen
                sheetPulling = false
            },
            onExpandedHeight = { sheetExpandedHeight = it },
        )

        EditorPanel(
            target = panel,
            glow = glow,
            cards = cards,
            actions = leave,
            bottomInset = bottomInset,
            reduce = reduceAnimation,
            progress = panelProgress,
            onDismiss = { panel = null },
            onHeight = { panelHeight = it },
        )
    }
}

private fun PlayerEditorZone.playerZone(): PlayerZone = when (this) {
    PlayerEditorZone.BACKGROUND -> PlayerZone.COVER
    PlayerEditorZone.TOP_BAR -> PlayerZone.TOP_BAR
    PlayerEditorZone.COVER -> PlayerZone.COVER
    PlayerEditorZone.MINI_LYRICS -> PlayerZone.MINI_LYRICS
    PlayerEditorZone.VOLUME -> PlayerZone.VOLUME
    PlayerEditorZone.LYRICS -> PlayerZone.LYRICS_PANEL
}
