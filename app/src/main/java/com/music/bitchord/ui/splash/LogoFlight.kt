package com.music.bitchord.ui.splash

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.view.Choreographer
import android.view.SurfaceView
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.music.bitchord.R
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * The logo on its way from the splash to the setup's clip, with the page under it: a surface of its own over the window,
 * drawn on a thread of its own. The app is starting while it flies, and whatever holds the main thread does not hold this.
 *
 * It draws nothing until [cover], which has it take the place of the splash's last picture.
 */
@SuppressLint("ViewConstructor")
internal class LogoFlight(context: Context, private val dark: Boolean) : SurfaceView(context) {
    private val thread = HandlerThread("logo flight", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val handler = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val placed = Matrix()

    // Only on the thread.
    private var clean: Bitmap? = null
    private var shaded: Bitmap? = null

    private var from = Rect.Zero
    private var to = Rect.Zero
    private var splashFloor = Color.Black
    private var clipFloor = Color.Black

    init {
        setZOrderOnTop(true)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        val resources = context.resources
        handler.post {
            val whole = BitmapFactory.Options().apply { inScaled = false }
            clean = BitmapFactory.decodeResource(resources, R.drawable.splash_logo, whole)
            if (dark) shaded = BitmapFactory.decodeResource(resources, R.drawable.splash_logo_shaded, whole)
        }
    }

    /**
     * The logo as the splash's video left it, over a page of [splashFloor]. Both places are in this view's pixels. False
     * if there is no surface to draw it on.
     */
    suspend fun cover(from: Rect, to: Rect, splashFloor: Color, clipFloor: Color): Boolean = onThread { done ->
        this.from = from
        this.to = to
        this.splashFloor = splashFloor
        this.clipFloor = clipFloor
        done(draw(0f, 1f))
    }

    /** Takes it to the clip, on the app's own spring, and leaves it standing there on a page that has cleared. */
    suspend fun fly() {
        onThread { done -> eachFrame { seconds -> LogoLanding.flown(seconds).also { draw(it, 1f) } == 1f }.also { atEnd = { done(true) } } }
    }

    /** Lets the clip's own logo be seen in its place. */
    suspend fun leave() {
        onThread { done ->
            eachFrame { seconds -> (1f - seconds / LEAVE_S).coerceAtLeast(0f).also { draw(1f, it) } == 0f }.also { atEnd = { done(true) } }
        }
    }

    fun close() {
        atEnd = null
        thread.quitSafely()
    }

    private var atEnd: (() -> Unit)? = null

    private suspend fun onThread(block: ((Boolean) -> Unit) -> Unit): Boolean = suspendCancellableCoroutine { c ->
        val sent = handler.post { block { result -> main.post { if (c.isActive) c.resume(result) } } }
        if (!sent) c.resume(false)
    }

    /** Runs [frame] on every frame with the time gone by, until it says it is over. A late frame is caught up with, not leapt over. */
    private fun eachFrame(frame: (Float) -> Boolean) {
        val choreographer = Choreographer.getInstance()
        var last = 0L
        var seconds = 0f
        choreographer.postFrameCallback(object : Choreographer.FrameCallback {
            override fun doFrame(now: Long) {
                if (last != 0L) seconds += ((now - last) / 1_000_000_000f).coerceAtMost(MOST_FRAME_S)
                last = now
                if (frame(seconds)) atEnd?.invoke() else choreographer.postFrameCallback(this)
            }
        })
    }

    private fun draw(progress: Float, alpha: Float): Boolean {
        val surface = holder.surface
        if (!surface.isValid) return false
        return runCatching {
            val canvas = surface.lockHardwareCanvas()
            try {
                canvas.drawColor(0, PorterDuff.Mode.CLEAR)
                // Where the logo lands the page is already standing: the floor turns into its colour, then clears from it.
                val floor = lerp(splashFloor, clipFloor, (progress / 0.5f).coerceIn(0f, 1f))
                val floorAlpha = 1f - ((progress - 0.5f) / 0.5f).coerceIn(0f, 1f)
                if (floorAlpha > 0f) canvas.drawColor(floor.copy(alpha = floorAlpha).toArgb())
                val square = LogoLanding.squareAt(progress, from, to)
                paint.colorFilter = PorterDuffColorFilter(LogoLanding.inkAt(progress, dark).toArgb(), PorterDuff.Mode.SRC_IN)
                // In the dark video the light has not quite left the logo's edges by the last frame; it does as it goes.
                shaded?.let { canvas.drawCut(it, square, alpha * (1f - ((progress - 0.7f) / 0.3f).coerceIn(0f, 1f))) }
                clean?.let { canvas.drawCut(it, square, if (dark) alpha * (progress / 0.7f).coerceIn(0f, 1f) else alpha) }
            } finally {
                surface.unlockCanvasAndPost(canvas)
            }
        }.isSuccess
    }

    private fun Canvas.drawCut(cut: Bitmap, square: Rect, alpha: Float) {
        if (alpha <= 0f) return
        val side = square.width * LogoLanding.CUT_SHARE
        placed.setScale(side / cut.width, side / cut.height)
        placed.postTranslate(square.center.x - side / 2f, square.center.y - side / 2f)
        paint.alpha = (alpha * 255f + 0.5f).toInt()
        drawBitmap(cut, placed, paint)
    }

    private companion object {
        const val LEAVE_S = 0.08f
        const val MOST_FRAME_S = 1f / 30f
    }
}
