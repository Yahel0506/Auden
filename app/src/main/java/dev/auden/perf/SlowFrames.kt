package dev.auden.perf

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import com.music.bitchord.data.TrackLog

/**
 * Which screens drop frames, written to the app's log so that a report says where it stuttered and what else was going on.
 *
 * Android times every frame of a window by itself; this only keeps the slow ones, off the main thread, and writes one
 * line for a whole run of them.
 */
object SlowFrames {
    /** The page on show, as the app names it. */
    @Volatile
    var screen: String = "start"

    /** Whether a cover is being filmed, the heaviest thing the app does on its own. */
    @Volatile
    var filming: () -> Boolean = { false }

    private val tally = SlowFrameTally()
    private val handler by lazy { Handler(HandlerThread("slow-frames").apply { start() }.looper) }
    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
        if (metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) return@OnFrameMetricsAvailableListener
        note(metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000)
    }

    fun install(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = watch(activity.window)
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = unwatch(activity.window)
        })
    }

    private fun watch(window: Window) {
        runCatching { window.addOnFrameMetricsAvailableListener(listener, handler) }
    }

    private fun unwatch(window: Window) {
        runCatching { window.removeOnFrameMetricsAvailableListener(listener) }
    }

    private fun note(ms: Long, where: String = screen) {
        tally.add(ms, where, filming(), SystemClock.uptimeMillis())?.let { TrackLog.w("SlowFrames", it) }
    }

    /** Names the page on show. */
    @Composable
    fun OnScreen(name: String) {
        SideEffect { screen = name }
    }

    /** Times the window this is called in too, when it is one of its own, as the player's is. */
    @Composable
    fun WatchThisWindow() {
        val view = LocalView.current
        DisposableEffect(view) {
            val window = generateSequence(view.parent) { it.parent }.filterIsInstance<DialogWindowProvider>().firstOrNull()?.window
            window?.let(::watch)
            onDispose { window?.let(::unwatch) }
        }
    }

    /** Times a menu as it opens and closes: a popup has no window Android would time. */
    @Composable
    fun WatchMove(what: String, key: Any?) {
        LaunchedEffect(key) {
            val start = withFrameNanos { it }
            var last = start
            while (last - start < MOVE_NANOS) {
                val now = withFrameNanos { it }
                note((now - last) / 1_000_000, "$what over $screen")
                last = now
            }
        }
    }

    private const val MOVE_NANOS = 900_000_000L
}

/** Counts slow frames and says so in one line, no more often than [everyMs]. */
internal class SlowFrameTally(private val slowMs: Long = 50, private val badMs: Long = 120, private val everyMs: Long = 10_000) {
    private var count = 0
    private var worst = 0L
    private var worstAt = ""
    private var filmed = false
    private var saidAt = -everyMs

    /** The line to write, when there is something worth one: a frame long enough to see, or several slow ones. */
    @Synchronized
    fun add(ms: Long, where: String, filming: Boolean, now: Long): String? {
        if (ms < slowMs) return null
        count++
        filmed = filmed || filming
        if (ms > worst) {
            worst = ms
            worstAt = where
        }
        if (now - saidAt < everyMs || (worst < badMs && count < 5)) return null
        val line = "$count slow frames, the worst $worst ms on $worstAt" + if (filmed) ", while filming a cover" else ""
        count = 0
        worst = 0
        worstAt = ""
        filmed = false
        saidAt = now
        return line
    }
}
