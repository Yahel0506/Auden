package com.music.bitchord.playback.karaoke

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/** The array-based normalisation and shares give exactly what the per-element FloatBuffer versions did. */
class StemSeparatorMathTest {
    private val bins = StemSeparator.BINS
    private val frames = StemSeparator.FRAMES

    private fun random(count: Int, seed: Int) = Random(seed).let { r -> FloatArray(count) { r.nextFloat() * 4f - 2f } }

    private fun directOf(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().also { it.put(values) }

    @Test fun normaliseMatchesTheBufferVersion() {
        val data = random(4 * bins * frames, 1)
        val spectrum = directOf(data)
        var sum = 0.0
        val count = 4 * bins * frames
        for (i in 0 until count) sum += spectrum.get(i)
        val mean = (sum / count).toFloat()
        var squares = 0.0
        for (i in 0 until count) { val d = spectrum.get(i) - mean; squares += d * d }
        val std = sqrt(squares / (count - 1)).toFloat()
        val scale = 1f / (1e-5f + std)
        for (i in 0 until count) spectrum.put(i, (spectrum.get(i) - mean) * scale)
        val expected = FloatArray(count) { spectrum.get(it) }

        val actual = data.copyOf()
        val (m, s) = StemSeparator.normalise(actual)
        assertEquals(mean, m)
        assertEquals(std, s)
        assertContentEquals(expected, actual)
    }

    @Test fun sharesMatchTheBufferVersion() {
        val data = random(16 * bins * frames, 2)
        val out = directOf(data)
        val mean = 0.1f
        val std = 1.7f
        val used = 100
        val values = ByteArray(4 * 2 * bins * used)
        val power = FloatArray(4)
        for (channel in 0 until 2) for (bin in 0 until bins) for (frame in 0 until used) {
            var total = 0f
            for (stem in 0 until 4) {
                val re = out.get(((stem * 4 + 2 * channel) * bins + bin) * frames + frame) * std + mean
                val im = out.get(((stem * 4 + 2 * channel + 1) * bins + bin) * frames + frame) * std + mean
                power[stem] = re * re + im * im
                total += power[stem]
            }
            for (stem in 0 until 4) {
                val share = if (total > 0f) power[stem] / total else 0.25f
                values[((stem * 2 + channel) * bins + bin) * used + frame] = (share * 255f).roundToInt().toByte()
            }
        }
        assertContentEquals(values, StemSeparator.sharesOf(data, mean, std, used).values)
    }
}
