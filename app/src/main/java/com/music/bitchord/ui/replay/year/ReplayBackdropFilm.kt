package com.music.bitchord.ui.replay.year

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RuntimeShader
import android.graphics.SurfaceTexture
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.music.bitchord.ui.player.artworkMeshColors
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "ReplayBackdrop"

/**
 * The Replay's background: liquid chrome — a dark, glossy surface poured into the lower part of the screen, its folds
 * catching a long white strip light and two coloured softboxes. The two colours are each card's own, taken from the
 * cover or the picture the card shows.
 *
 * It is not drawn live. When the story opens, the app films it once ([make]): for every card a still of the surface at
 * rest, and for every step between two neighbouring cards, either way, a short clip of the liquid flowing from one
 * shape and colour to the next, with a ripple running through it. A clip begins on exactly the still it leaves and
 * ends on exactly the one it reaches, so on screen ([ReplayBackdrop]) a card at rest is a picture, a change is a clip
 * played once, and nothing is ever rendered while the story is being looked at. The films are kept, keyed by the
 * colours, so the story opens on them the next time.
 *
 * Needs AGSL (Android 13); below that the stills and clips are never made and the backdrop stays its dark base.
 */
@Stable
class ReplayBackdropFilm(
    private val context: Context,
    /** The picture each card shows, in order: what its colours are taken from. */
    val pictures: List<String?>,
    /** The screen's height over its width, so the film is the screen's shape. */
    aspect: Float,
) {
    val width = FILM_WIDTH
    val height = ((FILM_WIDTH * aspect / 16f).toInt() * 16).coerceIn(FILM_WIDTH, FILM_WIDTH * 3)

    /** How much of the film is made, 0..1. */
    var progress by androidx.compose.runtime.mutableFloatStateOf(0f)
        private set

    /** Whether the whole film is made (or cannot be, on a phone without AGSL): the story waits for this. */
    var done by mutableStateOf(false)
        private set

    private fun tally(dir: File, count: Int) {
        val total = count * 2 + (count - 1).coerceAtLeast(0) * 2
        val made = (dir.listFiles()?.count { it.name.endsWith(".mp4") || it.name.endsWith(".png") } ?: 0) - 0
        progress = (made.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    /** Each card's still, once made. */
    val stills = mutableStateMapOf<Int, ImageBitmap>()

    /** Each card's swaying loop, as a file URI, once made. */
    val loops = mutableStateMapOf<Int, String>()

    /** Whether the filming under way is still wanted: false once the story that asked for it has closed. */
    @Volatile private var filmingActive: () -> Boolean = { true }

    /** Each step's clip, as a file URI, once made: (from, to). */
    val clips = mutableStateMapOf<Pair<Int, Int>, String>()

    /** Films everything not filmed yet: the stills first, then the steps in the order they will be needed. */
    suspend fun make() {
        if (Build.VERSION.SDK_INT < 33) {
            done = true
            return
        }
        // Keyed by the cards' pictures, not by the colours worked out from them: a picture that is slow to load one time
        // would otherwise give other colours, another key, and the whole film made again. The colours are worked out
        // once and kept with the film.
        val dir = withContext(kotlinx.coroutines.Dispatchers.IO) { directoryFor(pictures) }
        val looks = withContext(kotlinx.coroutines.Dispatchers.IO) {
            readLooks(dir) ?: pictures.mapIndexed { i, url -> lookFor(i, url) }.also { writeLooks(dir, it) }
        }
        // What was filmed before is there at once: read straight off the disk, without waiting on the filming thread,
        // which may still be busy with something else.
        withContext(kotlinx.coroutines.Dispatchers.IO) { loadFilmed(dir, looks.size) }
        withContext(filming) {
            val job = coroutineContext[kotlinx.coroutines.Job]
            // Asked between clips and between frames, so filming made obsolete lets the thread go at once.
            val active = { job?.isActive != false }
            runCatching { makeAll(dir, looks, active) }.onFailure { Log.w(TAG, "filming failed: $it") }
        }
        // Whatever happened, the story is not held back past this: a film that failed is played as far as it got.
        done = true
        progress = 1f
    }

    private fun loadFilmed(dir: File, count: Int) {
        for (i in 0 until count) {
            File(dir, "still_$i.png").takeIf { it.exists() }?.let { f ->
                android.graphics.BitmapFactory.decodeFile(f.absolutePath)?.let { stills[i] = it.asImageBitmap() }
            }
            File(dir, "loop_$i.mp4").takeIf { it.exists() }?.let { loops[i] = it.toURI().toString() }
            for (j in listOf(i - 1, i + 1)) {
                File(dir, "step_${i}_$j.mp4").takeIf { it.exists() }?.let { clips[i to j] = it.toURI().toString() }
            }
        }
    }

    @RequiresApi(33)
    private fun makeAll(dir: File, looks: List<Look>, active: () -> Boolean) {
        filmingActive = active
        val shader = RuntimeShader(CHROME_AGSL)
        looks.indices.forEach { i ->
            if (!active()) return
            val file = File(dir, "still_$i.png")
            if (file.exists() && i in stills) return@forEach
            if (!file.exists()) renderStill(shader, looks[i], file)
            android.graphics.BitmapFactory.decodeFile(file.absolutePath)?.let { stills[i] = it.asImageBitmap() }
            tally(dir, looks.size)
        }
        // In the order they are needed: a card's loop, the step on to the next, that one's loop, and so on; the steps
        // back last.
        fun clip(name: String, render: (File) -> Boolean): String? {
            val file = File(dir, name)
            if (!file.exists() && active()) {
                val tmp = File(dir, "$name.tmp")
                if (render(tmp)) tmp.renameTo(file) else tmp.delete()
            }
            return file.takeIf { it.exists() }?.toURI()?.toString()
        }
        // The steps first, both ways, in the order the story reaches them; then the cards' loops.
        for (i in 0 until looks.size - 1) {
            if (!active()) return
            clip("step_${i}_${i + 1}.mp4") { renderStep(shader, looks[i], looks[i + 1], forward = true, out = it) }
                ?.let { clips[i to i + 1] = it }
            tally(dir, looks.size)
            if (!active()) return
            clip("step_${i + 1}_$i.mp4") { renderStep(shader, looks[i + 1], looks[i], forward = false, out = it) }
                ?.let { clips[i + 1 to i] = it }
            tally(dir, looks.size)
        }
        for (i in looks.indices) {
            if (!active()) return
            clip("loop_$i.mp4") { renderLoop(shader, looks[i], it) }?.let { loops[i] = it }
            tally(dir, looks.size)
        }
    }

    // ── What each card looks like ──

    /** A card's liquid: its two colours, where its folds lie, and how high it is poured. */
    private class Look(val a: Color, val b: Color, val phase: Float, val level: Float)

    private suspend fun lookFor(index: Int, url: String?): Look {
        val colours = url?.let { picture ->
            runCatching {
                val request = ImageRequest.Builder(context).data(picture).size(128).allowHardware(false).build()
                val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult
                result?.image?.toBitmap()?.let { artworkMeshColors(it.asImageBitmap()) }
            }.getOrNull()
        }.orEmpty()
        val (a, b) = glowsOf(colours)
        return Look(a, b, phase = 0.7f + index * 1.9f, level = 0.33f + (index * 37 % 5) * 0.025f)
    }

    /**
     * The two softboxes' colours: the picture's two liveliest, raised to a light's brightness. A picture with hardly
     * any colour keeps hardly any, and its chrome is silver.
     */
    private fun glowsOf(colours: List<Color>): Pair<Color, Color> {
        if (colours.isEmpty()) return Color(0xFF5B3CFF) to Color(0xFF4FD6FF)
        val hsv = FloatArray(3)
        fun lit(c: Color): Color {
            android.graphics.Color.colorToHSV(c.toArgb(), hsv)
            if (hsv[1] > 0.12f) hsv[1] = hsv[1].coerceIn(0.55f, 0.95f)
            hsv[2] = hsv[2].coerceAtLeast(0.88f)
            return Color(android.graphics.Color.HSVToColor(hsv))
        }
        val ranked = colours.sortedByDescending { c ->
            android.graphics.Color.colorToHSV(c.toArgb(), hsv)
            hsv[1] * (0.4f + hsv[2])
        }
        val first = ranked[0]
        android.graphics.Color.colorToHSV(first.toArgb(), hsv)
        val firstHue = hsv[0]
        // The second the one furthest round the wheel from the first, so the two lights differ.
        val second = ranked.drop(1).maxByOrNull { c ->
            android.graphics.Color.colorToHSV(c.toArgb(), hsv)
            val d = kotlin.math.abs(hsv[0] - firstHue).let { minOf(it, 360f - it) }
            d * hsv[1]
        } ?: first
        return lit(first) to lit(second)
    }

    private fun directoryFor(pictures: List<String?>): File {
        val key = MessageDigest.getInstance("SHA-1").digest(
            (listOf("v$VERSION", "${width}x$height") + pictures.map { it.orEmpty() }).joinToString("|").toByteArray(),
        ).joinToString("") { "%02x".format(it) }.take(20)
        val root = File(context.filesDir, "replay_backdrop")
        // Only the one set is kept: a year with other cards films anew and the old set goes.
        root.listFiles()?.filter { it.name != key }?.forEach { it.deleteRecursively() }
        return File(root, key).also { it.mkdirs() }
    }

    /** The colours the film was made in, as kept beside it: one card a line. Null when there are none yet. */
    private fun readLooks(dir: File): List<Look>? = runCatching {
        val lines = File(dir, LOOKS_FILE).takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() } ?: return null
        if (lines.size != pictures.size) return null
        lines.map { line ->
            val (a, b, phase, level) = line.split(',')
            Look(Color(a.toLong().toInt()), Color(b.toLong().toInt()), phase.toFloat(), level.toFloat())
        }
    }.getOrNull()

    private fun writeLooks(dir: File, looks: List<Look>) {
        runCatching {
            File(dir, LOOKS_FILE).writeText(looks.joinToString("\n") { "${it.a.toArgb()},${it.b.toArgb()},${it.phase},${it.level}" })
        }
    }

    // ── Filming ──

    @RequiresApi(33)
    private fun frame(shader: RuntimeShader, canvas: Canvas, a: Look, b: Look, m: Float, ripple: Float, forward: Boolean, age: Float, sway: Float) {
        // The same shader every frame: setting a uniform makes the paint take a fresh snapshot of it when it is drawn.
        val s = shader
        s.setFloatUniform("res", width.toFloat(), height.toFloat())
        s.setFloatUniform("sw", sway)
        s.setFloatUniform("ph", a.phase + (b.phase - a.phase) * m)
        s.setFloatUniform("lvl", a.level + (b.level - a.level) * m)
        val ca = androidx.compose.ui.graphics.lerp(a.a, b.a, m)
        val cb = androidx.compose.ui.graphics.lerp(a.b, b.b, m)
        s.setFloatUniform("ca", ca.red, ca.green, ca.blue)
        s.setFloatUniform("cb", cb.red, cb.green, cb.blue)
        val aspect = width.toFloat() / height
        s.setFloatUniform("rip", aspect * 0.5f, if (forward) 1.05f else 0.30f, age, ripple)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint().apply { this.shader = s })
    }

    @RequiresApi(33)
    private fun renderStill(shader: RuntimeShader, look: Look, out: File) {
        val reader = ImageReader.newInstance(
            width, height, PixelFormat.RGBA_8888, 1,
            HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_CPU_READ_OFTEN,
        )
        try {
            val canvas = reader.surface.lockHardwareCanvas()
            try { frame(shader, canvas, look, look, 0f, 0f, true, 0f, sway = 0f) } finally { reader.surface.unlockCanvasAndPost(canvas) }
            var image: android.media.Image? = null
            for (attempt in 0 until 400) {
                image = reader.acquireLatestImage()
                if (image != null) break
                Thread.sleep(5)
            }
            val img = image ?: return
            img.use {
                val plane = it.planes[0]
                val padded = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, height, Bitmap.Config.ARGB_8888)
                padded.copyPixelsFromBuffer(plane.buffer)
                val bitmap = Bitmap.createBitmap(padded, 0, 0, width, height)
                out.outputStream().use { stream -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream) }
            }
        } finally {
            reader.close()
        }
    }

    /** One step's clip. The ripple rises and dies within it, so its first and last frames are the two stills. */
    @RequiresApi(33)
    private fun renderStep(shader: RuntimeShader, a: Look, b: Look, forward: Boolean, out: File): Boolean =
        encode(out, STEP_FRAMES + 1, FPS) { k, canvas ->
            val x = k / STEP_FRAMES.toFloat()
            // Slow out of the old shape, quick across, slow into the new: the way a liquid settles.
            val m = x * x * x * (x * (x * 6f - 15f) + 10f)
            val ripple = kotlin.math.sin(Math.PI * x).toFloat() * 0.55f
            frame(shader, canvas, a, b, m, ripple, forward, x * STEP_SECONDS, sway = 0f)
        }

    /**
     * A card's loop: the surface swaying gently on the spot, one full sway in [LOOP_SECONDS], so its last frame runs on
     * into its first. It starts where the card's still is, which is where a step into the card ends.
     */
    @RequiresApi(33)
    private fun renderLoop(shader: RuntimeShader, look: Look, out: File): Boolean =
        encode(out, LOOP_FRAMES, LOOP_FPS) { k, canvas ->
            frame(shader, canvas, look, look, 0f, 0f, true, 0f, sway = (2.0 * Math.PI * k / LOOP_FRAMES).toFloat())
        }

    /** Encodes [frames] frames, each drawn by [draw], to an MP4 at [out]. */
    @RequiresApi(33)
    private fun encode(out: File, frames: Int, fps: Int, draw: (Int, Canvas) -> Unit): Boolean {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, BITRATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var surfaceHeld: Surface? = null
        var muxerHeld: MediaMuxer? = null
        var written = 0
        var track = -1
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = codec.createInputSurface().also { surfaceHeld = it }
            codec.start()
            val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxerHeld = it }
            val info = MediaCodec.BufferInfo()
            fun drain(ending: Boolean) {
                var idle = 0
                while (true) {
                    val index = codec.dequeueOutputBuffer(info, if (ending) 10_000 else 0)
                    when {
                        index == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!ending || ++idle > 300) return
                        index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            track = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                        }
                        index >= 0 -> {
                            val data = codec.getOutputBuffer(index)
                            val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                            if (data != null && info.size > 0 && !config && track >= 0) {
                                // Stamped by its place in the clip, not by when it was drawn.
                                info.presentationTimeUs = written * 1_000_000L / fps
                                data.position(info.offset)
                                data.limit(info.offset + info.size)
                                muxer.writeSampleData(track, data, info)
                                written++
                            }
                            val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            codec.releaseOutputBuffer(index, false)
                            if (end) return
                        }
                    }
                }
            }
            for (k in 0 until frames) {
                if (!filmingActive()) return false
                val canvas = surface.lockHardwareCanvas()
                try { draw(k, canvas) } finally { surface.unlockCanvasAndPost(canvas) }
                drain(false)
                var spins = 0
                while (k - written > 12 && spins++ < 300) {
                    Thread.sleep(2)
                    drain(false)
                }
            }
            codec.signalEndOfInputStream()
            drain(true)
            return written >= frames * 3 / 4
        } catch (t: Throwable) {
            Log.w(TAG, "step failed: $t")
            return false
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { if (track >= 0) muxerHeld?.stop() }
            runCatching { muxerHeld?.release() }
            runCatching { surfaceHeld?.release() }
        }
    }

    private companion object {
        const val VERSION = 6
        const val LOOKS_FILE = "looks.txt"
        const val FILM_WIDTH = 544
        const val FPS = 30
        const val STEP_SECONDS = 1.6f
        const val STEP_FRAMES = 48
        const val BITRATE = 5_000_000
        const val LOOP_SECONDS = 6
        const val LOOP_FPS = 24
        const val LOOP_FRAMES = LOOP_SECONDS * LOOP_FPS

        /** One thread for all filming: the GPU and the encoder take one clip at a time. */
        val filming = Executors.newSingleThreadExecutor { r -> Thread(r, "replay-backdrop") }.asCoroutineDispatcher()
    }
}

