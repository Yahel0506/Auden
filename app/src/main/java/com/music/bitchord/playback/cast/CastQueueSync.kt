package com.music.bitchord.playback.cast

/** The decisions that keep a receiver's queue following the phone's, apart from the Cast SDK. */
internal object CastQueueSync {

    /**
     * How many of the receiver's upcoming rows already are what the phone plays next, from the first. [ahead] is
     * everything the receiver holds after the playing track, null where a row is not known yet.
     */
    fun matching(ahead: List<String?>, wanted: List<String>): Int {
        var kept = 0
        while (kept < ahead.size && kept < wanted.size && ahead[kept] == wanted[kept]) kept++
        return kept
    }

    /**
     * The address to look up an online copy of a track that plays from a file here, which a receiver cannot
     * read. Null for a file known by nothing but its own address: there is nothing to look up.
     */
    fun onlineCopyOf(mediaId: String): String? =
        mediaId.takeIf { it.isNotBlank() && ':' !in it && '/' !in it }?.let { "bitchord://watch?v=$it" }

    /**
     * Whether a receiver that moved on by itself to [playing] has to be sent to [phoneNext] instead. While the
     * phone's queue has edits the receiver has not taken ([stale]), what it moves to comes from the old order.
     */
    fun overrides(playing: String, phoneNext: String?, stale: Boolean): Boolean =
        stale && phoneNext != null && playing != phoneNext
}
