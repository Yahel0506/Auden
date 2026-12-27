package com.music.bitchord.ui.splash

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.StartCover
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.ExoPlayer
import com.music.bitchord.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The colour the light video's floor measures, for the moment before its first frame is in. */
val SplashLightBackground = Color(0xFFF4F5F8)

/**
 * The launch splash: the logo's liquid-glass animation, in the light or the dark cut, played once over the app as it
 * opens. It stands on the colour the video itself is made on, so it reads as the screen and not as a clip in a frame,
 * and it takes touches while it is up so nothing underneath is pressed by accident.
 *
 * It gives way when the video ends, with a short fade, or after [MAX_MS] if the video never starts (a device with no
 * decoder for it): the app should never be held behind a splash that cannot play.
 */
@OptIn(UnstableApi::class)
@Composable
fun LaunchSplash(dark: Boolean, appReady: Boolean, reveal: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>, onStatic: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val finished = rememberUpdatedState(onDone)
    val staticReached = rememberUpdatedState(onStatic)
    val appIsReady = rememberUpdatedState(appReady)
    // On a first launch the logo does not go away: it goes to its place in the setup's first page (see [LogoLanding]).
    val lands = remember {
        LogoLanding.reset()
        val isFirst = !AppSettings.onboardingComplete.value
        if (isFirst) StartCover.setupBegins()
        (isFirst && !AppSettings.reduceAnimation.value).also { LogoLanding.isExpected = it }
    }
    // The cut-out has taken the video's place; and the splash's square, in the root.
    var isCutOut by remember { mutableStateOf(false) }
    val flight = remember { if (lands) LogoFlight(context, dark) else null }
    DisposableEffect(flight) { onDispose { flight?.close() } }
    var home by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    // The way out is the video going on playing while the whole picture draws away from the viewer: the logo's scale
    // ([logoScale]), and the picture's opacity, which is [reveal] seen from the other side (0 to 1, owned by the caller
    // since it also moves the app: its scale, blur and opacity); the page the video stands on clears with it.
    val logoScale = remember { Animatable(1f) }
    val ended = remember { androidx.compose.runtime.mutableStateOf(false) }
    val renderedFirst = remember { androidx.compose.runtime.mutableStateOf(false) }

    // The splash stands on the colour the video is actually *drawn* in on this screen, read off its first frame: what a
    // decoder and a display make of the file is not quite the number in it, and a page colour chosen from the number
    // showed as a faint frame round the video. Until that frame is in, the colour the file measures.
    var floor by remember { androidx.compose.runtime.mutableStateOf(if (dark) Color.Black else SplashLightBackground) }
    val clipFloor = remember(dark) { com.music.bitchord.ui.welcome.WelcomePalette(light = !dark).bg }
    // The video is drawn on a SurfaceView, not a TextureView: a TextureView takes each new frame only when the main
    // thread draws, so while the app composes underneath (which holds that thread for long stretches) the video stood
    // still and then jumped. A SurfaceView's frames go straight from the decoder to the screen, whatever the main
    // thread is doing.
    val surfaceView = remember { mutableStateOf<SurfaceView?>(null) }
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_OFF
            setMediaItem(
                MediaItem.Builder()
                    // The logo's animation with its time already redistributed (see docs/SPLASH_TIMING.md): the sphere and
                    // the geometry at their own pace, the reflections over the glass icon fast, the glass gone by 580 ms.
                    .setUri(RawResourceDataSource.buildRawResourceUri(if (dark) R.raw.splash_dark_fast else R.raw.splash_light_fast))
                    .build(),
            )
            addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    renderedFirst.value = true
                }

                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) ended.value = true
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    ended.value = true
                }
            })
            prepare()
            playWhenReady = true
        }
    }
    val letGo = remember(player) { lazy { player.release() } }
    DisposableEffect(player) { onDispose { letGo.value } }

    // Whichever comes first: the video's end, or the longest the splash may hold the app.
    LaunchedEffect(Unit) {
        delay(MAX_MS)
        ended.value = true
    }
    // The app composes under the splash so it is ready when the splash ends. Its first composition holds the main thread
    // for a while, so it must not land before the video is on screen: it starts [COMPOSE_AFTER_FIRST_FRAME_MS] after the
    // first video frame is rendered (the decoder and surface are then up, and the logo is still gathering), or after
    // [COMPOSE_FALLBACK_MS] if no frame ever comes (no decoder: the splash then only waits out [MAX_MS]).
    // With [COMPOSE_UNDER_SPLASH] off it is the old behaviour: only once the picture stands still, at [STATIC_AT_MS].
    LaunchedEffect(player) {
        if (COMPOSE_UNDER_SPLASH) {
            val start = System.nanoTime()
            while (!ended.value && !renderedFirst.value && (System.nanoTime() - start) / 1_000_000 < COMPOSE_FALLBACK_MS) delay(10)
            if (renderedFirst.value) delay(COMPOSE_AFTER_FIRST_FRAME_MS)
        } else {
            while (!ended.value && player.currentPosition < STATIC_AT_MS) delay(50)
        }
        staticReached.value()
    }
    LaunchedEffect(renderedFirst.value) {
        if (!renderedFirst.value) return@LaunchedEffect
        delay(60)
        // Scaled down to a few pixels, so a corner is the average of the floor round it, not one grain of it.
        val view = surfaceView.value ?: return@LaunchedEffect
        val sample = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        if (copySurface(view, sample)) floor = Color(sample.getPixel(0, 0))
        sample.recycle()
    }
    LaunchedEffect(player) {
        // The way out starts a little before the video is over, while the picture is still just settling, so the one
        // movement runs into the other: the video goes on playing under it.
        while (!ended.value && (lands || player.currentPosition < AWAY_AT_MS)) delay(8)
        // The app is built in steps under the video (see BitChordApp). If it is not in yet the picture stands on its
        // page and the way out waits for it: never longer than [APP_WAIT_MAX_MS].
        var waited = 0L
        while (!appIsReady.value && waited < APP_WAIT_MAX_MS) {
            delay(16)
            waited += 16
        }
        while (lands && renderedFirst.value && LogoLanding.clip == null && waited < APP_WAIT_MAX_MS) {
            delay(16)
            waited += 16
        }
        val clip = LogoLanding.clip
        if (flight != null && renderedFirst.value && clip != null &&
            flight.cover(home.translate(-origin), clip.translate(-origin), floor, clipFloor)
        ) {
            // It is on screen a frame or two after it is drawn. Under it the video goes, and its decoder is the clip's.
            repeat(3) { withFrameNanos { } }
            isCutOut = true
            coroutineScope {
                launch { flight.fly() }
                withFrameNanos { }
                letGo.value
                LogoLanding.isClipWanted = true
            }
            withTimeoutOrNull(CLIP_WAIT_MAX_MS) { snapshotFlow { LogoLanding.isClipReady }.first { it } }
            LogoLanding.hasLanded = true
            repeat(3) { withFrameNanos { } }
            flight.leave()
            finished.value()
            return@LaunchedEffect
        }
        reveal.snapTo(0f)
        coroutineScope {
            launch { logoScale.animateTo(AWAY_TO, tween(AWAY_MS, easing = AwayEasing)) }
            // The app comes up over the picture (it is drawn above the splash while this runs), so the picture, a surface
            // behind the window that cannot fade, is covered by it as it shrinks.
            reveal.animateTo(1f, tween(REVEAL_MS, easing = androidx.compose.animation.core.CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)))
        }
        finished.value()
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            // Everything is swallowed, drags included: the app is composed underneath, and nothing of it may be touched.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            },
    ) {
        // The page the logo stands on: the app, coming up over it, is what clears it.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { if (!isCutOut) drawRect(floor) },
        )
        // The video is square: as wide as the screen allows, never taller than it.
        val side = if (maxWidth < maxHeight) maxWidth else maxHeight
        // Only the scale is on this layer: an ancestor's alpha would turn the surface's hole in the window into an
        // offscreen one, and the video would go.
        Box(
            Modifier
                .align(Alignment.Center)
                .size(side)
                .onGloballyPositioned { home = it.boundsInRoot() }
                .graphicsLayer {
                    scaleX = logoScale.value
                    scaleY = logoScale.value
                },
        ) {
            if (!isCutOut) AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also {
                        player.setVideoSurfaceView(it)
                        surfaceView.value = it
                    }
                },
                modifier = Modifier.fillMaxSize().feathered({ floor }) { true },
            )
        }
        if (flight != null) AndroidView(factory = { flight }, modifier = Modifier.fillMaxSize())
    }
}