/**
 * The one film being made or kept, for the year on offer: started as soon as Home has the year, so it is made in the
 * background long before the story is opened, and shared with the story when it is. Made again only when the cards'
 * pictures change.
 */
object ReplayBackdropFilms {
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    private var current: ReplayBackdropFilm? = null
    private var job: kotlinx.coroutines.Job? = null

    fun forYear(context: Context, year: ReplayYear): ReplayBackdropFilm {
        val pictures = year.slides.map { year.pictureOf(it) }
        current?.takeIf { it.pictures == pictures }?.let { return it }
        job?.cancel()
        val app = context.applicationContext
        val film = ReplayBackdropFilm(app, pictures, screenAspect(app))
        current = film
        job = scope.launch { film.make() }
        return film
    }

    /** The screen's full height over its width, bars and all, the same whoever asks. */
    private fun screenAspect(context: Context): Float {
        val wm = context.getSystemService(android.view.WindowManager::class.java)
        val bounds = if (Build.VERSION.SDK_INT >= 30) wm.maximumWindowMetrics.bounds else null
        val w = bounds?.width() ?: context.resources.displayMetrics.widthPixels
        val h = bounds?.height() ?: context.resources.displayMetrics.heightPixels
        return maxOf(w, h).toFloat() / minOf(w, h).coerceAtLeast(1)
    }
}

