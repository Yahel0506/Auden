package com.music.bitchord.playback

import androidx.media3.common.C
import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.karaoke.StemCut
import com.music.bitchord.playback.karaoke.StemSeparator
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class KaraokeProcessorTest {
    private val rate = 48_000

    /** Every stem all the way out; anything but all-1 levels makes the cut ask for shares. */
    private fun silenced() = FloatArray(StemSeparator.STEMS) { 0f }

    private fun block(frames: Int, from: Int) = AudioBlock(channelCount = 2, capacityFrames = frames).apply {
        reset(frames)
        for (i in 0 until frames * 2) samples[i] = sin((from * 2 + i) * 0.01).toFloat()
    }

    /** Feeds [blocks] blocks of [frames], track time following on from [startUs]; returns all output. */
    private fun KaraokeProcessor.feed(blocks: Int, frames: Int = 1_000, startUs: Long = 0, firstFrame: Int = 0): FloatArray {
        val out = FloatArray(blocks * frames * 2)
        for (b in 0 until blocks) {
            val block = block(frames, firstFrame + b * frames)
            blockTrackUs = startUs + b * frames * 1_000_000L / rate
            process(block)
            block.samples.copyInto(out, b * frames * 2, 0, frames * 2)
        }
        return out
    }

    private val fadeFrames = KaraokeProcessor.fadeFrames(rate)

    /** The largest step between neighbouring samples of one channel, which a splice or a silence would blow up. */
    private fun maxStep(out: FloatArray, from: Int = 0, to: Int = out.size): Float {
        var worst = 0f
        for (i in from + 2 until to) worst = maxOf(worst, kotlin.math.abs(out[i] - out[i - 2]))
        return worst
    }

    private fun input(blocks: Int, frames: Int = 1_000) =
        FloatArray(blocks * frames * 2) { sin(it * 0.01).toFloat() }

    @Test
    fun `off leaves the audio alone and adds no latency`() {
        val karaoke = KaraokeProcessor().apply { configure(rate, 2) }
        assertArrayEquals(input(3), karaoke.feed(3), 0f)
        assertEquals(0L, karaoke.latencyUs)
    }

    @Test
    fun `on without masks is the input exactly, a fixed latency later`() {
        val karaoke = KaraokeProcessor().apply { configure(rate, 2); enabled = true; levels = silenced() }
        val out = karaoke.feed(20)
        val expected = input(20)
        for (i in maxOf(fadeFrames, StemCut.LATENCY) * 2 until out.size) assertEquals(expected[i - StemCut.LATENCY * 2], out[i], 0f)
        assertEquals(StemCut.LATENCY * 1_000_000L / rate, karaoke.latencyUs)
    }

    @Test
    fun `asks the current track's masks by track sample`() {
        val asked = mutableListOf<Long>()
        val karaoke = KaraokeProcessor().apply {
            configure(rate, 2)
            enabled = true
            levels = silenced()
            setSources(current = { sample, sampleRate, _, _ -> asked += sample; assertEquals(rate, sampleRate); false }, upcoming = null)
        }
        karaoke.feed(10, startUs = 2_000_000)
        assertTrue(asked.isNotEmpty())
        // The first frame is centred half a window before the first full hop's end.
        assertEquals(2L * rate + StemCut.HOP - StemCut.FFT / 2, asked.first())
    }

    @Test
    fun `moves to the next track's masks at a gapless boundary, and back on the service's word`() {
        var current = 0
        var upcoming = 0
        val karaoke = KaraokeProcessor().apply {
            configure(rate, 2)
            enabled = true
            levels = silenced()
            setSources(current = { _, _, _, _ -> current++; false }, upcoming = { _, _, _, _ -> upcoming++; false })
        }
        karaoke.feed(10)
        karaoke.onStreamBoundary()
        val before = current
        karaoke.feed(10)
        assertEquals(before, current)
        assertTrue(upcoming > 0)
    }

    @Test
    fun `stems turned all the way down silence the audio, and mono is left alone`() {
        val karaoke = KaraokeProcessor().apply {
            configure(rate, 2)
            enabled = true
            levels = silenced()
            setSources(current = { _, _, _, into -> into.fill(1f); true }, upcoming = null)
        }
        val out = karaoke.feed(40)
        val tail = out.copyOfRange(out.size / 2, out.size)
        assertTrue(tail.maxOf { kotlin.math.abs(it) } < 1e-4f)

        val mono = KaraokeProcessor().apply { configure(rate, 1); enabled = true }
        val block = AudioBlock(channelCount = 1, capacityFrames = 100).apply { reset(100); samples.fill(0.5f) }
        mono.process(block)
        assertTrue(block.samples.take(100).all { it == 0.5f })
        assertEquals(0L, mono.latencyUs)
    }

    @Test
    fun `masks falling behind the playhead leave the input playing, with no click, until they catch up`() {
        // Silences where ready; the stretch [behind] has no masks yet, as if separation had fallen behind.
        val behind = 20_000L until 40_000L
        val karaoke = KaraokeProcessor().apply {
            configure(rate, 2)
            enabled = true
            levels = silenced()
            setSources(current = { sample, _, _, into -> (sample !in behind).also { if (it) into.fill(1f) } }, upcoming = null)
        }
        val out = karaoke.feed(80)
        val delay = StemCut.LATENCY * 2
        // Well inside the stretch with no masks: the input itself, a latency later, never silence.
        val expected = input(80)
        for (i in 26_000 * 2 until 34_000 * 2) assertEquals(expected[i - delay], out[i], 1e-4f)
        // Silenced before and after it, and the way in and out are smooth (a sine of 0.01 rad moves < 0.02 a sample).
        assertTrue(out.copyOfRange(14_000 * 2, 18_000 * 2).maxOf { kotlin.math.abs(it) } < 1e-3f)
        assertTrue(out.copyOfRange(60_000 * 2, 78_000 * 2).maxOf { kotlin.math.abs(it) } < 1e-3f)
        assertTrue("click: ${maxStep(out, fadeFrames * 2)}", maxStep(out, fadeFrames * 2) < 0.05f)
    }

    @Test
    fun `turning on fades in from the input, with no silence at the start`() {
        val karaoke = KaraokeProcessor().apply { configure(rate, 2) }
        val before = karaoke.feed(10)
        karaoke.enabled = true
        val out = karaoke.feed(20, firstFrame = 10_000)
        // Neighbouring samples of a 0.01 rad/sample sine never differ by much; a jump to silence would be ~1.
        assertTrue(maxStep(out) < 0.05f)
        assertTrue(kotlin.math.abs(out[0] - before[before.size - 2]) < 0.1f)
    }

    @Test
    fun `turning off fades back to the input and then adds no delay`() {
        val karaoke = KaraokeProcessor().apply { configure(rate, 2); enabled = true }
        karaoke.feed(20)
        karaoke.enabled = false
        val fading = karaoke.feed(1, firstFrame = 20_000)
        assertTrue(maxStep(fading) < 0.05f)
        // Still draining: the fade outlasts what the cut holds, so none of it is lost.
        karaoke.feed(3, firstFrame = 21_000)
        assertTrue(4_000 < fadeFrames && karaoke.latencyUs > 0)
        karaoke.feed(2, firstFrame = 24_000)
        val block = block(1_000, 26_000)
        val copy = block.samples.copyOf()
        karaoke.blockTrackUs = C.TIME_UNSET
        karaoke.process(block)
        assertArrayEquals(copy, block.samples, 0f)
        assertEquals(0L, karaoke.latencyUs)
        assertFalse(karaoke.running)
    }

    @Test
    fun `the last sample the cut holds is still output when turning off`() {
        val karaoke = KaraokeProcessor().apply { configure(rate, 2); enabled = true }
        karaoke.feed(20)
        karaoke.enabled = false
        val frames = fadeFrames
        val out = karaoke.feed(1, frames = frames, firstFrame = 20_000)
        val last = frames - 1
        val weight = 1f / frames
        val dry = sin(((20_000 + last) * 2).toDouble() * 0.01).toFloat()
        val held = sin(((20_000 + last - StemCut.LATENCY) * 2).toDouble() * 0.01).toFloat()
        assertEquals(dry * (1f - weight) + held * weight, out[last * 2], 1e-4f)
        assertTrue(kotlin.math.abs(out[last * 2] - dry) > 1e-6f)
    }

    @Test
    fun `a slider jump is smoothed instead of stepping`() {
        val karaoke = KaraokeProcessor().apply {
            configure(rate, 2)
            enabled = true
            setSources(current = { _, _, _, into -> into.fill(1f); true }, upcoming = null)
        }
        karaoke.feed(20)
        karaoke.levels = silenced()
        val out = karaoke.feed(1, frames = 200, firstFrame = 20_000)
        // 200 frames = 4 ms into the glide: nowhere near silent yet.
        assertTrue(out.maxOf { kotlin.math.abs(it) } > 0.5f)
        val settled = karaoke.feed(60, firstFrame = 20_200)
        assertTrue(settled.copyOfRange(settled.size - 2_000, settled.size).maxOf { kotlin.math.abs(it) } < 1e-3f)
    }
}
