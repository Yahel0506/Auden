package com.music.bitchord.data.scrobbling

/**
 * How much of a track was really listened to, from the playhead's own positions rather than a wall clock: playing
 * faster or slower moves it by what was heard, and a seek (a jump larger than [maxStepMs] either way) adds nothing.
 */
class ListenedTime(private val maxStepMs: Long = 5_000L) {
    private var last = -1L

    /** Content milliseconds listened to so far. */
    var listenedMs = 0L
        private set

    /** A new play of a track: nothing listened yet. */
    fun reset() {
        listenedMs = 0L
        last = -1L
    }

    /** Playback (re)started at [positionMs], after a pause or a seek: the next sample counts from here. */
    fun resumeAt(positionMs: Long) {
        last = positionMs
    }

    /** The playhead is at [positionMs] now. */
    fun sample(positionMs: Long) {
        val delta = positionMs - last
        if (last >= 0 && delta in 0..maxStepMs) listenedMs += delta
        last = positionMs
    }

    fun reached(thresholdMs: Long): Boolean = thresholdMs >= 0 && listenedMs >= thresholdMs
}
