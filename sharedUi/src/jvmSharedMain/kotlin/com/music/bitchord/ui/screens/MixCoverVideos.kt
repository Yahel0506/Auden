package com.music.bitchord.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.runtime.LaunchedEffect
import com.music.bitchord.ui.components.LocalCoverTransition
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.model.TopPickKind
import com.music.bitchord.ui.player.CanvasArtworkPlayer

/**
 * What a cover's loop reads instead of the wall clock, when something is filming it: the cover's whole cycle as a
 * 0→1 value, set by whoever is recording. Null in the app proper, where [loopPhase] keeps its own time.
 */
val LocalCoverClock = staticCompositionLocalOf<State<Float>?> { null }

/** Where a generated list's finished cover video comes from. Installed by the app, which owns the encoder. */
interface MixCoverVideos {
    /**
     * The file URL of this cover's video, or null while there is none; asking for it also gets one made, once the
     * app is idle. Reading it again after it exists is what hands it over.
     */
    @Composable
    fun urlFor(kind: TopPickKind, images: List<String>, label: String, page: Boolean = false): String?

    /** The video's first frame, if it has already been read once: what the cover shows under the video and while it travels. */
    fun peekPoster(url: String): ImageBitmap? = null

    /** The video's first frame, read off the file. */
    suspend fun poster(url: String): ImageBitmap? = null

    /**
     * Whether the videos may move: false while the phone is saving power or running warm, when each one is a decoder
     * kept busy for nothing but looks. The cover then shows its first frame. Read in composition, so a change reaches the cards.
     */
    val playing: Boolean get() = true
}

private object NoMixCoverVideos : MixCoverVideos {
    @Composable
    override fun urlFor(kind: TopPickKind, images: List<String>, label: String, page: Boolean): String? = null
}

private var installedVideos: MixCoverVideos = NoMixCoverVideos

fun installMixCoverVideos(videos: MixCoverVideos) {
    installedVideos = videos
}

val LocalMixCoverVideos = staticCompositionLocalOf { installedVideos }

/** One cover's whole cycle, in ms: how long its video is. Zero for a cover that holds still. */
fun mixCoverPeriodMs(kind: TopPickKind): Int = when (kind) {
    TopPickKind.ONE_YEAR_AGO -> 0
    TopPickKind.IN_LOOP -> 40_000
    TopPickKind.LIKES_MIX -> 12_600
    TopPickKind.DEEP_CUTS, TopPickKind.ARTIST_AND_SIMILAR, TopPickKind.FEATURED_ARTIST -> 22_000
    TopPickKind.NEW_FOR_YOU -> 70_000
    else -> 30_000
}

/** The first frame of a cover's video, as a picture: kept under the video, and the only thing that travels between pages. */
@Composable
fun rememberMixCoverPoster(url: String?): ImageBitmap? {
    if (url == null) return null
    val videos = LocalMixCoverVideos.current
    var poster by remember(url) { mutableStateOf(videos.peekPoster(url)) }
    LaunchedEffect(url) { if (poster == null) poster = videos.poster(url) }
    return poster
}

/**
 * Whether a cover is travelling between pages. A video's surface takes no part in that move — it stays where the page was
 * — so it is only mounted when nothing is moving, and the picture of its first frame is what travels.
 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun coverIsTravelling(): Boolean = LocalCoverTransition.current?.shared?.isTransitionActive ?: false

/**
 * A cover's scene held still, for where there is no video yet. The scene is a lens over layers, which a shared cover
 * can't carry across pages (it lands in a corner, at the wrong size): so it is read once into a picture when the page is
 * at rest, and that picture is what travels. [onShot] is handed each picture as it is read.
 */
