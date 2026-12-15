package com.music.bitchord.data.innertube

import com.music.bitchord.data.MonotonicClock

/**
 * Whether the next resolve may ask for YouTube Premium's Opus (itag 774) at all.
 *
 * Premium's rung is only offered to the signed-in clients, and their URLs have to be deciphered by running
 * YouTube's player JavaScript (the EJS solver). When that solver cannot handle the current player, every ask
 * fails slowly rather than at once, client after client and attempt after attempt:
 *
 * ```
 *   23:45:54.722  TIMING track selected: 2vySRN3VQDs
 *   23:46:06.552  EJS solve failed player=6a2b8527 type=QuickJsException
 *   23:46:15.101  cipher deobfuscation produced no url itag=774 … 140 141 249 250 251
 *   23:46:23.343  EJS solve failed player=6a2b8527 type=QuickJsException
 *   23:46:31.056  … still nothing, past half a minute in
 * ```
 *
 * The track no longer waits on that ask — it is made alongside the ordinary one and swapped in under the music
 * when it answers late (see [StreamResolver]'s `extractRacingPremium`) — but a Premium ask that fails, or comes
 * back without Premium's rung, stands Premium down for [STAND_DOWN_MS]: the player that failed it is the one every
 * other track will be deciphered with too, and a second ask per track that cannot help is only load. The
 * stand-down lapses on its own (YouTube rotates its player every few days, and the solver's preprocessed copy may
 * simply have been cold), and is lifted at once by a Premium ask that works or a change of account.
 */
internal class PremiumAudioGate(private val now: () -> Long = { MonotonicClock.nowMs() }) {

    @Volatile private var downUntil = 0L

    /** Whether Premium is to be asked for now, given that the listener wants it ([wanted]). */
    fun allows(wanted: Boolean): Boolean = wanted && now() >= downUntil

    /** The Premium ask failed, or answered without Premium's rung: only the ordinary one is made for a while. */
    fun standDown() {
        downUntil = now() + STAND_DOWN_MS
    }

    /** A Premium ask worked, or the account changed: whatever stood it down no longer holds. */
    fun reset() {
        downUntil = 0L
    }

    companion object {
        /**
         * How long the track waits for Premium's answer once the ordinary one is in hand. A healthy Premium ask
         * usually lands with it, and inside this the track starts on Premium with no seam; past it, the ordinary
         * stream plays and Premium is swapped in when it answers.
         */
        const val GRACE_MS = 1_500L

        /** How long to wait for Premium when the ordinary ask found nothing, and Premium is all that is left. */
        const val FALLBACK_MS = 10_000L

        /** How long Premium stays off after a failed ask. */
        const val STAND_DOWN_MS = 15 * 60 * 1000L
    }
}
