package com.music.bitchord.ui.screens.playereditor

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.player.PlayerZone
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

/** The drag handle and sheet padding above a sheet's content, which the sheet's own measure leaves out. */
private val SheetChrome = 48.dp

/**
 * The player, drawn as it is with the song that is playing, and the parts of it that can be changed outlined on top.
 * Tapping a part opens its options in a sheet; each change is written to the settings as it is made, so the preview
 * (which reads the same ones) answers at once. While a sheet is up the frame moves and shrinks so the part stays in
 * view above it.
 */
@Composable
fun PlayerEditorScreen(
    data: PlayerPreviewData,
    windowWidth: Dp,
    initialZone: PlayerEditorZone?,
    onLyricsSources: () -> Unit,
    onTranslationLanguage: () -> Unit,
    onSpotifyCanvasAuth: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val hideHandle by AppSettings.hidePlayerHandle.collectAsStateWithLifecycle()
    val hideStatus by AppSettings.hideSongStatus.collectAsStateWithLifecycle()
    val hideMini by AppSettings.hideMiniLyrics.collectAsStateWithLifecycle()
    val hideVolume by AppSettings.hideVolumeBar.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(if (initialZone == PlayerEditorZone.LYRICS) 1 else 0) }
    var openZone by remember { mutableStateOf<PlayerEditorZone?>(null) }
    // The last place each part was seen, kept for when a setting takes it off the screen.
    val rects = remember { mutableStateMapOf<PlayerZone, Rect>() }
    val onZoneBounds = remember<(PlayerZone, Rect?) -> Unit> { { zone, rect -> if (rect != null) rects[zone] = rect } }

    // What the frame needs to know about where it stands to be lifted clear of a sheet.
    var frame by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var frameTop by remember { mutableFloatStateOf(0f) }
    var windowHeight by remember { mutableFloatStateOf(0f) }
    var zoneCenter by remember { mutableFloatStateOf(0f) }
    var sheetHeight by remember { mutableIntStateOf(0) }

    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val frameHeight = ((screenHeight - contentPadding.calculateTopPadding() - contentPadding.calculateBottomPadding() - 72.dp) * 0.8f)
        .coerceIn(300.dp, 620.dp)
    val frameHeightPx = with(density) { frameHeight.toPx() }
    val frameWidthPx = frameHeightPx * (PREVIEW_WIDTH_DP / PREVIEW_HEIGHT_DP)
    val scale = frameHeightPx / with(density) { PREVIEW_HEIGHT_DP.dp.toPx() }

    fun open(zone: PlayerEditorZone, centerY: Float) {
        val coords = frame ?: return
        frameTop = coords.positionInWindow().y
        windowHeight = coords.findRootCoordinates().size.height.toFloat()
        zoneCenter = centerY
        sheetHeight = 0
        openZone = zone
    }

    // How far, and how small, the frame goes while a sheet is up.
    val sheetTotal = if (sheetHeight > 0) sheetHeight + with(density) { SheetChrome.toPx() } else windowHeight * 0.45f
    val visibleTop = with(density) { (contentPadding.calculateTopPadding() + 8.dp).toPx() }
    val visibleBottom = windowHeight - sheetTotal
    val region = (visibleBottom - visibleTop).coerceAtLeast(1f)
    val liftScale = (region * 0.96f / frameHeightPx).coerceIn(0.55f, 1f)
    val shownHeight = liftScale * frameHeightPx
    val centerTarget = if (shownHeight <= region) {
        (visibleTop + visibleBottom) / 2
    } else {
        ((visibleTop + visibleBottom) / 2 - (zoneCenter - frameHeightPx / 2) * liftScale)
            .coerceIn(visibleBottom - shownHeight / 2, visibleTop + shownHeight / 2)
    }
    val lifted = openZone != null && windowHeight > 0f
    val spec = if (reduceAnimation) snap<Float>() else spring(dampingRatio = 1f, stiffness = 300f)
    val liftedScale = animateFloatAsState(if (lifted) liftScale else 1f, spec, label = "editorFrameScale")
    val liftedShift = animateFloatAsState(
        if (lifted) centerTarget - (frameTop + frameHeightPx / 2) else 0f,
        spec,
        label = "editorFrameShift",
    )

    LaunchedEffect(Unit) {
        if (initialZone != null) {
            // A moment for the player to lay itself out, so the frame lifts to where the part really is.
            delay(300)
            val center = rects[initialZone.playerZone()]?.takeIf { initialZone != PlayerEditorZone.BACKGROUND }
                ?.let { (it.top + it.bottom) / 2 * scale }
                ?: (frameHeightPx / 2)
            open(initialZone, center)
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        PillSegmentedControl(
            options = listOf(stringResource(R.string.now_playing), stringResource(R.string.settings_block_lyrics)),
            selectedIndex = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { frame = it },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                Modifier.graphicsLayer {
                    transformOrigin = TransformOrigin.Center
                    scaleX = liftedScale.value
                    scaleY = liftedScale.value
                    translationY = liftedShift.value
                },
            ) {
                val inset = with(density) { 5.dp.toPx() }
                PlayerPreview(
                    data = data,
                    screen = if (tab == 1) LastPlayerScreen.LYRICS else LastPlayerScreen.MAIN,
                    height = frameHeight,
                    onZoneBounds = onZoneBounds,
                ) { s ->
                    val hiddenLabel = stringResource(R.string.zone_hidden)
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
                    )
                    val zones = if (tab == 1) listOf(PlayerZone.LYRICS_PANEL) else MainZones
                    zones.forEach { zone ->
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
                        val card = Rect(r.left * s - inset, r.top * s - inset, r.right * s + inset, r.bottom * s + inset)
                        ZoneCard(
                            rect = card,
                            label = zone.editorZone().title(),
                            hidden = hidden,
                            hiddenLabel = hiddenLabel,
                            onClick = { open(zone.editorZone(), (card.top + card.bottom) / 2) },
                            animate = !reduceAnimation,
                        )
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth()) {
            if (tab == 1) {
                LyricsOptions(EditorActions(windowWidth, onLyricsSources, onTranslationLanguage, onSpotifyCanvasAuth))
            } else {
                PlayerOptions()
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    openZone?.let { zone ->
        ZoneSheet(
            zone = zone,
            // A sheet covers the page, and what it opens is under it: leave the sheet first.
            actions = EditorActions(
                windowWidth = windowWidth,
                onLyricsSources = { openZone = null; onLyricsSources() },
                onTranslationLanguage = { openZone = null; onTranslationLanguage() },
                onSpotifyCanvasAuth = { openZone = null; onSpotifyCanvasAuth() },
            ),
            onDismiss = { openZone = null },
            onHeight = { sheetHeight = it },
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
