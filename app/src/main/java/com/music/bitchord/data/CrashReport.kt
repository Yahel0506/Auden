package com.music.bitchord.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.music.bitchord.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What a listener can hand over when the app has closed on them, with no computer: the last uncaught exception, in full, and
 * the system's own record of how the process ended (a crash, a native crash, an ANR, a kill for memory or for using too much),
 * which Android keeps for the app from version 11. Copied from Settings ("Copy last crash report").
 */
object CrashReport {
    private const val FILE = "last_crash.txt"
    private val CLOCK = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)

    /** Writes each uncaught exception to a file before the process goes, then lets the previous handler have it. */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                File(app.filesDir, FILE).writeText(
                    "${CLOCK.format(Date())} on thread ${thread.name}\n" + error.stackTraceToString().take(40_000),
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The report as text: the build and the phone, the last exception caught, and the process's recent ends. */
    fun text(context: Context, device: Boolean = true): String = buildString {
        appendLine("Auden crash report — ${CLOCK.format(Date())}")
        appendLine("app ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${context.packageName}")
        if (device) {
            appendLine("${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}) — Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("fingerprint ${Build.FINGERPRINT}")
            appendLine("abi ${Build.SUPPORTED_ABIS.joinToString()} — ${Build.HARDWARE} / ${Build.SOC_MODEL.takeIf { Build.VERSION.SDK_INT >= 31 } ?: "?"}")
        }
        val manager = context.getSystemService(ActivityManager::class.java)
        if (device) appendLine("memory class ${manager?.memoryClass} MB — low RAM ${manager?.isLowRamDevice}")
        appendLine(runCatching { com.music.bitchord.ui.components.AppMixCoverVideos.report(context) }.getOrDefault("cover films: unknown"))
        appendLine()
        val saved = runCatching { File(context.filesDir, FILE).takeIf { it.exists() }?.readText() }.getOrNull()
        appendLine("── Last uncaught exception ──")
        appendLine(saved ?: "none recorded")
        appendLine()
        appendLine("── How the process ended (newest first) ──")
        if (Build.VERSION.SDK_INT < 30 || manager == null) {
            appendLine("not available before Android 11")
        } else {
            val exits = runCatching { manager.getHistoricalProcessExitReasons(context.packageName, 0, 10) }.getOrDefault(emptyList())
            if (exits.isEmpty()) appendLine("none recorded")
            exits.forEach { info ->
                appendLine("${CLOCK.format(Date(info.timestamp))} pid ${info.pid} — ${reason(info.reason)} (status ${info.status})")
                appendLine("  description: ${info.description ?: "-"}")
                appendLine("  importance ${info.importance}, pss ${info.pss / 1024} MB, rss ${info.rss / 1024} MB")
                // An ANR comes with its traces as text; a native crash with a protobuf tombstone, which is not text.
                if (info.reason == ApplicationExitInfo.REASON_ANR) {
                    runCatching { info.traceInputStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                        ?.takeIf { it.isNotBlank() }?.take(20_000)?.let { appendLine("  traces:\n$it") }
                }
            }
        }
    }

    private fun reason(code: Int) = when (code) {
        ApplicationExitInfo.REASON_CRASH -> "CRASH (uncaught exception)"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE (native signal)"
        ApplicationExitInfo.REASON_ANR -> "ANR (not responding)"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY (killed for memory)"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED (killed by a signal)"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        else -> "OTHER ($code)"
    }
}
