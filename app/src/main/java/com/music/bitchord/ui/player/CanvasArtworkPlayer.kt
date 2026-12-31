package com.music.bitchord.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.SurfaceTexture
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.PixelCopy
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.annotation.RequiresApi
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import com.music.bitchord.ui.graphics.FADE_CURVE_STOPS
import com.music.bitchord.ui.graphics.smootherStep
import com.music.bitchord.ui.rememberIsForeground
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.music.bitchord.data.Http
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import java.util.Locale

private const val TAG = "CanvasArtworkPlayer"

/**
 * How long a clip gets to paint itself onto a surface it was just handed back
 * before the still art is brought in behind it instead. Long enough to cover a
 * decoder being re-created from cold, short enough that a clip which is never
 * coming back does not sit there as a hole for the length of a glance.
 */
private const val REPAINT_TIMEOUT_MS = 700L

/** How long into a clip its first frame is kept: past its fade in, and into the clip rather than on its opening frame. */
private const val FIRST_STILL_AFTER_MS = 1_200L

/** The waits before each try at a clip that failed. After the last, the frame kept of it is what stays. */
private val RETRY_AFTER_MS = longArrayOf(1_500L, 4_000L, 10_000L, 30_000L, 60_000L)

/** A clip that has held this long is a sound one: its next failure starts the waits over. */
private const val STEADY_MS = 20_000L

/** How long after a clip leaves the screen its player is released — see its onDispose. */
private const val DEFERRED_RELEASE_MS = 1_000L

private val mainHandler = Handler(Looper.getMainLooper())

/** Whether and when a clip plays on — see the playback gate and [onResumed]. */
private class ResumeGate {
    /** Whether the last pause was for a transition; starts true for the player opening. */
    var heldForTransition = true

    /** Whether the frame on screen is one a caller holds a still of. */
    var holdingStill = false

    /**
     * Whether the decoder has painted on the surface there is now. The view also announces an update when it has only been
     * resized, and taken at its word then, an empty clip was put on screen over the cover.
     */
    var painted = false

    /** Whether the app is off the screen, where nothing painted can be trusted to last. */
    var away = false

    /** The buffer the view held as the app left: seen again on the way back, it is not a new picture. */
    var staleBuffer = Long.MIN_VALUE

    /** Failures since the clip last held steady, and when it last came up. */
    var failures = 0
    var shownAt = 0L
}

/** What a clip's player needs to leave the screen without blocking it. */
private class Teardown {
    var disposed = false

    /**
     * A surface taken away while the player was closing or collapsing, kept
     * alive rather than handed back to ExoPlayer. Told the surface is gone,
     * ExoPlayer blocks the main thread until the decoder has stopped writing
     * to it, which is the decoder being torn down. Left holding a surface
     * that still exists, it can be stopped and released at leisure, or move
     * onto the next surface it is given; this one is released after either.
     */
    var orphan: SurfaceTexture? = null

    fun releaseOrphan() {
        orphan?.release()
        orphan = null
    }
}

