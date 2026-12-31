package com.music.bitchord.ui.components

import android.app.Activity
import android.app.Application
import android.app.Presentation
import android.content.Context
import android.os.Build
import androidx.compose.runtime.mutableStateOf
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Bundle
import android.util.Log
import android.view.Surface
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.music.bitchord.data.model.TopPickKind
import com.music.bitchord.ui.screens.LocalArtworkImages
import com.music.bitchord.ui.screens.LocalArtworkMotion
import com.music.bitchord.ui.screens.LocalCoverClock
import com.music.bitchord.ui.screens.MixCoverArt
import com.music.bitchord.ui.screens.MixCoverVideos
import com.music.bitchord.ui.screens.mixCoverPeriodMs
import java.io.File
import java.lang.ref.WeakReference
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread

private const val TAG = "MixCoverVideos"

/**
 * The generated lists' covers, filmed once and played as video.
 *
 * A cover is a live scene: photographs, a lens that bends what is under it, a loop moving all of it. Drawn on Home
 * that is a shader and several layers redrawn every frame for as long as the card is up. Instead, the cover is
 * filmed once, when its list is made: the very same composable, on a display of its own that feeds a video
 * encoder, with its clock stepped by hand one frame at a time (so it does not take the cover's whole length to film
 * it, and no frame is missed whatever the phone is doing). What Home plays afterwards is just the file.
 */
/**
 * Why a cover may not be filmed now, or null. The listener's own tap ([manual]: Animate or Regenerate) is never refused for
 * the phone's condition: strikes, battery saver, warmth, a low battery and low RAM only gate the automatic filming that
 * nobody asked for. Only what is physically needed stays: a hardware encoder that takes a surface at the sizes filmed.
 * A manual film that crashes still adds a strike (the lock file is the same), which is the existing intent, but the
 * strikes never stop a later manual one.
 */
internal fun filmGate(
    manual: Boolean, strikes: Int, maxStrikes: Int, encoderFits: Boolean, lowRam: Boolean, calm: Boolean, charging: Boolean, batteryLevel: Int,
): String? {
    if (!encoderFits) return "no hardware encoder that fits"
    if (manual) return null
    if (strikes >= maxStrikes) return "stopped after $maxStrikes crashes while filming"
    if (lowRam) return "low-RAM phone"
    if (!calm) return "battery saver or phone warm"
    return if (charging || batteryLevel >= 60) null else "battery at $batteryLevel% and not charging"
}

object AppMixCoverVideos : MixCoverVideos {
    // A card's cover is 3:4 with room kept for its caption; a page's, and the Library grid's, is square and centred.
    // The dpi follows the width, so both are the same 192 dp across and the scene lays out the same way in each.
    private const val CARD_WIDTH = 720
    private const val CARD_HEIGHT = 960
    private const val PAGE_SIDE = 900
    private const val FPS = 30
    private const val BITRATE = 5_000_000
    private const val WARM_FRAMES = 90
    private const val VERSION = 4
    private const val SETTLE_MS = 4_000L
    private const val KEY_FILM_STRIKES = "film_strikes"
    private const val KEY_LAST_FILM = "last_film"
    private const val MAX_STRIKES = 3

    private lateinit var app: Application
    private var top = WeakReference<Activity>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queue = Mutex()

    /** When a finger last touched the app, so films wait for the phone to be left alone. */
    private val lastTouch = java.util.concurrent.atomic.AtomicLong(0)
    private const val IDLE_MS = 4_000L

    /** How long the phone has to be left alone mid-film before it goes on. */
    private const val PAUSE_MS = 1_500L

    /** What is open that filming would make stutter: the player, a menu. They have windows of their own, whose touches are not seen here. */
    private val held = java.util.Collections.synchronizedSet(HashSet<Any>())

    /** No filming while [on]: for what covers the page and has to move well. */
    fun hold(who: Any, on: Boolean) {
        if (on) held.add(who) else held.remove(who)
        lastTouch.set(android.os.SystemClock.uptimeMillis())
    }

