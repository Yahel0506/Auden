package com.music.bitchord.ui.player

/** What Karaoke is doing, as the lyrics view's button shows it. */
sealed interface KaraokeUiStatus {
    /** This phone cannot run Karaoke: no button. */
    data object Unavailable : KaraokeUiStatus

    /** Timed on this phone and too slow to keep up: the button stays, greyed, and says so. */
    data object TooSlow : KaraokeUiStatus

    /** Its model is not on the phone; turning it on asks first. */
    data class NeedsDownload(val bytes: Long) : KaraokeUiStatus

    data class Downloading(val fraction: Float) : KaraokeUiStatus

    data object Ready : KaraokeUiStatus

    /** On, and the stems for this place in the song are still being worked out. */
    data object Processing : KaraokeUiStatus

    data class Failed(val reason: String) : KaraokeUiStatus
}
