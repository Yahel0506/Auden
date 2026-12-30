package com.music.bitchord.ui.feedback

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.feedback.FeedbackClient

/** A beta says so in its version's name ("2.6.0-beta1"): see `bitchordBetaSuffix`. */
val isBetaBuild: Boolean = '-' in BuildConfig.VERSION_NAME

/** Where the feedback sheet is asked for from: the Home bar, Settings and a shake. */
object FeedbackUi {
    var open by mutableStateOf(false)
}

/**
 * The feedback sheet, and the shake that asks for it: anywhere on a beta, only in Settings on a release.
 */
@Composable
fun FeedbackHost(inSettings: Boolean, ready: Boolean) {
    if (!FeedbackClient.configured) return
    val view = LocalView.current
    ShakeEffect(enabled = ready && !FeedbackUi.open && (isBetaBuild || inSettings)) {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        FeedbackUi.open = true
    }
    if (FeedbackUi.open) FeedbackSheet(onDismiss = { FeedbackUi.open = false })
}

/** Three jolts within a second, well over what walking or setting the phone down gives. Listens only while in front. */
@Composable
private fun ShakeEffect(enabled: Boolean, onShake: () -> Unit) {
    val context = LocalContext.current
    val shaken by rememberUpdatedState(onShake)
    LifecycleResumeEffect(enabled) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val jolts = ArrayDeque<Long>()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = event.values
                if (x * x + y * y + z * z < JOLT_SQUARED) return
                val now = SystemClock.elapsedRealtime()
                if (jolts.isNotEmpty() && now - jolts.last() < JOLT_GAP_MS) return
                jolts.addLast(now)
                while (now - jolts.first() > WINDOW_MS) jolts.removeFirst()
                if (jolts.size >= JOLTS) {
                    jolts.clear()
                    shaken()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (enabled && sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onPauseOrDispose { manager?.unregisterListener(listener) }
    }
}

private const val JOLTS = 3
private const val JOLT_GAP_MS = 120L
private const val WINDOW_MS = 1_000L

/** 2.4 g, squared, in (m/s²)². */
private const val JOLT_SQUARED = (2.4f * 9.81f) * (2.4f * 9.81f)