/**
 * The video's floor is a hair off a flat colour (it is a compressed picture), and its square would show as a faint frame
 * on a tall screen: its four edges fade into the page colour instead, while [on] says there is a picture to fade.
 */
private fun Modifier.feathered(floor: () -> Color, on: () -> Boolean): Modifier = drawWithContent {
    drawContent()
    if (!on()) return@drawWithContent
    val colour = floor()
    val edge = size.minDimension * FEATHER
    for ((from, to) in listOf(
        Offset.Zero to Offset(0f, edge),
        Offset(0f, size.height) to Offset(0f, size.height - edge),
        Offset.Zero to Offset(edge, 0f),
        Offset(size.width, 0f) to Offset(size.width - edge, 0f),
    )) {
        drawRect(Brush.linearGradient(listOf(colour, Color.Transparent), start = from, end = to))
    }
}

/**
 * The picture is all but still when the way out starts (the glass has left it), so it eases in: a little speed at the
 * start ([AWAY_START_SPEED] of the whole way over the time) and a quadratic after it, never a pause or a turn back.
 */
private val AwayEasing = androidx.compose.animation.core.Easing { f ->
    AWAY_START_SPEED * f + (1f - AWAY_START_SPEED) * f * f
}

/** Copies the surface's current picture into [into] (scaled to its size); false if the surface is not there to copy. */
private suspend fun copySurface(view: SurfaceView, into: Bitmap): Boolean = suspendCancellableCoroutine { c ->
    if (!view.holder.surface.isValid) {
        c.resume(false)
        return@suspendCancellableCoroutine
    }
    runCatching {
        PixelCopy.request(view, into, { result -> if (c.isActive) c.resume(result == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
    }.onFailure { if (c.isActive) c.resume(false) }
}

/** The longest the splash may hold the app if the video never ends. */
private const val MAX_MS = 6_000L

/** Where the picture stops moving: the retimed video is 580 ms long. */
private const val STATIC_AT_MS = 480L

/** The longest the logo stands where it landed for the clip's frame to be under it. */
private const val CLIP_WAIT_MAX_MS = 2_500L

/** The longest the picture stands on its page, after the video, for the app under it to finish building. */
private const val APP_WAIT_MAX_MS = 3_000L

/**
 * The way out. It starts at [AWAY_AT_MS] of the video, a little before its end (580 ms), with the video still playing:
 * the picture shrinks to [AWAY_TO] of its size in [AWAY_MS], fading as the page clears, while the app comes up from
 * [APP_SCALE_FROM] and [APP_BLUR_FROM_DP] in [REVEAL_MS]. The whole of it comes to about 880 ms.
 */
private const val AWAY_AT_MS = 440L
private const val AWAY_TO = 0.59f
private const val AWAY_MS = 440
private const val AWAY_START_SPEED = 0.2f
private const val REVEAL_MS = 440
const val APP_SCALE_FROM = 1.08f
const val APP_BLUR_FROM_DP = 8f

/** Quick opt-out: false composes the app only once the picture has stopped moving, as before. */
private const val COMPOSE_UNDER_SPLASH = true
private const val COMPOSE_AFTER_FIRST_FRAME_MS = 100L
private const val COMPOSE_FALLBACK_MS = 400L

/** The share of the video's side its edges fade over. */
private const val FEATHER = 0.08f