    /** Whether a film waits for the listener; the time it does is not counted against it. */
    @Volatile private var paused = false

    private suspend fun leftAlone(ms: Long) {
        if (held.isEmpty() && idleFor() >= ms) return
        paused = true
        try {
            while (held.isNotEmpty() || idleFor() < ms) delay(100)
        } finally {
            paused = false
        }
    }

    @Volatile private var rolling = false

    /** [film], given up on after [limitMs] of work, without what it spent waiting. */
    private suspend fun <T> withinWork(limitMs: Long, film: suspend () -> T): T = kotlinx.coroutines.coroutineScope {
        val work = async { film() }
        val watch = launch {
            var worked = 0L
            while (worked < limitMs) {
                delay(1_000)
                if (!paused) worked += 1_000
            }
            work.cancel(kotlinx.coroutines.CancellationException("took over ${limitMs / 1000} s"))
        }
        try {
            work.await()
        } finally {
            watch.cancel()
        }
    }

    private fun idleFor() = android.os.SystemClock.uptimeMillis() - lastTouch.get()

    private class TouchWatcher(private val inner: android.view.Window.Callback) : android.view.Window.Callback by inner {
        override fun dispatchTouchEvent(event: android.view.MotionEvent?): Boolean {
            lastTouch.set(android.os.SystemClock.uptimeMillis())
            return inner.dispatchTouchEvent(event)
        }
    }

    private fun watchTouches(activity: Activity) {
        val window = activity.window ?: return
        val callback = window.callback ?: return
        if (callback !is TouchWatcher) window.callback = TouchWatcher(callback)
    }
    private val asked = HashSet<String>()

    /** The videos being made, or waiting their turn, by file name, with how far along each is (0..1). Read in composition. */
    private val filming = androidx.compose.runtime.mutableStateMapOf<String, Float>()

    /** Where a cover's animation stands, as the Top Picks' option shows it. */
    sealed interface CoverFilm {
        /** Not made, or not finished or failed: the option retries it. */
        data object Missing : CoverFilm
        /** Being made: [percent] of both its videos. */
        data class Filming(val percent: Int) : CoverFilm
        /** Made: the option remakes it, whatever was wrong with it. */
        data object Ready : CoverFilm
    }

    /** The state of this cover's animation. Reads the files and the film in progress, so it follows them. */
    @Composable
    fun stateOf(kind: TopPickKind, images: List<String>, label: String): CoverFilm {
        landed.intValue
        if (!::app.isInitialized) return CoverFilm.Missing
        val files = listOf(false, true).map { fileFor(kind, images, label, it) }
        if (files.any { it.name in filming }) {
            val total = files.sumOf { f -> (filming[f.name] ?: if (f.exists()) 1f else 0f).toDouble() } / files.size
            return CoverFilm.Filming((total * 100).toInt().coerceIn(0, 99))
        }
        return if (files.all { it.exists() }) CoverFilm.Ready else CoverFilm.Missing
    }

    /**
     * Films this cover, asked for by the listener: what is missing, or all of it again when [regenerate] (the current
     * videos stay until the new ones are finished, then are replaced). Returns why it cannot be filmed now, or null when it is
     * on its way.
     */
    fun animate(kind: TopPickKind, images: List<String>, label: String, regenerate: Boolean): String? {
        if (!::app.isInitialized || images.isEmpty() || mixCoverPeriodMs(kind) == 0) return null
        filmBlocker(manual = true)?.let { return it }
        for (page in listOf(false, true)) {
            val file = fileFor(kind, images, label, page)
            if (file.name in filming) continue
            if (!regenerate && file.exists()) continue
            asked.remove(file.name)
            enqueue(kind, images, label, page, file, force = regenerate, manual = true)
        }
        return null
    }

    /** Bumped each time a video lands, so the cards asking for one look again. */
    private val landed = mutableIntStateOf(0)