@Composable
fun TravellingScene(
    kind: TopPickKind,
    images: List<String>,
    label: String,
    page: Boolean,
    modifier: Modifier = Modifier,
    onShot: (ImageBitmap) -> Unit = {},
) {
    val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val key = remember(kind, images, label, page) { "${kind.name}|$page|$label|${images.joinToString("|")}" }
    // A scene that has been read back once, complete, is not composed again: it is a lens over a dozen layers, and the picture
    // of it is all a cover that holds still needs. Entering a page and leaving it were most of their cost in these.
    var shot by remember(key) { mutableStateOf(SceneShots.get(key)) }
    var final by remember(key) { mutableStateOf(SceneShots.get(key) != null) }
    val travelling = coverIsTravelling()
    val report by androidx.compose.runtime.rememberUpdatedState(onShot)
    LaunchedEffect(layer, travelling, key) {
        if (final) {
            shot?.let(report)
            return@LaunchedEffect
        }
        if (travelling) return@LaunchedEffect
        // As soon as its pictures are in: looked at every quarter second until the scene has more in it than its
        // background, then now and again. Waiting a set time instead left a page without its colours for a second.
        var tries = 0
        while (true) {
            kotlinx.coroutines.delay(if (tries == 0) 200 else 250)
            val picture = runCatching { layer.toImageBitmap() }.getOrNull()
            if (picture != null && (tries >= 16 || picture.hasPicture())) {
                shot = picture
                report(picture)
                break
            }
            tries++
        }
        // The scene is held still (no motion), so it only changes while its last pictures arrive: a few more looks, and no
        // more. Reading a layer back is a copy off the GPU at the cover's whole size.
        repeat(3) {
            kotlinx.coroutines.delay(3_000)
            runCatching { layer.toImageBitmap() }.getOrNull()?.let { shot = it; report(it) }
        }
        // Kept, once it is a picture and not a flat colour waiting for its photographs.
        shot?.takeIf { it.hasPicture() }?.let {
            SceneShots.put(key, it)
            final = true
        }
    }
    val held = shot
    Box(modifier) {
        if (held != null && (final || travelling)) {
            Image(held, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
            ) {
                MixCoverArt(kind, images, Modifier.fillMaxSize(), label = label, motion = false, shade = false, captionSpace = !page)
            }
        }
    }
}

/** The covers' scenes already read back, newest used last; the oldest goes when there are more than a screenful and a half. */
private object SceneShots {
    private val shots = object : LinkedHashMap<String, ImageBitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 24
    }
    fun get(key: String): ImageBitmap? = shots[key]
    fun put(key: String, value: ImageBitmap) { shots[key] = value }
}

/** Whether a read-back scene has pictures in it: a flat one is a scene whose images have not arrived. */
private fun ImageBitmap.hasPicture(): Boolean {
    val w = width
    val h = height
    if (w <= 0 || h <= 0) return false
    val pixels = IntArray(w * h)
    readPixels(pixels, 0, 0, w, h)
    var lo = 255
    var hi = 0
    var i = 0
    while (i < pixels.size) {
        val px = pixels[i]
        val luma = (((px shr 16) and 0xFF) * 3 + ((px shr 8) and 0xFF) * 6 + (px and 0xFF)) / 10
        if (luma < lo) lo = luma
        if (luma > hi) hi = luma
        i += 97
    }
    return hi - lo > 48
}

/**
 * A generated list's cover on its card: the first frame of its finished video, with the video itself over it once the
 * page is at rest — no scene being drawn, no lens re-run, and no pause for a scroll, since a video costs the same
 * moving as still. Until there is a video, the cover held still on the scene's first frame.
 */
@Composable
internal fun MixCoverCard(kind: TopPickKind, images: List<String>, label: String, modifier: Modifier = Modifier, page: Boolean = false) {
    val url = if (mixCoverPeriodMs(kind) > 0 && LocalArtworkImages.current) {
        LocalMixCoverVideos.current.urlFor(kind, images, label, page)
    } else null
    val poster = rememberMixCoverPoster(url)
    val travelling = coverIsTravelling()
    val canvas = remember(url) { url?.let { CanvasArtwork(url = it) } }
    Box(modifier.background(Color.Black)) {
        if (poster != null) {
            Image(poster, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            TravellingScene(kind, images, label, page, Modifier.fillMaxSize())
        }
        if (canvas != null && !travelling && LocalMixCoverVideos.current.playing) {
            CanvasArtworkPlayer(
                canvas = canvas,
                isPlaying = true,
                modifier = Modifier.fillMaxSize(),
                revealInstantly = true,
                // Only held while Home isn't being looked at; a scroll is no reason to stop a video.
                pausedForTransition = !LocalArtworkMotion.current,
            )
        }
        // The caption's shade, on the card; the page and the grid have their title elsewhere.
        if (!page) Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.62f))))
    }
}