/**
 * The looping video that plays over a track's cover art, sized to fill and
 * clipped by whatever laid it out.
 *
 * A second, deliberately unassuming ExoPlayer: silent, with its audio track
 * switched off entirely so a clip's soundtrack is never even fetched, and no
 * audio attributes — taking focus here would duck the music this is decorating.
 * It follows the transport, so pausing the track stops the sleeve moving too.
 *
 * Nothing is drawn until the first frame arrives, and the fade in from there
 * means a failed or slow clip simply leaves the still art showing rather than
 * flashing a black square over it. [CanvasArtwork.fallbackUrl] gets one try if
 * the first rendition won't decode.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun AndroidCanvasArtworkPlayer(
    canvas: CanvasArtwork,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    contentMode: CanvasContentMode = CanvasContentMode.CROP,
    /** Align a contained portrait clip to the top; other callers retain centered FIT. */
    alignPortraitTop: Boolean = false,
    /** The decoded video's display aspect, or zero until Media3 knows it. */
    onAspectRatioChanged: (Float) -> Unit = {},
    /** The full player bounds required before a portrait hero may reveal its first frame. */
    portraitRevealBounds: IntSize = IntSize.Zero,
    /** Fades a full-player portrait clip away as the existing sleeve collapses. */
    presentationAlpha: () -> Float = { 1f },
    /** Fires once the clip has an actual frame on screen, and again if it drops back to none. */
    onRenderedChanged: (Boolean) -> Unit = {},
    /** A single frame off the playing clip, for callers that want to re-tint around it. */
    onFrameCaptured: (ImageBitmap) -> Unit = {},
    /**
     * Keep calling [onFrameCaptured] every so many milliseconds instead of
     * only once — for a caller re-tinting its backdrop off a playing clip,
     * which is worth following as it plays rather than settling on whatever
     * colours its opening frame happened to have. That holds for every
     * source, not just
     * [CanvasSource.SPOTIFY][com.music.bitchord.data.canvas.CanvasSource.SPOTIFY]:
     * a clip is a clip, and one that pans or cuts changes colour under its own
     * still sleeve exactly the same way regardless of who published it. Null
     * when a caller has nothing worth re-tinting off a moving colour at all —
     * re-reading a texture off the GPU costs a frame stall, so this stays
     * opt-in rather than always-on.
     */
    refreshFrameEveryMs: Long? = null,
    /**
     * The longest edge of the bitmap [onFrameCaptured] is handed.
     *
     * This is the whole cost of following a clip. `getBitmap()` with no
     * arguments hands back a copy at the view's own size — full-bleed, so most
     * of a phone screen, five or six megabytes read back off the GPU and
     * allocated afresh on every call. Nobody wants that resolution: the one
     * caller there is averages the frame down to a handful of colours. Asking
     * for a small copy instead makes the readback scale during the blit, which
     * is what turns a refresh from something worth doing every few seconds into
     * something affordable several times a second.
     *
     * 0 for no frames at all: even a small one is read back on the main
     * thread, and a caller with no use for it should not pay that on every
     * fade-in.
     */
    frameCapturePx: Int = FRAME_CAPTURE_PX,
    /**
     * How much of whatever is behind the clip it is currently hiding: 0 while
     * nothing is drawn, ramping to 1 as the first frame fades in, and back down
     * if it drops out again.
     *
     * A caller that stacks a still image under the clip needs this to take that
     * image back out from under it, and cannot get there from
     * [onRenderedChanged] alone — that fires when the fade *starts*. It matters
     * most with [bottomFade]: one gradient over each of two stacked layers
     * leaves the lower one showing through the upper one instead of the backdrop
     * showing through both, so the still art stays half-visible over the clip
     * for as long as it is left lit underneath.
     */
    onCoverChanged: (Float) -> Unit = {},
    /** See [CanvasArtworkPlayer]'s parameter of the same name. */
    offerCover: ((() -> Float)?) -> Unit = {},
    /**
     * Share of the clip's height, measured up from its bottom edge, over which
     * it dissolves to nothing — 0 for a hard edge. See [setBottomFade] for why
     * this is a parameter here rather than a mask the caller could draw.
     */
    bottomFade: Float = 0f,
    /** Optional end of the fade in view pixels; defaults to the view's bottom edge. */
    bottomFadeEndPx: Float? = null,
    /** See [CanvasArtworkPlayer]'s parameter of the same name. */
    fadeEdge: CanvasFadeEdge = CanvasFadeEdge.BOTTOM,
    /**
     * Halts decoding for the length of a caller-driven transition — the sleeve
     * collapsing into the queue or lyrics panel and back — rather than only at
     * the two ends of it. That collapse is driven by the same clock as this
     * clip's own fade, and a decoder left running through it competes with the
     * slide for the same frame budget; the stutter that produced this flag was
     * the decode, not the animation. The clip keeps its last frame on screen
     * while paused, so there is nothing to fade back in once it lifts.
     */
    pausedForTransition: Boolean = false,
    offerPosition: ((() -> Long)?) -> Unit = {},
    syncTo: (() -> Long)? = null,
    /** See [CanvasArtworkPlayer]'s parameter of the same name. */
    resumeDelayMs: Long = 0L,
    startPositionMs: Long = 0L,
    revealInstantly: Boolean = false,
    captureStill: Boolean = false,
    onStillCaptured: (ImageBitmap?, Long) -> Unit = { _, _ -> },
    onResumed: () -> Unit = {},
    /** See [CanvasArtworkPlayer]'s parameter of the same name. */
    keepsStill: Boolean = false,
    underCover: Boolean = false,
    mayShow: Boolean = true,
) {
    val context = LocalContext.current

    var url by remember(canvas.url) { mutableStateOf(canvas.url) }
    var rendered by remember(canvas.url) { mutableStateOf(false) }
    // Whether what the view held is gone, rather than only on its way out: nothing of it may be taken for a cover while
    // [rendered]'s fade catches up, which off the screen it does not even start to.
    var lost by remember(canvas.url) { mutableStateOf(false) }
    // Aspect of the clip itself. Zero until the decoder reports it, which is
    // also the signal that there is nothing sensible to crop to yet.
    var clipAspect by remember(canvas.url) { mutableFloatStateOf(0f) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    var textureView by remember(canvas.url) { mutableStateOf<TextureView?>(null) }
    // Frames are counted rather than flagged, because [rendered] cannot answer
    // the question the repaint below has to ask: "did a frame land on *this*
    // surface", not "has one ever landed".
    var frameTick by remember(canvas.url) { mutableIntStateOf(0) }
    // Bumped each time the view is handed a surface to replace one that was
    // taken away — which, in practice, means each time the app comes back from
    // off screen. Not bumped for the first surface of all, which arrives with
    // nothing needing doing to it. See the repaint effect below.
    var surfaceGeneration by remember(canvas.url) { mutableIntStateOf(0) }
    val currentContentMode by rememberUpdatedState(contentMode)
    val currentAlignPortraitTop by rememberUpdatedState(alignPortraitTop)
    val currentPortraitRevealBounds by rememberUpdatedState(portraitRevealBounds)
    val currentPresentationAlpha by rememberUpdatedState(presentationAlpha)
    val currentPausedForTransition by rememberUpdatedState(pausedForTransition)
    val reportAspect by rememberUpdatedState(onAspectRatioChanged)
    val currentStartPositionMs by rememberUpdatedState(startPositionMs)
    val currentResumeDelayMs by rememberUpdatedState(resumeDelayMs)
    val reportResumed by rememberUpdatedState(onResumed)
    val teardown = remember { Teardown() }
    val gate = remember { ResumeGate() }

    val player = remember {
        ExoPlayer.Builder(context)
            // Shares the app's one OkHttp client, as everything that fetches
            // over the network here does — and wrapped in CanvasCache so a
            // loop past the first is read off disk rather than re-fetched;
            // see that object's doc for why this matters far more here than
            // it would for a clip played once.
            .setMediaSourceFactory(
                // A cover video made on this phone is a file: read as it is, not through the network cache.
                if (canvas.url.startsWith("file:")) {
                    DefaultMediaSourceFactory(androidx.media3.datasource.DefaultDataSource.Factory(context))
                } else {
                    DefaultMediaSourceFactory(CanvasCache.dataSourceFactory(OkHttpDataSource.Factory(Http.transportClient)))
                },
            )
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    // Left to itself it takes the sharpest rendition the connection carries, which for a square cover is
                    // twice as many pixels each way as the phone shows, decoded and drawn on every frame.
                    .setMaxVideoSize(CanvasPlaybackLimits.MAX_WIDTH, CanvasPlaybackLimits.MAX_HEIGHT)
                    .setMaxVideoBitrate(CanvasPlaybackLimits.MAX_BITRATE)
                    .setMaxVideoFrameRate(CanvasPlaybackLimits.maxFrameRate)
                    .build()
            }
    }

    // Puts the clip on screen, if there is a picture on its surface and it is laid out as it should be.
    fun reveal() {
        val view = textureView
        if (rendered || view == null || gate.away) return
        val transformed = view.applyContentTransform(clipAspect, currentContentMode, currentAlignPortraitTop)
        val portrait = currentContentMode == CanvasContentMode.FIT_PORTRAIT && clipAspect > 0f && clipAspect < 1f
        val expected = currentPortraitRevealBounds
        val layoutReady = !portrait ||
            (expected != IntSize.Zero && view.width == expected.width && view.height == expected.height)
        if ((currentContentMode == CanvasContentMode.CROP || transformed) && layoutReady) {
            lost = false
            rendered = true
            gate.shownAt = SystemClock.elapsedRealtime()
            frameTick++
            Log.d(TAG, "first frame on surface (tick $frameTick, gen $surfaceGeneration)")
        }
    }
    val scope = rememberCoroutineScope()

    // The frame on screen, kept for the caller to stand in for the clip. Read off the decoder's own output, not the
    // view: the copy runs on the render thread and leaves this one free.
    val reportStill by rememberUpdatedState(onStillCaptured)
    val stillMode by rememberUpdatedState(contentMode)
    val stillAlignTop by rememberUpdatedState(alignPortraitTop)
    suspend fun keepStill() {
        // Nothing on screen to keep — a clip that has only just mounted, its
        // caller still holding the last still. Leave that one standing.
        val view = textureView
        if (!rendered || view == null) return
        val position = player.currentPosition
        val still = view.copyStill(player.videoSize, clipAspect, stillMode, stillAlignTop)
        if (still != null) gate.holdingStill = true
        Log.d(TAG, "still captured: ${still?.let { "${it.width}x${it.height}" }} at $position")
        reportStill(still?.asImageBitmap(), position)
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val width = videoSize.width * videoSize.pixelWidthHeightRatio
                val aspect = if (width.isFinite() && width > 0f && videoSize.height > 0) {
                    width / videoSize.height
                } else 0f
                // Another rendition of the same clip is a pixel off the shape of the last: no reason to take it down.
                if (aspect <= 0f || abs(aspect - clipAspect) > aspect * SAME_SHAPE) {
                    rendered = false
                    lost = true
                }
                clipAspect = aspect
                reportAspect(aspect)
                textureView?.applyContentTransform(clipAspect, currentContentMode, currentAlignPortraitTop)
            }

            override fun onRenderedFirstFrame() {
                gate.painted = true
                // Held still there is no second frame, and this may be told after the view has been: look again once the
                // frame has reached the screen.
                scope.launch {
                    withFrameMillis { }
                    withFrameMillis { }
                    if (gate.painted) reveal()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.w(TAG, "clip failed: ${error.errorCodeName}")
                if (rendered && SystemClock.elapsedRealtime() - gate.shownAt > STEADY_MS) gate.failures = 0
                val failure = gate.failures++
                val alternate = if (url == canvas.url) canvas.fallbackUrl else canvas.url
                // One that never played may only be the rendition: the other one at once. One that did is worth waiting
                // for as it is, the other being perhaps of another shape.
                if (failure == 0 && !rendered && alternate != null) {
                    url = alternate
                    return
                }
                scope.launch {
                    // The view still has the last picture: kept, it is what the clip fades out to.
                    if (keepsStill) keepStill()
                    rendered = false
                    val wait = RETRY_AFTER_MS.getOrNull(failure) ?: return@launch
                    delay(wait)
                    if (player.playbackState != Player.STATE_IDLE) return@launch
                    if (gate.shownAt == 0L && alternate != null) {
                        url = alternate
                    } else {
                        gate.painted = false
                        player.prepare()
                    }
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            // Not release(), which blocks the main thread until the decoder
            // has been torn down — 40-50ms, landing on the last frame of the
            // player closing. stop() hands the decoder back on the player's
            // own thread; the release left after that is a thread quitting,
            // and runs once the close is long over. The surface goes with it,
            // for the reason [Teardown.orphan] gives.
            teardown.disposed = true
            player.stop()
            mainHandler.postDelayed(
                {
                    player.release()
                    teardown.releaseOrphan()
                },
                DEFERRED_RELEASE_MS,
            )
        }
    }

    LaunchedEffect(url) {
        rendered = false
        lost = true
        gate.painted = false
        clipAspect = 0f
        reportAspect(0f)
        val item = MediaItem.Builder().setUri(url)
        mimeTypeOf(url)?.let { item.setMimeType(it) }
        // From where a still of this clip was taken, if there is one, so the
        // first frame painted is that still and takes over from it unseen.
        val startAt = currentStartPositionMs
        gate.holdingStill = startAt > 0L || revealInstantly
        player.setMediaItem(item.build(), startAt)
        player.prepare()
    }

    // Gated on the app being on screen as well as on the caller's own state.
    //
    // This is a video decoder. Left to [isPlaying] alone it goes on decoding
    // frames into a surface nobody can see for as long as the composition is
    // alive — which, with the phone in a pocket and music playing, is the whole
    // album. Worse on a detail page, whose caller passes a constant `true`
    // because "the page is only up while it's being read": true of a page being
    // looked at, not of one left open behind a locked screen.
    //
    // Held inside this component rather than asked of each caller, so no call
    // site can forget it. The player now runs continuously in the foreground
    // regardless of playback state, so coming back from background always has
    // a surface ready and `onRenderedFirstFrame()` fires naturally.
    val foreground = rememberIsForeground()
    val currentSyncTo by rememberUpdatedState(syncTo)
    // Held still while the song is paused: the cover stops with the music.
    LaunchedEffect(foreground, pausedForTransition, isPlaying) {
        val play = foreground && !pausedForTransition && isPlaying
        val afterTransition = gate.heldForTransition
        gate.heldForTransition = pausedForTransition
        // Held a moment longer on the way out of a transition, if asked: the
        // player has only just settled, and the clip starting with it reads
        // as part of the movement rather than as the clip.
        if (play && afterTransition && currentResumeDelayMs > 0L) delay(currentResumeDelayMs)
        // Taking over from another player of the same clip: start from its playhead, so the
        // hand-over is the same picture moving on rather than a loop restarting.
        if (play && !player.playWhenReady) {
            currentSyncTo?.invoke()?.takeIf { it > 0L }?.let { player.seekTo(it) }
        }
        player.playWhenReady = play
    }
    // Coming back to the app with the clip paused. Its TextureView can come back holding nothing — the buffer is
    // lost to the stop without the surface being destroyed, so nothing above marks the clip unrendered — and a paused
    // decoder pushes no frame to fill it. The clip then stands on screen as an empty layer over the sleeve, which has
    // handed over to it, and only playing brings the picture back. So the clip is declared unrendered, which puts the
    // still back under it, and asked to paint the frame it is on: the frame arriving is what shows it again.
    val currentIsPlaying by rememberUpdatedState(isPlaying)
    var wasAway by remember { mutableStateOf(false) }
    // Leaving the screen, for a caller with a still to stand in. The frame is taken as the app starts to go, while there
    // is one, and once it is gone the view's picture is no longer counted on, playing or not: the still is up from the
    // first frame of the way back, and the clip takes over from it when it has really painted.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, keepsStill) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> scope.launch { keepStill() }
                Lifecycle.Event.ON_STOP -> {
                    gate.away = true
                    gate.painted = false
                    gate.staleBuffer = textureView?.surfaceTexture
                        ?.let { runCatching { it.timestamp }.getOrNull() } ?: Long.MIN_VALUE
                    rendered = false
                    lost = true
                }
                Lifecycle.Event.ON_START -> gate.away = false
                else -> Unit
            }
        }
        if (keepsStill) lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(foreground) {
        if (!foreground) {
            wasAway = true
            return@LaunchedEffect
        }
        if (!wasAway) return@LaunchedEffect
        wasAway = false
        // Playing, the next frame is only a moment off and repaints it.
        if (currentIsPlaying) return@LaunchedEffect
        // Only paused, under a dialog say, and with its picture still up.
        if (keepsStill && rendered) return@LaunchedEffect
        rendered = false
        gate.painted = false
        if (player.playbackState != Player.STATE_IDLE) {
            player.seekTo(player.currentPosition)
        }
    }
    val currentOffer by rememberUpdatedState(offerPosition)
    DisposableEffect(player) {
        currentOffer { player.currentPosition }
        onDispose { currentOffer(null) }
    }

    // And one each time the caller is about to move — see [captureStill].
    LaunchedEffect(captureStill) {
        if (!captureStill) return@LaunchedEffect
        // The pause was asked for this frame. Let the decoder's last frame land.
        withFrameMillis { }
        withFrameMillis { }
        keepStill()
    }

    // Repaint onto a surface that has just been handed back. A TextureView's
    // SurfaceTexture does not survive every background/layout transition, and
    // ExoPlayer's old "first frame rendered" callback says nothing about the
    // replacement surface. Keep the still artwork visible while waiting, ask
    // the decoder to paint at its current position, and only hand back to the
    // clip when onSurfaceTextureUpdated confirms real pixels below.
    LaunchedEffect(surfaceGeneration) {
        if (surfaceGeneration == 0) return@LaunchedEffect
        rendered = false
        val before = frameTick
        if (player.playbackState != Player.STATE_IDLE) {
            player.seekTo(player.currentPosition)
        }
        delay(REPAINT_TIMEOUT_MS)
        if (frameTick == before) {
            rendered = false
        }
    }

    val reportRendered by rememberUpdatedState(onRenderedChanged)
    LaunchedEffect(rendered) {
        reportRendered(rendered)
        if (!rendered) return@LaunchedEffect
        // Let the surface actually paint the frame that just triggered this
        // before reading it back — grabbing it the instant the callback fires
        // can still catch the previous, empty buffer.
        if (frameCapturePx <= 0) return@LaunchedEffect
        withFrameMillis { }
        val view = textureView ?: return@LaunchedEffect
        val bitmap = view.copyFrame(frameCapturePx, player.videoSize, clipAspect, contentMode)
            ?: view.captureAt(frameCapturePx, clipAspect, contentMode, alignPortraitTop)
        if (bitmap != null) {
            Log.d(TAG, "frame captured after rendered=true, size=${bitmap.width}x${bitmap.height}")
            onFrameCaptured(bitmap.asImageBitmap())
        } else {
            Log.w(TAG, "frame capture returned null after rendered=true")
        }
    }

    // The opt-in follow-up to the capture above, for a caller that asked for
    // one — see [refreshFrameEveryMs]. A separate effect rather than a loop
    // folded into the one above: that one is keyed on [rendered] so it fires
    // again on every fade-in, and this one only needs to start once a fade-in
    // has actually happened and then keep going for as long as it holds. Not
    // while the clip holds still, whose next frame would be this one again.
    LaunchedEffect(
        rendered, refreshFrameEveryMs, frameCapturePx, clipAspect, contentMode, alignPortraitTop,
        isPlaying, pausedForTransition,
    ) {
        val interval = refreshFrameEveryMs ?: return@LaunchedEffect
        if (frameCapturePx <= 0) return@LaunchedEffect
        Log.d(TAG, "periodic frame refresh started, interval=$interval")
        if (!rendered || !isPlaying || pausedForTransition) return@LaunchedEffect
        while (isActive) {
            delay(interval)
            val view = textureView ?: continue
            // Never read back off the view here: that holds the main thread until the render thread is done with it, a
            // stumble each time. Missing one only leaves the colours where they are until the next.
            val bitmap = view.copyFrame(frameCapturePx, player.videoSize, clipAspect, contentMode)
            if (bitmap != null) {
                onFrameCaptured(bitmap.asImageBitmap())
            } else {
                Log.w(TAG, "periodic frame capture returned null")
            }
        }
    }

    // The still a clip starts on is its own first frame, and nothing is seen of the change. Coming back later, from a
    // failure or from off the screen, the frame it finds up may be another: that is a fade.
    var firstReveal by remember(canvas.url) { mutableStateOf(true) }
    LaunchedEffect(rendered && mayShow) {
        if (!rendered || !mayShow) return@LaunchedEffect
        delay(100)
        firstReveal = false
    }
    val alpha by animateFloatAsState(
        targetValue = if (rendered && mayShow) 1f else 0f,
        animationSpec = if (revealInstantly && firstReveal) snap() else spring(dampingRatio = 1f, stiffness = 60f),
        label = "canvasAlpha",
    )
    fun shownAlpha(): Float = if (lost) 0f else alpha

    // One from early on, so that there is one whatever takes the clip away.
    LaunchedEffect(rendered, keepsStill) {
        if (!rendered || !keepsStill) return@LaunchedEffect
        // Not while the cover is still leaving: its picture must not be swapped for another halfway.
        snapshotFlow { shownAlpha() }.first { it >= 1f }
        delay(FIRST_STILL_AFTER_MS)
        keepStill()
    }

    // Published rather than left for the caller to mirror with a second
    // animation off [onRenderedChanged]: one fade, one account of how far along
    // it is. Zeroed on the way out, or a caller would be left holding something
    // hidden behind a clip that is no longer mounted.
    val reportCover by rememberUpdatedState(onCoverChanged)
    LaunchedEffect(Unit) {
        snapshotFlow { shownAlpha() * currentPresentationAlpha() }.collect { reportCover(it) }
    }
    val currentOfferCover by rememberUpdatedState(offerCover)
    DisposableEffect(Unit) {
        currentOfferCover { shownAlpha() * currentPresentationAlpha() }
        onDispose {
            currentOfferCover(null)
            // The parent owns the still/canvas handoff. Never leave it holding
            // a Success from a player or TextureView that no longer exists.
            reportRendered(false)
            reportCover(0f)
            reportAspect(0f)
        }
    }

    AndroidView(
        factory = { viewContext ->
            val texture = TextureView(viewContext).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                // Blend rather than punch a hole: the still sleeve stays
                // visible underneath for the length of the fade.
                isOpaque = false
                this.alpha = 0f
                player.setVideoTextureView(this)
                // setVideoTextureView installs ExoPlayer's own listener, and
                // the player has to keep it — it is how the surface reaches
                // the video renderer at all. So wrap it rather than replace
                // it: everything is passed straight through, and the one
                // callback that matters here is noted on the way past.
                //
                // Asking the lifecycle instead would be simpler and wrong. The
                // surface comes back on the first traversal after the activity
                // is visible, which is *after* ON_RESUME — a repaint fired
                // there lands on the placeholder surface and the real one
                // arrives blank a moment later.
                val delegate = surfaceTextureListener
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    /** Whether the next surface is a replacement for one taken away. */
                    private var replacing = false

                    override fun onSurfaceTextureAvailable(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        delegate?.onSurfaceTextureAvailable(surface, width, height)
                        // The player has moved onto the new surface, so the
                        // one it was left holding can go.
                        teardown.releaseOrphan()
                        // The first surface needs nothing: prepare() paints it.
                        if (!replacing) return
                        replacing = false
                        Log.d(TAG, "surface recreated (gen $surfaceGeneration), waiting for frame")
                        surfaceGeneration++
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        delegate?.onSurfaceTextureSizeChanged(surface, width, height)
                        // The picture stays through a resize; only its fit is worked out anew, before this frame is drawn.
                        textureView?.applyContentTransform(clipAspect, currentContentMode, currentAlignPortraitTop)
                    }

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        replacing = true
                        Log.d(TAG, "surface destroyed, rendered=$rendered")
                        // The old buffer is gone now, not when/if ExoPlayer
                        // later reports another first frame. Restore the still
                        // artwork immediately so an empty replacement surface
                        // can never become the only visible artwork layer.
                        rendered = false
                        lost = true
                        gate.painted = false
                        // Going with the player — see [Teardown.orphan].
                        if (currentPausedForTransition || teardown.disposed) {
                            teardown.orphan = surface
                            return false
                        }
                        return delegate?.onSurfaceTextureDestroyed(surface) ?: true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                        delegate?.onSurfaceTextureUpdated(surface)
                        // An update with no picture in it: see [ResumeGate.painted].
                        if (!gate.painted && (surface.timestamp == 0L || surface.timestamp == gate.staleBuffer)) return
                        // A frame while playing is the clip moving on from its still.
                        if (gate.holdingStill && player.playWhenReady) {
                            gate.holdingStill = false
                            reportResumed()
                        }
                        // This callback is the proof that the current
                        // TextureView, rather than some previously destroyed
                        // surface, contains a drawable video buffer.
                        // In portrait-fit mode the frame is not handed to the
                        // still artwork until its aspect and transform are ready.
                        reveal()
                    }
                }
            }
            textureView = texture
            // Wrapped on every API level so there is one view tree to reason
            // about: below API 31 the frame is what draws [bottomFade], and
            // above it the frame is just a box around the texture.
            FadingBottomFrame(viewContext).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                addView(texture)
            }
        },
        update = { frame ->
            val view = frame.getChildAt(0) as TextureView
            val applied = frame.applied
            // Only when something they are made of has changed. The fade above
            // re-runs this block on every frame of a collapse or of the player
            // closing into the mini player, and each pass built a fresh matrix,
            // gradient and three RenderEffects for a picture that hadn't
            // moved — and re-setting the effect makes the node rebuild it.
            if (applied.transformDiffers(clipAspect, contentMode, alignPortraitTop, view.width, view.height)) {
                view.applyContentTransform(clipAspect, contentMode, alignPortraitTop)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (applied.fadeDiffers(bottomFade, bounds, bottomFadeEndPx, fadeEdge)) {
                    view.setBottomFade(bottomFade, bounds, bottomFadeEndPx, fadeEdge)
                }
            } else {
                frame.fadeFraction = bottomFade
                frame.fadeEndPx = bottomFadeEndPx
                frame.fadeEdge = fadeEdge
            }
        },
        modifier = modifier
            .onSizeChanged { bounds = it }
            // Set on the view itself. A Compose alpha layer over a TextureView
            // is not reliably composited, and this is the same fade either way.
            //
            // And here in the draw, not in the view's update above: that is
            // posted, and lands a frame or more after the state it follows. The
            // sleeve that takes over from the clip, and hands back to it, goes by
            // the same state in its own draw, so for those frames of a close the
            // artwork was on screen twice, and for one at the end of an open not
            // at all. The view's alpha is a property of its render node: it holds
            // for the very frame being drawn.
            .drawWithContent {
                val shown = if (contentMode == CanvasContentMode.FIT_PORTRAIT && clipAspect <= 0f) {
                    0f
                } else {
                    (if (underCover) clipUnderCover(shownAlpha()) else leadIn(shownAlpha())) * presentationAlpha()
                }
                textureView?.let { if (it.alpha != shown) it.alpha = shown }
                drawContent()
            },
    )
}