/**
 * The backdrop on screen. At rest it is the card's loop, the chrome swaying gently, playing on and on (the card's still
 * under it until the loop is up). When the card at rest changes to a neighbour, that step's clip fades in over the loop
 * in a moment — the loop may be anywhere in its sway, the clip begins at its start — and plays once; it ends on exactly
 * the first frame of the next card's loop, which takes over from it unseen. Before anything is filmed it is the dark
 * the liquid sits on. Held, with [running] off, the loop stops where it is.
 */
@Composable
fun ReplayBackdrop(film: ReplayBackdropFilm?, index: Int, reduceMotion: Boolean, running: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var resting by remember { mutableIntStateOf(index) }
    var stepping by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var loopShown by remember { mutableStateOf(false) }
    var stepUp by remember { mutableStateOf(false) }
    val stepAlpha by animateFloatAsState(if (stepUp) 1f else 0f, tween(if (stepUp) STEP_FADE_MS else 0), label = "backdrop-step")

    fun silentPlayer() = ExoPlayer.Builder(context).build().apply {
        volume = 0f
        trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
    }
    val loopPlayer = remember { silentPlayer().apply { repeatMode = Player.REPEAT_MODE_ALL } }
    val stepPlayer = remember { silentPlayer() }
    var loopOf by remember { mutableIntStateOf(-1) }
    // The loop the loop layer should be showing: a frame from any other (the one before, still running out) never
    // brings the layer back.
    var expectedLoop by remember { mutableStateOf<String?>(null) }

    DisposableEffect(loopPlayer, stepPlayer) {
        val loopListener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                val playing = loopPlayer.currentMediaItem?.localConfiguration?.uri?.toString()
                if (playing == null || playing != expectedLoop) return
                loopShown = true
                // The next card's loop is up under the step's last frame, which is the same picture: the step can go.
                if (stepping == null) stepUp = false
            }
        }
        val stepListener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                stepUp = true
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) stepping?.let { (_, to) -> stepping = null; resting = to }
            }
        }
        loopPlayer.addListener(loopListener)
        stepPlayer.addListener(stepListener)
        onDispose {
            loopPlayer.removeListener(loopListener)
            stepPlayer.removeListener(stepListener)
            loopPlayer.release()
            stepPlayer.release()
        }
    }

    // The resting card's loop, as soon as it is filmed. Two copies queued, so it runs on from one pass into the next
    // without the hitch a repeat of one item has.
    val loop = film?.loops?.get(resting)
    LaunchedEffect(resting, loop) {
        if (loopOf == resting && expectedLoop == loop) return@LaunchedEffect
        // Another card is at rest: the old loop goes from view at once, whether or not this card's loop is ready —
        // under it is this card's still, which is the step's last frame.
        loopShown = false
        loopOf = resting
        expectedLoop = loop
        if (loop == null) {
            loopPlayer.stop()
            loopPlayer.clearMediaItems()
            return@LaunchedEffect
        }
        val item = MediaItem.fromUri(loop)
        loopPlayer.setMediaItems(listOf(item, item))
        loopPlayer.prepare()
    }
    LaunchedEffect(running, reduceMotion) { loopPlayer.playWhenReady = running && !reduceMotion }
    // A step that has no next loop to hand over to yet simply leaves its last frame, which is the next still.
    LaunchedEffect(resting, loop) {
        if (stepping == null && loop == null) {
            delay(150)
            stepUp = false
        }
    }

    LaunchedEffect(index) {
        val from = stepping?.second ?: resting
        if (index == from) return@LaunchedEffect
        val clip = film?.clips?.get(from to index)
        if (clip == null || reduceMotion) {
            stepping = null
            stepUp = false
            resting = index
            return@LaunchedEffect
        }
        stepUp = false
        stepping = from to index
        stepPlayer.setMediaItem(MediaItem.fromUri(clip))
        stepPlayer.prepare()
        stepPlayer.play()
    }

    Box(modifier.fillMaxSize().background(Color(0xFF08080B))) {
        val still = film?.stills?.get(resting)
        val stillAlpha by animateFloatAsState(if (still != null) 1f else 0f, tween(700), label = "backdrop-still")
        if (still != null) {
            Image(still, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize().alpha(stillAlpha))
        }
        AndroidView(
            factory = { ctx -> TextureView(ctx).also { loopPlayer.setVideoTextureView(it) } },
            modifier = Modifier.fillMaxSize().alpha(if (loopShown) 1f else 0f),
        )
        AndroidView(
            factory = { ctx -> TextureView(ctx).also { stepPlayer.setVideoTextureView(it) } },
            modifier = Modifier.fillMaxSize().alpha(stepAlpha),
        )
    }
}

