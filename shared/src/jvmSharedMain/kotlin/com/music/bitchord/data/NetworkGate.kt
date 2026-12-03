package com.music.bitchord.data

import java.io.IOException

/**
 * Whether the app is in offline mode, as far as the shared code is concerned: the app sets [offline] to its own
 * state, and the YouTube client refuses to open a connection while it says so — failing at once with
 * [OfflineException] instead of waiting out a timeout on a network that will not answer.
 */
object NetworkGate {
    @Volatile
    var offline: () -> Boolean = { false }
}

/** A request not sent because the app is offline. A transport failure that is not worth retrying. */
class OfflineException : IOException("Offline mode")
