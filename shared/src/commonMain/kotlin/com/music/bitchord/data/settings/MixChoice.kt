package com.music.bitchord.data.settings

import com.music.bitchord.playback.smart.FilterTransitionVariant
import com.music.bitchord.playback.smart.TransitionPlan
import com.music.bitchord.playback.smart.TransitionStyle

/**
 * How Automix goes from one song to the next: what the listener asks for, and what a planned transition turned out to be.
 * As a request, one that a pair of songs can't take is answered as [AUTO].
 */
enum class MixChoice {
    /** Automix looks at the two songs and decides. */
    AUTO,

    /** Bars of both songs looped over each other. */
    LOOP,

    /** The two on one beat, the low end handed over on it. */
    BLEND,

    /** The outgoing song goes behind a closing filter while the next one opens. */
    FILTER,

    /** The low end changes hands at once, the rest around it. */
    BASS,

    /** The last beat of the outgoing song repeats away over the next one. */
    ECHO,

    /** One goes down as the other comes up, at the end of the song. */
    CROSSFADE,

    /** The next song starts when this one ends. */
    NONE,
    ;

    companion object {
        /** What [plan] is, in these words. */
        fun of(plan: TransitionPlan): MixChoice = when {
            plan.blocked -> NONE
            plan.transitionStyle == TransitionStyle.GAPLESS -> NONE
            plan.transitionStyle == TransitionStyle.EQUAL_POWER -> CROSSFADE
            plan.transitionStyle == TransitionStyle.DJ_BLEND -> BLEND
            plan.echoSeconds > 0.0 -> ECHO
            plan.filterVariant == FilterTransitionVariant.BASS_HANDOFF -> BASS
            else -> FILTER
        }
    }
}

/** A [choice] made for one pair of songs only, by their queue ids. */
data class PairMix(val outgoing: String, val incoming: String, val choice: MixChoice)