/** How long a step's clip takes to come in over the loop it leaves. */
private const val STEP_FADE_MS = 280

private const val CHROME_AGSL = """
uniform float2 res;
uniform float ph;    // where the folds lie
uniform float lvl;   // how high the liquid is poured
uniform float3 ca;   // the softbox on one side
uniform float3 cb;   // and on the other
uniform float4 rip;  // a ripple: x, y, age in seconds, strength
uniform float sw;    // the sway, an angle: a full turn is one loop

float surf(float2 p) {
    float f = 13.0;
    // The gentle sway: the folds drift a little and back, every term a whole number of turns of sw, so it loops.
    float qx = p.x + 0.10 * sin(p.y * 4.0 + ph) + 0.014 * sin(sw + p.y * 3.0);
    float qy = p.y + 0.08 * cos(p.x * 3.5 - ph * 0.8) + 0.011 * cos(sw + p.x * 2.6);
    float rx = qx + 0.05 * sin(qy * f * 0.9 + 1.3 + 0.35 * sin(sw));
    float ry = qy + 0.05 * cos(qx * f * 0.8 + 2.1 + 0.30 * cos(2.0 * sw));
    float h = 0.6 * sin(rx * f * 0.7 + ry * f * 0.45) + 0.4 * sin(-rx * f * 0.35 + ry * f * 0.9 + 1.0);
    if (rip.w > 0.0) {
        float d = length(p - rip.xy);
        float w = d - rip.z * 0.75;
        h += rip.w * exp(-(w * w) / 0.010) * sin(w * 38.0);
    }
    return h;
}

float ss(float a, float b, float v) {
    float t = clamp((v - a) / (b - a), 0.0, 1.0);
    return t * t * (3.0 - 2.0 * t);
}

half4 main(float2 fc) {
    float2 p = fc / res.y;
    float e = 1.0 / res.y;
    float h = surf(p);
    float hx = (surf(p + float2(e, 0.0)) - h) / e;
    float hy = (surf(p + float2(0.0, e)) - h) / e;
    float3 n = normalize(float3(-hx * 0.08, -hy * 0.08, 1.0));
    float rx = n.x;
    float ry = n.y;

    // A dark studio: one long white strip light above, two coloured softboxes either side, a faint floor.
    float strip = exp(-((ry + 0.38) * (ry + 0.38)) / 0.0025) * ss(-0.7, -0.2, rx) * ss(0.7, 0.2, rx);
    float boxA = exp(-((rx + 0.42) * (rx + 0.42) / 0.03 + (ry - 0.05) * (ry - 0.05) / 0.10));
    float boxB = exp(-((rx - 0.42) * (rx - 0.42) / 0.03 + (ry + 0.05) * (ry + 0.05) / 0.10));
    float floorLight = ss(0.15, 0.6, ry) * 0.10;
    float3 base = float3(0.030, 0.030, 0.040);
    float3 c = base * 0.4 + float3(strip * 0.95) + ca * boxA + cb * boxB + floorLight * (ca + cb) * 0.5;
    float fres = 1.0 - n.z;
    c += float3(fres * fres * 0.25);

    // Poured into the lower part of the screen; above it, the dark.
    float y = p.y;
    float mask = ss(lvl, lvl + 0.35, y);
    c = base + (c - base) * mask;
    return half4(clamp(c, 0.0, 1.0), 1.0);
}
"""