/**
 * A frame off the clip, no bigger than [maxPx] on its longest edge — see
 * [CanvasArtworkPlayer]'s `frameCapturePx`.
 *
 * The aspect is kept rather than squared off. Nothing downstream draws this,
 * but everything downstream *averages* it, and squashing one axis would quietly
 * reweight which part of the frame each average is mostly made of.
 *
 * Null whenever the view has no frame to give — it is laid out but not yet
 * measured, or its surface has gone. A caller that gets null should keep what
 * it already had; the next tick will have one.
 */
private fun TextureView.captureAt(
    maxPx: Int,
    clipAspect: Float,
    contentMode: CanvasContentMode,
    alignPortraitTop: Boolean,
): Bitmap? {
    val viewWidth = width
    val viewHeight = height
    if (viewWidth <= 0 || viewHeight <= 0) return null
    val scale = maxPx.toFloat() / maxOf(viewWidth, viewHeight)
    return runCatching {
        // TextureView.getBitmap copies its texture layer, before the view's
        // RenderEffect; the pre-31 mask is on the parent frame instead.
        // Neither display-only fade is baked into the mesh's sampled frame.
        val frame = if (scale >= 1f) {
            getBitmap()
        } else {
            getBitmap(
                (viewWidth * scale).roundToInt().coerceAtLeast(1),
                (viewHeight * scale).roundToInt().coerceAtLeast(1),
            )
        } ?: return null
        if (contentMode != CanvasContentMode.FIT_PORTRAIT || clipAspect >= 1f || clipAspect <= 0f) {
            return frame
        }

        // getBitmap includes the view's transform. Read back only at the small
        // requested size, then exclude the transparent contain margins before
        // handing pixels to the mesh or legacy palette (both average RGB).
        val viewAspect = viewWidth.toFloat() / viewHeight
        val contentWidth = if (clipAspect < viewAspect) frame.height * clipAspect else frame.width.toFloat()
        val contentHeight = if (clipAspect < viewAspect) frame.height.toFloat() else frame.width / clipAspect
        val left = ceil((frame.width - contentWidth) / 2f).toInt().coerceIn(0, frame.width - 1)
        val top = if (alignPortraitTop) 0 else
            ceil((frame.height - contentHeight) / 2f).toInt().coerceIn(0, frame.height - 1)
        val right = (frame.width - left).coerceAtLeast(left + 1)
        val bottom = if (alignPortraitTop) contentHeight.toInt().coerceIn(1, frame.height) else
            (frame.height - top).coerceAtLeast(top + 1)
        Bitmap.createBitmap(frame, left, top, right - left, bottom - top)
    }.getOrNull()
}