    /** Whether the covers' videos play: not while the phone saves power or runs warm. Read in composition. */
    private val playingState = mutableStateOf(true)
    override val playing: Boolean get() = playingState.value

    private val prefs get() = app.getSharedPreferences("mix_cover_videos", Context.MODE_PRIVATE)

    /** Filming stops after the process crashed in the middle of it [MAX_STRIKES] times running; a film that ends well clears the count. */
        private fun note(text: String) {
        prefs.edit().putString(KEY_LAST_FILM, "${java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())} $text").apply()
    }

    /** What the covers' films did last and whether they are allowed, for the report the listener can copy. */
    fun report(context: Context): String {
        val prefs = context.getSharedPreferences("mix_cover_videos", Context.MODE_PRIVATE)
        val files = File(context.filesDir, "mix_cover_videos").listFiles { f -> f.name.endsWith(".mp4") }.orEmpty()
        return "cover films: ${files.size} made (${files.sumOf { it.length() } / 1_048_576} MB), strikes ${prefs.getInt(KEY_FILM_STRIKES, 0)}/$MAX_STRIKES — " +
            (prefs.getString(KEY_LAST_FILM, null) ?: "none tried")
    }

    /** Whether the process was last taken down by a crash, and not by the user, an update or the system reclaiming memory. */
    private fun lastExitWasCrash(): Boolean {
        if (Build.VERSION.SDK_INT < 30) return true
        return runCatching {
            val exit = app.getSystemService(android.app.ActivityManager::class.java)
                .getHistoricalProcessExitReasons(app.packageName, 0, 1).firstOrNull() ?: return true
            exit.reason == android.app.ApplicationExitInfo.REASON_CRASH ||
                exit.reason == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE ||
                exit.reason == android.app.ApplicationExitInfo.REASON_UNKNOWN
        }.getOrDefault(true)
    }

    private fun lockFile() = File(app.filesDir, "mix_cover_film.lock")

    private fun power() = app.getSystemService(android.os.PowerManager::class.java)

    private fun calm(): Boolean {
        val power = power() ?: return true
        if (power.isPowerSaveMode) return false
        if (Build.VERSION.SDK_INT >= 29 && power.currentThermalStatus >= android.os.PowerManager.THERMAL_STATUS_MODERATE) return false
        return true
    }

