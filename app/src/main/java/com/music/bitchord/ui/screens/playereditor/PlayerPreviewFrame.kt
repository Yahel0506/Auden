package com.music.bitchord.ui.screens.playereditor

import androidx.compose.ui.input.pointer.pointerInput

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.playback.LastPlayed
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.ui.player.NowPlayingScreen
import com.music.bitchord.ui.player.PlayerZone

/** The phone the preview lays the player out for, in dp. The frame only scales what is drawn. */
internal const val PREVIEW_WIDTH_DP = 390f
internal const val PREVIEW_HEIGHT_DP = 844f

/**
 * What the preview player shows: the song that is playing, or failing that the last one played or a sample, with the
 * lyrics it has — or sample lines, so the lyrics screen is something to look at before any song has been opened.
 */
@Stable
class PlayerPreviewData(
    val song: Song,
    val isPlaying: Boolean,
    val position: PlaybackPosition,
    val durationMs: Long,
    val queue: List<Song>,
    val queueIndex: Int,
    val lyrics: List<LyricLine>?,
    val lyricsSource: LyricsSource?,
    val lyricsProviderStates: Map<LyricsSource, LyricsProviderState>,
    val lyricsUnavailable: Boolean,
)

private val SampleSong = Song(
    videoId = "preview",
    title = "Auden",
    artist = "Preview",
    thumbnailUrl = null,
)

private val SampleLyrics = listOf(
    LyricLine(0L, "La la la, la la la"),
    LyricLine(4_000L, "Ooh, ooh, ooh"),
    LyricLine(8_000L, "La la la, la la la"),
    LyricLine(12_000L, "Hey, hey, hey"),
    LyricLine(16_000L, "La la la, la la la"),
    LyricLine(20_000L, "Ooh, ooh, ooh"),
    LyricLine(24_000L, "La la la, la la la"),
    LyricLine(28_000L, "Hey, hey, hey"),
)

private const val SAMPLE_POSITION_MS = 9_000L
private const val SAMPLE_DURATION_MS = 210_000L

/**
 * The preview's data for the player as it is now. Pass the same values the player sheet is given; nothing playing falls
 * back to the last queue the phone kept, then to a sample.
 */
@Composable
fun rememberPlayerPreviewData(
    song: Song?,
    isPlaying: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    queue: List<Song>,
    queueIndex: Int,
    lyrics: List<LyricLine>?,
    lyricsSource: LyricsSource?,
    lyricsProviderStates: Map<LyricsSource, LyricsProviderState>,
    lyricsChecked: Boolean,
): PlayerPreviewData {
    val idle = song == null
    val remembered = remember(idle) {
        if (!idle) null else runCatching { LastPlayed.load()?.let { it.songs.getOrNull(it.index) } }.getOrNull()
    }
    val samplePosition = remember { PlaybackPosition().also { it.report(SAMPLE_POSITION_MS, isPlaying = false) } }
    val shown = song ?: remembered ?: SampleSong
    val useSampleLyrics = lyrics.isNullOrEmpty()
    return PlayerPreviewData(
        song = shown,
        isPlaying = !idle && isPlaying,
        position = if (idle || useSampleLyrics) samplePosition else position,
        durationMs = if (idle) SAMPLE_DURATION_MS else maxOf(durationMs, SAMPLE_DURATION_MS / 2),
        queue = if (idle) listOf(shown) else queue,
        queueIndex = if (idle) 0 else queueIndex,
        lyrics = if (useSampleLyrics) SampleLyrics else lyrics,
        lyricsSource = if (useSampleLyrics) null else lyricsSource,
        lyricsProviderStates = if (useSampleLyrics) emptyMap() else lyricsProviderStates,
        lyricsUnavailable = !useSampleLyrics && lyricsChecked,
    )
}

/**
 * The real Now Playing screen, laid out as on a 390 x 844 dp phone and drawn [height] tall, in a rounded frame.
 *
 * One instance: the player is composed once at its phone size and scaled by a graphics layer, so the cost of showing it
 * small is the cost of showing it. Every touch is eaten by the player itself ([NowPlayingScreen]'s `previewMode`);
 * [overlay] is drawn above it, in the frame's own coordinates, and is where the editor puts what can be tapped. Its
 * argument is how many frame pixels one pixel of a reported zone rectangle is.
 */
@Composable
fun PlayerPreview(
    data: PlayerPreviewData,
    screen: LastPlayerScreen,
    height: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 30.dp,
    rim: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
    isPlaying: Boolean = data.isPlaying,
    onZoneBounds: ((PlayerZone, Rect?) -> Unit)? = null,
    /** Lays a pane over the player that takes every touch, so none of its buttons, bars or gestures can be reached. */
    blockInput: Boolean = false,
    overlay: @Composable BoxScope.(scale: Float) -> Unit = {},
) {
    val width = height * (PREVIEW_WIDTH_DP / PREVIEW_HEIGHT_DP)
    val scale = height.value / PREVIEW_HEIGHT_DP
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .size(width, height)
            .clip(shape)
            .background(Color.Black)
            .border(1.dp, rim, shape),
    ) {
        Box(
            Modifier
                .layout { measurable, constraints ->
                    // The player's own size, whatever room it is given: it is only drawn smaller, below.
                    val placeable = measurable.measure(
                        Constraints.fixed(PREVIEW_WIDTH_DP.dp.roundToPx(), PREVIEW_HEIGHT_DP.dp.roundToPx()),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                },
        ) {
            NowPlayingScreen(
                song = data.song,
                isPlaying = isPlaying,
                isLoading = false,
                position = data.position,
                durationMs = data.durationMs,
                audioVersionSwitching = false,
                qualityUpgraded = false,
                queue = data.queue,
                queueIndex = data.queueIndex,
                hasPrevious = data.queueIndex > 0,
                hasNext = data.queueIndex < data.queue.lastIndex,
                repeatMode = 0,
                shuffleEnabled = false,
                autoplayEnabled = false,
                signedIn = false,
                accountName = null,
                likeStatus = LikeStatus.INDIFFERENT,
                onToggleLike = {},
                onPlayPause = {},
                onNext = {},
                onPrevious = {},
                onBlockedControl = {},
                onSeek = {},
                onSeekFraction = {},
                onToggleShuffle = {},
                onCycleRepeat = {},
                onToggleAutoplay = {},
                onJumpTo = {},
                onRemoveFromQueue = {},
                onMoveInQueue = { _, _ -> },
                onClearQueue = {},
                onOpenMenu = {},
                onOpenAlbum = {},
                onOpenArtist = { _, _ -> },
                onOpenPlaybackSource = {},
                onListenTogether = {},
                lyrics = data.lyrics,
                lyricsSource = data.lyricsSource,
                lyricsProviderStates = data.lyricsProviderStates,
                onSelectLyricsProvider = {},
                lyricsUnavailable = data.lyricsUnavailable,
                lyricsOffsetOpen = false,
                onDismissLyricsOffset = {},
                windowWidth = PREVIEW_WIDTH_DP.dp,
                windowHeight = PREVIEW_HEIGHT_DP.dp,
                menuOpen = { false },
                previewMode = true,
                forcedScreen = screen,
                onZoneBounds = onZoneBounds,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (blockInput) {
            Box(
                Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() }
                        }
                    },
            )
        }
        overlay(scale)
    }
}