/**
 * What [captureAt] gives, copied straight off the decoder's last buffer and away from the main thread. Null where there is
 * nothing to copy, or it can't be.
 */
private suspend fun TextureView.copyFrame(
    maxPx: Int,
    video: VideoSize,
    clipAspect: Float,
    contentMode: CanvasContentMode,
): Bitmap? {
    val texture = surfaceTexture?.takeUnless { it.isReleased } ?: return null
    if (width <= 0 || height <= 0 || clipAspect <= 0f || video.width <= 0) return null
    val viewAspect = width.toFloat() / height
    return withContext(Dispatchers.Default) {
        val whole = Bitmap.createBitmap(
            (if (clipAspect >= 1f) maxPx.toFloat() else maxPx * clipAspect).roundToInt().coerceAtLeast(1),
            (if (clipAspect >= 1f) maxPx / clipAspect else maxPx.toFloat()).roundToInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        if (texture.copyInto(whole) != PixelCopy.SUCCESS) return@withContext null
        // Contained, all of it shows. Covering, only the middle does.
        if (contentMode == CanvasContentMode.FIT_PORTRAIT && clipAspect < 1f) return@withContext whole
        val shownWidth = (if (clipAspect > viewAspect) whole.height * viewAspect else whole.width.toFloat())
            .roundToInt().coerceIn(1, whole.width)
        val shownHeight = (if (clipAspect > viewAspect) whole.height.toFloat() else whole.width / viewAspect)
            .roundToInt().coerceIn(1, whole.height)
        Bitmap.createBitmap(whole, (whole.width - shownWidth) / 2, (whole.height - shownHeight) / 2, shownWidth, shownHeight)
    }
}

/** The decoder's last buffer into [bitmap], scaled to it; one of [PixelCopy]'s results. */
private suspend fun SurfaceTexture.copyInto(bitmap: Bitmap): Int = runCatching {
    suspendCancellableCoroutine { continuation ->
        val surface = Surface(this)
        PixelCopy.request(
            surface,
            bitmap,
            { result ->
                // Let go here rather than on cancellation: the copy may
                // still be reading from it.
                surface.release()
                if (continuation.isActive) continuation.resume(result)
            },
            mainHandler,
        )
    }
}.getOrDefault(PixelCopy.ERROR_UNKNOWN)

/**
 * The clip's current frame at the size it is shown, for a caller to draw in
 * its place — see [AndroidCanvasArtworkPlayer]'s `captureStill`.
 *
 * Copied off the decoder's last buffer with [PixelCopy], which on API 34+
 * runs on the render thread and leaves the main thread alone, and comes back
 * as the picture itself: no view transform, no transparent margins, the
 * clip's own shape, for the caller to crop exactly as the view does. Where
 * that copy fails, read back off the view instead, as [captureAt] does.
 */
private suspend fun TextureView.copyStill(
    video: VideoSize,
    clipAspect: Float,
    contentMode: CanvasContentMode,
    alignPortraitTop: Boolean,
): Bitmap? {
    val texture = surfaceTexture ?: return null
    val videoWidth = (video.width * video.pixelWidthHeightRatio).roundToInt()
    val videoHeight = video.height
    if (videoWidth <= 0 || videoHeight <= 0 || width <= 0 || height <= 0) return null
    // No bigger than the view shows it: across its width when contained, and
    // covering it when cropped.
    val contained = contentMode == CanvasContentMode.FIT_PORTRAIT && clipAspect > 0f && clipAspect < 1f
    val scale = minOf(
        1f,
        if (contained) {
            width.toFloat() / videoWidth
        } else {
            maxOf(width.toFloat() / videoWidth, height.toFloat() / videoHeight)
        },
    )
    val bitmap = Bitmap.createBitmap(
        (videoWidth * scale).roundToInt().coerceAtLeast(1),
        (videoHeight * scale).roundToInt().coerceAtLeast(1),
        Bitmap.Config.ARGB_8888,
    )
    val result = texture.copyInto(bitmap)
    if (result == PixelCopy.SUCCESS) return bitmap
    Log.w(TAG, "still copy failed ($result), reading the view instead")
    bitmap.recycle()
    return captureAt(maxOf(width, height), clipAspect, contentMode, alignPortraitTop)
}

/**
 * The clip's own opacity at [fade] of its way in: ahead of the cover that leaves by the same fade, as two pictures each at
 * half let a quarter of the dark behind them through.
 */
private fun leadIn(fade: Float): Float = fade / (fade + (1f - fade) * 0.25f)

/** How much two renditions of a clip may differ in shape, as a share. */
private const val SAME_SHAPE = 0.01f

/**
 * Big enough that averaging it is stable, small enough that reading it back off
 * the GPU is not an event. Every consumer reduces this to a handful of colours.
 */
private const val FRAME_CAPTURE_PX = 128

/**
 * A TextureView stretches its content to its own bounds. Compensate with a
 * transform: cover by default, or contain for a portrait clip when the hero
 * explicitly requests it. An unknown size clears the old transform.
 */
private fun TextureView.applyContentTransform(
    clipAspect: Float,
    contentMode: CanvasContentMode,
    alignPortraitTop: Boolean,
): Boolean {
    val bounds = IntSize(width, height)
    if (bounds.width <= 0 || bounds.height <= 0 || !clipAspect.isFinite() || clipAspect <= 0f) {
        setTransform(Matrix())
        return false
    }
    val viewAspect = bounds.width.toFloat() / bounds.height
    val pivotX = bounds.width / 2f
    val pivotY = if (alignPortraitTop && contentMode == CanvasContentMode.FIT_PORTRAIT && clipAspect < 1f) {
        0f
    } else bounds.height / 2f
    val matrix = Matrix().apply {
        val fit = contentMode == CanvasContentMode.FIT_PORTRAIT && clipAspect < 1f
        if (fit && clipAspect > viewAspect) {
            setScale(1f, viewAspect / clipAspect, pivotX, pivotY)
        } else if (fit) {
            setScale(clipAspect / viewAspect, 1f, pivotX, pivotY)
        } else if (clipAspect > viewAspect) {
            setScale(clipAspect / viewAspect, 1f, pivotX, pivotY)
        } else {
            setScale(1f, viewAspect / clipAspect, pivotX, pivotY)
        }
    }
    setTransform(matrix)
    return true
}

/**
 * Dissolves the clip's bottom edge into whatever is behind it.
 *
 * Done here, on the view's own RenderNode, rather than with a DstIn mask in the
 * caller's draw scope: a TextureView's frames are composited from its surface
 * and a Compose blend drawn over the node simply doesn't reach them — the mask
 * lands on the layer around the video and leaves the video's own hard edge
 * exactly where it was.
 *
 * [RenderEffect] is API 31+; below that [FadingBottomFrame] does the same job
 * the older way, with a saveLayer and a Porter-Duff mask.
 */
@RequiresApi(Build.VERSION_CODES.S)
private fun TextureView.setBottomFade(fraction: Float, bounds: IntSize, endPx: Float?, edge: CanvasFadeEdge) {
    val gradient = heroFadeGradient(fraction, endPx, bounds.width, bounds.height, edge)
    if (gradient == null) {
        setRenderEffect(null)
        return
    }
    // createOffsetEffect(0, 0) is the identity effect over the node's own
    // content, which is the only way to name "what this view drew" as the
    // destination of a blend.
    setRenderEffect(
        RenderEffect.createBlendModeEffect(
            RenderEffect.createOffsetEffect(0f, 0f),
            RenderEffect.createShaderEffect(gradient),
            BlendMode.DST_IN,
        ),
    )
}

/**
 * The banner's dissolve as one gradient, over the last [fraction] of the way to [endPx] (the view's own edge without one)
 * toward [edge]: the shared eased [HeroFade] curve. Null where there is none to draw.
 */
private fun heroFadeGradient(fraction: Float, endPx: Float?, width: Int, height: Int, edge: CanvasFadeEdge): LinearGradient? {
    val length = (if (edge == CanvasFadeEdge.BOTTOM) height else width).toFloat()
    val end = endPx?.coerceIn(0f, length) ?: length
    if (fraction <= 0.001f || end <= 0f) return null
    val start = end * (1f - fraction.coerceAtMost(1f))
    val colors = IntArray(HeroFade.alphas.size) { android.graphics.Color.argb((HeroFade.alphas[it] * 255f).toInt(), 0, 0, 0) }
    return when (edge) {
        CanvasFadeEdge.BOTTOM -> LinearGradient(0f, start, 0f, end, colors, HeroFade.positions, Shader.TileMode.CLAMP)
        CanvasFadeEdge.RIGHT -> LinearGradient(start, 0f, end, 0f, colors, HeroFade.positions, Shader.TileMode.CLAMP)
        CanvasFadeEdge.LEFT -> LinearGradient(length - start, 0f, length - end, 0f, colors, HeroFade.positions, Shader.TileMode.CLAMP)
    }
}

/**
 * The pre-[Build.VERSION_CODES.S] bottom fade: the same dissolve
 * [setBottomFade] gets from a [RenderEffect], done the way it was done before
 * there was one.
 *
 * Draw the child into an offscreen layer, paint a gradient over that layer with
 * [PorterDuff.Mode.DST_IN], then compose the result down. Because the layer is
 * this group's — not the TextureView's own node — the video frames are inside it
 * by the time the mask lands, which is exactly what a Compose blend over the
 * texture cannot achieve.
 *
 * It costs a full-screen offscreen buffer per frame, so it stays off entirely
 * while [fadeFraction] is zero: with no fade asked for this is a plain
 * FrameLayout and `dispatchDraw` takes the ordinary path.
 */
/**
 * What the update block last applied to the clip's view, so it re-applies a
 * transform or a fade only when one of its inputs has actually changed.
 */
private class AppliedLook {
    private var aspect = Float.NaN
    private var mode: CanvasContentMode? = null
    private var alignTop = false
    private var width = -1
    private var height = -1

    private var fade = Float.NaN
    private var fadeBounds = IntSize(-1, -1)
    private var fadeEnd: Float? = Float.NaN
    private var fadeEdge: CanvasFadeEdge? = null

    fun transformDiffers(
        clipAspect: Float,
        contentMode: CanvasContentMode,
        alignPortraitTop: Boolean,
        viewWidth: Int,
        viewHeight: Int,
    ): Boolean {
        if (clipAspect == aspect && contentMode == mode && alignPortraitTop == alignTop &&
            viewWidth == width && viewHeight == height
        ) return false
        aspect = clipAspect
        mode = contentMode
        alignTop = alignPortraitTop
        width = viewWidth
        height = viewHeight
        return true
    }

    fun fadeDiffers(fraction: Float, bounds: IntSize, endPx: Float?, edge: CanvasFadeEdge): Boolean {
        if (fraction == fade && bounds == fadeBounds && endPx == fadeEnd && edge == fadeEdge) return false
        fadeEdge = edge
        fade = fraction
        fadeBounds = bounds
        fadeEnd = endPx
        return true
    }
}

private class FadingBottomFrame(context: Context) : FrameLayout(context) {
    /** See [AppliedLook]. */
    val applied = AppliedLook()

    /** Share of the height, from the bottom, over which the child dissolves. */
    var fadeFraction: Float = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (clamped == field) return
            field = clamped
            // A software layer would defeat the point — the texture has to stay
            // hardware-composited — so this is only ever the invalidate.
            gradient = null
            invalidate()
        }
    /** Optional video bottom in this frame's pixels; null retains the historical view bottom. */
    var fadeEndPx: Float? = null
        set(value) {
            if (value == field) return
            field = value
            gradient = null
            invalidate()
        }

    var fadeEdge: CanvasFadeEdge = CanvasFadeEdge.BOTTOM
        set(value) {
            if (value == field) return
            field = value
            gradient = null
            invalidate()
        }

    private val maskPaint = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private var gradient: LinearGradient? = null
    private var gradientHeight = 0

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        gradient = null
    }

    override fun dispatchDraw(canvas: Canvas) {
        val shader = gradient?.takeIf { gradientHeight == height } ?: heroFadeGradient(fadeFraction, fadeEndPx, width, height, fadeEdge)
        if (shader == null) {
            super.dispatchDraw(canvas)
            return
        }
        gradient = shader
        gradientHeight = height
        maskPaint.shader = shader
        val layer = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        super.dispatchDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), maskPaint)
        canvas.restoreToCount(layer)
    }
}