    /** Whether an AVC encoder here takes a surface at the sizes filmed; checked once. */
    private val encoderFits: Boolean by lazy {
        runCatching {
            android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
                info.isEncoder && !info.isSoftwareOnly && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) } &&
                    info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).let { caps ->
                        caps.colorFormats.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface) &&
                            caps.videoCapabilities?.let { v -> v.isSizeSupported(CARD_WIDTH, CARD_HEIGHT) && v.isSizeSupported(PAGE_SIDE, PAGE_SIDE) } == true
                    }
            }
        }.getOrDefault(false)
    }

    /**
     * Whether a cover may be filmed now. Filming takes the main thread whole, keeps an encoder and a virtual display busy
     * and runs the scene a frame at a time: so only on a phone that can (a hardware encoder that fits, no earlier crash
     * while filming, not a low-memory phone), when it is idle enough to afford it (not saving power, not warm, and
     * charging or with most of its battery left).
     */
    private fun filmBlocker(manual: Boolean): String? {
        val manager = app.getSystemService(android.app.ActivityManager::class.java)
        val battery = app.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.let { it.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, 100) * 100 / it.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) } ?: 100
        val charging = battery?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1).let {
            it == android.os.BatteryManager.BATTERY_STATUS_CHARGING || it == android.os.BatteryManager.BATTERY_STATUS_FULL
        }
        return filmGate(
            manual = manual, strikes = prefs.getInt(KEY_FILM_STRIKES, 0), maxStrikes = MAX_STRIKES, encoderFits = encoderFits,
            lowRam = manager?.isLowRamDevice == true, calm = calm(), charging = charging, batteryLevel = level,
        )
    }

    fun install(application: Application) {
        app = application
        dev.auden.perf.SlowFrames.filming = { rolling && !paused }
        // A lock left behind means the last process died in the middle of a film. Only a crash counts against filming: an
        // update, the user closing the app or the system reclaiming memory also leave one, and say nothing about the encoder.
        if (lockFile().exists()) {
            lockFile().delete()
            if (lastExitWasCrash()) {
                prefs.edit().putInt(KEY_FILM_STRIKES, prefs.getInt(KEY_FILM_STRIKES, 0) + 1).apply()
                note("the process crashed while filming")
            } else {
                note("the process was ended while filming (not a crash)")
            }
        }
        playingState.value = calm()
        val refresh = { playingState.value = calm() }
        application.registerReceiver(
            object : android.content.BroadcastReceiver() { override fun onReceive(context: Context?, intent: android.content.Intent?) = refresh() },
            android.content.IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
        )
        if (Build.VERSION.SDK_INT >= 29) {
            runCatching { power()?.addThermalStatusListener { refresh() } }
        }
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                top = WeakReference(activity)
                watchTouches(activity)
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    private fun dir() = File(app.filesDir, "mix_cover_videos").also { it.mkdirs() }

    private fun fileFor(kind: TopPickKind, images: List<String>, label: String, page: Boolean): File {
        val key = MessageDigest.getInstance("SHA-1")
            .digest("$VERSION|${if (page) "page" else "card"}|${kind.name}|$label|${images.joinToString("|")}".toByteArray())
            .joinToString("") { "%02x".format(it) }.take(24)
        return File(dir(), "$key.mp4")
    }

    private val posters = android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(8)

    override fun peekPoster(url: String) = posters.get(url)

    override suspend fun poster(url: String): androidx.compose.ui.graphics.ImageBitmap? {
        posters.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            val retriever = android.media.MediaMetadataRetriever()
            try {
                retriever.setDataSource(File(java.net.URI(url)).path)
                retriever.getFrameAtTime(0, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?.asImageBitmap()?.also { posters.put(url, it) }
            } catch (t: Throwable) {
                Log.w(TAG, "poster: $t")
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    @Composable
    override fun urlFor(kind: TopPickKind, images: List<String>, label: String, page: Boolean): String? {
        if (images.isEmpty()) return null
        val file = remember(kind, images, label, page) { fileFor(kind, images, label, page) }
        landed.intValue // read, so a video landing asks again
        if (file.exists()) return file.toURI().toString()
        LaunchedEffect(file) {
            // Not while the card is still arriving or the page is moving: let Home settle first.
            delay(3_000)
            enqueue(kind, images, label, page, file)
            // The page and the Library's grid want the square one: made right behind the card's, so it is there when opened.
            if (!page) enqueue(kind, images, label, true, fileFor(kind, images, label, true))
        }
        return null
    }

    /** Films a cover's two videos ahead of time, for a list not on screen yet. */
    fun prefilm(kind: TopPickKind, images: List<String>, label: String) {
        if (!::app.isInitialized || images.isEmpty() || mixCoverPeriodMs(kind) == 0) return
        for (page in listOf(false, true)) enqueue(kind, images, label, page, fileFor(kind, images, label, page))
    }

    /** Whether both of a cover's videos are made, so the list can go on screen with its cover already moving. */
    fun isReady(kind: TopPickKind, images: List<String>, label: String): Boolean {
        if (!::app.isInitialized || images.isEmpty() || mixCoverPeriodMs(kind) == 0) return true
        return fileFor(kind, images, label, false).exists() && fileFor(kind, images, label, true).exists()
    }

    /** Deletes every video but these covers': a cover is made again each hour, and they would pile up. */
    fun keepOnly(covers: List<Triple<TopPickKind, List<String>, String>>) {
        if (!::app.isInitialized) return
        val names = covers.flatMap { (kind, images, label) ->
            listOf(false, true).map { fileFor(kind, images, label, it).name }
        }.toSet()
        val settled = System.currentTimeMillis() - 30 * 60_000L
        dir().listFiles()?.forEach { f ->
            if (f.name.removeSuffix(".tmp") !in names && f.lastModified() < settled && f.delete()) {
                scope.launch { asked.remove(f.name) }
            }
        }
    }

    private fun enqueue(kind: TopPickKind, images: List<String>, label: String, page: Boolean, file: File, force: Boolean = false, manual: Boolean = false) {
        if (!asked.add(file.name)) return
        filming[file.name] = 0f
        scope.launch {
            try {
              queue.withLock {
                if (file.exists() && !force) return@withLock
                // The display needs the app on screen; wait for it rather than film a page nobody has open.
                while (ProcessLifecycleOwner.get().lifecycle.currentState < Lifecycle.State.RESUMED || top.get() == null) {
                    delay(2_000)
                }
                // Filming takes the main thread: not while a finger is on the screen or has just left it.
                leftAlone(IDLE_MS)
                // Not now: asked again the next time Home asks, and the cover stays on its first frame meanwhile.
                val blocker = filmBlocker(manual)
                if (blocker != null) {
                    note("not filming: $blocker")
                    asked.remove(file.name)
                    return@withLock
                }
                val tmp = File(file.parentFile, file.name + ".tmp")
                // Written before the encoder is touched and removed when the film is over: found at the next start, it says the
                // process was lost in between.
                runCatching { lockFile().writeText(file.name) }
                val ok = try {
                    runCatching {
                        rolling = true
                        withinWork(mixCoverPeriodMs(kind) / 1000L * 2 + 120_000L) {
                            film(top.get()!!, kind, images, label, page, tmp) { filming[file.name] = it }
                        }
                    }.onFailure {
                        Log.w(TAG, "film ${kind.name} failed: $it")
                        note("${kind.name} ${if (page) "page" else "card"} failed: $it")
                    }.getOrDefault(false)
                } finally {
                    rolling = false
                    runCatching { lockFile().delete() }
                }
                if (ok && tmp.renameTo(file)) {
                    prefs.edit().putInt(KEY_FILM_STRIKES, 0).apply()
                    posters.evictAll()
                    filming.remove(file.name)
                    landed.intValue++
                    // Filming takes the main thread whole: the next one waits until this card has mounted its player
                    // and is moving, instead of leaving it still for as long as the next film is warming up.
                    delay(SETTLE_MS)
                } else {
                    tmp.delete()
                    asked.remove(file.name) // tried again the next time Home asks
                }
              }
            } finally {
                filming.remove(file.name)
            }
        }
    }

    private class Owner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry(this)
        private val controller = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry
        override val viewModelStore = ViewModelStore()

        init {
            controller.performAttach()
            controller.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun finish() {
            registry.currentState = Lifecycle.State.DESTROYED
            viewModelStore.clear()
        }
    }

    private suspend fun film(
        host: Activity,
        kind: TopPickKind,
        images: List<String>,
        label: String,
        page: Boolean,
        out: File,
        onProgress: (Float) -> Unit = {},
    ): Boolean {
        val width = if (page) PAGE_SIDE else CARD_WIDTH
        val height = if (page) PAGE_SIDE else CARD_HEIGHT
        val dpi = 600 * width / CARD_WIDTH
        val frames = mixCoverPeriodMs(kind) * FPS / 1000
        val phase = mutableFloatStateOf(0f)
        val owner = Owner()

        // The encoder: frames come in on a surface, the display below draws onto it.
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, BITRATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val encoderSurface = encoder.createInputSurface()
        encoder.start()

        // While the scene is still loading its pictures nothing is kept: the display feeds this reader, which
        // throws each frame away, and is pointed at the encoder only once it is warm.
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ r -> r.acquireLatestImage()?.close() }, null)
        val display = (app.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).createVirtualDisplay(
            "mix-cover", width, height, dpi, reader.surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
        )
        val written = AtomicInteger(0)
        val done = CompletableDeferred<Boolean>()
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val drain = thread(name = "mix-cover-drain") {
            val info = MediaCodec.BufferInfo()
            var track = -1
            var ok = true
            try {
                loop@ while (true) {
                    val index = encoder.dequeueOutputBuffer(info, 200_000)
                    when {
                        index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            track = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                        }
                        index >= 0 -> {
                            val data = encoder.getOutputBuffer(index)
                            val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                            if (data != null && info.size > 0 && !config && track >= 0) {
                                // Stamped by its place in the loop, not by when it was drawn.
                                info.presentationTimeUs = written.get() * 1_000_000L / FPS
                                data.position(info.offset)
                                data.limit(info.offset + info.size)
                                muxer.writeSampleData(track, data, info)
                                written.incrementAndGet()
                            }
                            val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            encoder.releaseOutputBuffer(index, false)
                            if (end) break@loop
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "drain: $t")
                ok = false
            }
            done.complete(ok && track >= 0)
        }

        var presentation: Presentation? = null
        try {
            presentation = object : Presentation(host, display.display) {
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    val decor = window!!.decorView
                    decor.setViewTreeLifecycleOwner(owner)
                    decor.setViewTreeSavedStateRegistryOwner(owner)
                    decor.setViewTreeViewModelStoreOwner(owner)
                    setContentView(
                        ComposeView(context).apply {
                            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            setContent {
                                CompositionLocalProvider(
                                    LocalCoverClock provides phase,
                                    LocalArtworkMotion provides true,
                                    LocalArtworkImages provides true,
                                ) {
                                    Box(Modifier.fillMaxSize()) {
                                        // The card's own cover, without the caption's shade: that goes over the video.
                                        MixCoverArt(kind, images, Modifier.fillMaxSize(), label = label, motion = true, shade = false, captionSpace = !page)
                                    }
                                }
                            }
                        },
                    )
                }
            }.also { it.show() }

            // Warm: the pictures load and the first frames settle, and nothing is kept. The clock runs through the
            // loop's last stretch, so every one of these frames differs from the one before it.
            repeat(WARM_FRAMES) { i ->
                leftAlone(PAUSE_MS)
                awaitFrame()
                phase.floatValue = ((frames - WARM_FRAMES + i).mod(frames)).toFloat() / frames
            }
            display.surface = encoderSurface

            // Filmed: one step of the clock a frame, waiting each time for the encoder to be no more than a few
            // frames behind, so a frame is never lost to a full queue.
            for (i in 0 until frames) {
                // The listener touched the phone mid-film: the scene waits, so their scroll is not drawn beside it.
                leftAlone(PAUSE_MS)
                awaitFrame()
                phase.floatValue = i.toFloat() / frames
                if (i % 10 == 0) onProgress(i.toFloat() / frames * 0.98f)
                var waited = 0
                while (i - written.get() > 3 && waited < 100) {
                    delay(5)
                    waited += 5
                }
            }
            // A last frame, so the final step is not left in the encoder.
            awaitFrame()
            phase.floatValue = 0f
            delay(200)
        } finally {
            runCatching { presentation?.dismiss() }
            runCatching { display.release() }
            runCatching { encoder.signalEndOfInputStream() }
        }
        val ok = withContext(Dispatchers.IO) { done.await() }
        runCatching { drain.join(2_000) }
        runCatching { encoder.stop() }
        runCatching { encoder.release() }
        runCatching { muxer.stop() }
        runCatching { muxer.release() }
        runCatching { reader.close() }
        runCatching { encoderSurface.release() }
        owner.finish()
        Log.i(TAG, "filmed ${kind.name}: ${written.get()} of $frames frames, ${out.length() / 1024} KB")
        note("${kind.name} ${if (page) "page" else "card"}: ${written.get()} of $frames frames, ${out.length() / 1024} KB, encoder ${if (ok) "ok" else "failed"}")
        return ok && written.get() >= frames / 2
    }
}
