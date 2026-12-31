package com.music.bitchord.playback

/**
 * The row of a queue that other devices are told is playing: the current one, and, while the DJ talks (its clip cannot
 * be loaded anywhere else), the first song after it that can be. Null when there is none, and then nothing is shared.
 */
internal fun sharedRow(count: Int, current: Int, talking: Boolean, shareable: (Int) -> Boolean): Int? {
    if (current !in 0 until count) return null
    return if (talking) (current + 1 until count).firstOrNull(shareable) else current.takeIf(shareable)
}