/**
 * Apple serves HLS, Tidal and the community index serve MP4. Naming the type
 * saves ExoPlayer a sniff, and an unrecognised URL is left for it to work out.
 */
private fun mimeTypeOf(url: String): String? {
    val path = url.substringBefore('?').lowercase(Locale.ROOT)
    return when {
        path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
        path.endsWith(".mp4") -> MimeTypes.VIDEO_MP4
        else -> null
    }
}

/** The phone's decoder behind [CanvasArtworkPlayer] — see [PlayerHost.CanvasVideo]. */
@Composable
internal fun AndroidCanvasVideo(spec: CanvasVideoSpec, modifier: Modifier) = key(spec.canvas.url) {
    // One player and one view to a clip: another clip in the same place starts from nothing.
    AndroidCanvasArtworkPlayer(
        canvas = spec.canvas,
        isPlaying = spec.isPlaying,
        modifier = modifier,
        contentMode = spec.contentMode,
        alignPortraitTop = spec.alignPortraitTop,
        onAspectRatioChanged = spec.onAspectRatioChanged,
        portraitRevealBounds = spec.portraitRevealBounds,
        presentationAlpha = spec.presentationAlpha,
        onRenderedChanged = spec.onRenderedChanged,
        onFrameCaptured = spec.onFrameCaptured,
        refreshFrameEveryMs = spec.refreshFrameEveryMs,
        frameCapturePx = spec.frameCapturePx,
        onCoverChanged = spec.onCoverChanged,
        offerCover = spec.offerCover,
        bottomFade = spec.bottomFade,
        bottomFadeEndPx = spec.bottomFadeEndPx,
        fadeEdge = spec.fadeEdge,
        pausedForTransition = spec.pausedForTransition,
        offerPosition = spec.offerPosition,
        syncTo = spec.syncTo,
        resumeDelayMs = spec.resumeDelayMs,
        startPositionMs = spec.startPositionMs,
        revealInstantly = spec.revealInstantly,
        captureStill = spec.captureStill,
        onStillCaptured = spec.onStillCaptured,
        onResumed = spec.onResumed,
        keepsStill = spec.keepsStill,
        underCover = spec.underCover,
        mayShow = spec.mayShow,
    )
}

/**
 * What a canvas video is asked for at the most. A clip that only comes larger is played as it is.
 *
 * Every frame of one is a frame of the whole player drawn again, with the glass that is over it: the Android TV app asks
 * for fewer still.
 */
object CanvasPlaybackLimits {
    @Volatile
    var maxFrameRate: Int = 30

    internal const val MAX_WIDTH = 1080
    internal const val MAX_HEIGHT = 1920
    internal const val MAX_BITRATE = 8_000_000
}
