package com.music.bitchord.playback

import androidx.media3.common.C
import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.karaoke.StemCut
import com.music.bitchord.playback.karaoke.StemSeparator
import kotlin.math.abs
import kotlin.math.exp

/** One track's stems; see [com.music.bitchord.playback.karaoke.KaraokeMasks]. */
fun interface KaraokeMaskSource {
    /**
     * Fills [into] with each stem's share of every bin ([StemSeparator.STEMS] runs of
     * [StemSeparator.BINS]) for [channel] of the frame centred on [trackSample] of a
     * [sampleRate] stream, or returns false while that part isn't ready.
     */
    fun sharesAt(trackSample: Long, sampleRate: Int, channel: Int, into: FloatArray): Boolean
}

/**
 * Karaoke's stage of the [com.music.bitchord.playback.audio.DspChain]: drums, bass, other
 * and vocals each set to their own level ([StemCut]), first in the chain so the cut works on
 * the track as decoded.
 *
 * While cutting, the output is the input [latencyUs] later, masks or none, so a mask arriving (or the slider
 * moving) never shifts the audio; the sink takes the same amount off the position it reports, which keeps the
 * lyrics on what is heard. Turning it on or off crossfades, over [fadeFrames] (at least the latency), between the input as it comes and the
 * cut's output: the cut's first [StemCut.LATENCY] samples are the delayed input from before it was on, never
 * silence, and a stage turned off keeps running while the fade drains what the cut still holds, so that is played out
 * rather than cut off or zeroed. The two
 * differ in time by [latencyUs], so the audio moves by that much once, as a smooth splice. Stereo only: a mono
 * stream has no centre to find.
 *
 * Masks are looked up by track sample, from the track time the sink sets in [blockTrackUs]
 * before each block. A gapless change reaches this sink before the service hears of it, so
 * [onStreamBoundary] moves to the `upcoming` source until [setSources] catches up.
 */
class KaraokeProcessor {
    @Volatile var enabled = false

    /** The sliders, in [StemSeparator]'s stem order: 1 as recorded, 0 as much out as the stems find. */
    @Volatile var levels: FloatArray = FloatArray(StemSeparator.STEMS) { 1f }

    /** Track time of the next block, in µs, or [C.TIME_UNSET] when the sink can't say. */
    var blockTrackUs = C.TIME_UNSET

    @Volatile private var current: KaraokeMaskSource? = null
    @Volatile private var upcoming: KaraokeMaskSource? = null
    @Volatile private var pastBoundary = false

    private var sampleRate = 0
    private var channels = 0
    private var cut: StemCut? = null
    private var fed = 0L
    private var trackOffset = 0L
    private var scratch = FloatArray(0)

    /** The last [StemCut.LATENCY] frames of input, the delayed input the cut hasn't produced yet when it starts. */
    private val tail = FloatArray(StemCut.LATENCY * 2)

    /** How far the output is from the input as it comes (0) to the cut's output (1). */
    private var mix = 0f

    /** The vocal and other levels in use: [levels] approached over a few tens of ms, so a slider jump is not a step. */
    private val smoothed = FloatArray(StemSeparator.STEMS) { 1f }

    /** Whether the last block went through the cut (false on a mono stream, or one the chain never sees). */
    @Volatile var running = false
        private set

    /** How far behind the input the output runs; 0 while not cutting. */
    val latencyUs: Long
        get() = if (cut != null && sampleRate > 0) StemCut.LATENCY * 1_000_000L / sampleRate else 0L

    /** The playing track's masks and the next one's. Called on every track change. */
    fun setSources(current: KaraokeMaskSource?, upcoming: KaraokeMaskSource?) {
        this.current = current
        this.upcoming = upcoming
        pastBoundary = false
    }

    fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        channels = channelCount
        cut = null
        mix = 0f
        tail.fill(0f)
    }

    fun process(block: AudioBlock) {
        val frames = block.frameCount
        if (channels != 2 || sampleRate <= 0 || frames == 0) {
            cut = null
            running = false
            mix = 0f
            return
        }
        if (scratch.size < frames * 2) scratch = FloatArray(frames * 2)
        block.samples.copyInto(scratch, 0, 0, frames * 2)
        val target = if (enabled) 1f else 0f
        if (cut == null && !enabled) {
            // Not cutting and nothing left to fade out: the audio is untouched, the tail follows it.
            mix = 0f
            running = false
            remember(frames)
            return
        }
        running = true
        val active = cut ?: StemCut().also {
            cut = it
            fed = 0
            levels.copyInto(smoothed)
        }
        glideLevels(frames)
        smoothed.copyInto(active.levels)
        // Rounded: block times are whole µs, and truncating would jitter the mapping by a sample.
        if (blockTrackUs != C.TIME_UNSET) trackOffset = (blockTrackUs * sampleRate + 500_000L) / 1_000_000L - fed
        val source = if (pastBoundary) upcoming else current
        val offset = trackOffset
        active.process(scratch, frames, block.samples) { centre, channel, into ->
            val sample = centre + offset
            source != null && sample >= 0 && source.sharesAt(sample, sampleRate, channel, into)
        }
        val step = 1f / fadeFrames(sampleRate)
        val latency = StemCut.LATENCY
        for (j in 0 until frames) {
            val warming = fed + j < latency
            for (c in 0..1) {
                val k = j * 2 + c
                // The cut hasn't a sample to give yet: the input from LATENCY frames ago, which is what it will give.
                val wet = if (warming) (if (k < latency * 2) tail[k] else scratch[k - latency * 2]) else block.samples[k]
                block.samples[k] = scratch[k] * (1f - mix) + wet * mix
            }
            // After the sample is mixed, so the last one the cut holds still has a weight when turning off.
            mix = if (mix < target) minOf(target, mix + step) else maxOf(target, mix - step)
        }
        fed += frames
        remember(frames)
        if (!enabled && mix == 0f) {
            cut = null
            running = false
        }
    }

    /** Keeps the last [StemCut.LATENCY] frames of the input, of which [frames] are now in [scratch]. */
    private fun remember(frames: Int) {
        val keep = tail.size
        val n = frames * 2
        if (n >= keep) {
            scratch.copyInto(tail, 0, n - keep, n)
        } else {
            tail.copyInto(tail, 0, n, keep)
            scratch.copyInto(tail, keep - n, 0, n)
        }
    }

    private fun glideLevels(frames: Int) {
        val blend = 1f - exp(-frames * 1000f / (sampleRate * LEVEL_GLIDE_MS))
        val wanted = levels
        for (s in smoothed.indices) {
            val goal = wanted.getOrElse(s) { 1f }
            val next = smoothed[s] + (goal - smoothed[s]) * blend
            smoothed[s] = if (abs(next - goal) < 0.002f) goal else next
        }
    }

    /** A new track has begun gaplessly on this sink. */
    fun onStreamBoundary() {
        pastBoundary = true
    }

    /** A seek or a skip: the audio starts again, and the service's current track is the one playing. */
    fun flush() {
        cut?.reset()
        tail.fill(0f)
        fed = 0
        pastBoundary = false
    }

    fun reset() {
        cut = null
        running = false
        sampleRate = 0
        channels = 0
        mix = 0f
        tail.fill(0f)
    }

    companion object {
        /** The least the crossfade between the input and the cut lasts when Karaoke goes on or off. */
        const val FADE_MS = 30

        /**
         * How long the crossfade lasts at [sampleRate]: never less than the cut's latency, so on turning off the
         * audio it still holds is all played out (as the input takes over) rather than lost.
         */
        fun fadeFrames(sampleRate: Int): Int = maxOf(FADE_MS * sampleRate / 1000, StemCut.LATENCY)

        /** The time a level takes to cover most of the way to a new setting. */
        private const val LEVEL_GLIDE_MS = 40f
    }
}
