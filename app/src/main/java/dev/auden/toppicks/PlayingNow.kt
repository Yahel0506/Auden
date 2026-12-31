package dev.auden.toppicks

import android.os.SystemClock

/** The song on the player, for whoever must not delete it: told by the playback service as songs change. */
object PlayingNow {
    /** A song blending out is still heard for a while after the next one has taken over. */
    private const val FADE_OUT_MS = 60_000L

    private var current: String? = null
    private var previous: String? = null
    private var changedAt = 0L

    @Synchronized
    fun on(id: String?, now: Long = SystemClock.elapsedRealtime()) {
        if (id == current) return
        previous = current
        current = id
        changedAt = now
    }

    /** The player is gone. */
    @Synchronized
    fun stopped() {
        current = null
        previous = null
    }

    @Synchronized
    fun ids(now: Long = SystemClock.elapsedRealtime()): Set<String> =
        listOfNotNull(current, previous?.takeIf { now - changedAt < FADE_OUT_MS }).toSet()
}
