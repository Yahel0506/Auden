package com.music.bitchord.playback.karaoke

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.music.bitchord.playback.smart.AnalysisLog
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Karaoke's stem separator: SCNet (MIT, github.com/starrytong/SCNet), as exported by
 * demixr/scnet-executorch v0.1.2, splitting a 7.8 s segment into drums, bass, other and
 * vocals.
 *
 * The export keeps the STFT and its normalisation outside the model; this does them as the
 * official SCNet does: a rectangular-window, `normalized` STFT of [FFT] every [HOP], centred
 * (reflect-padded), the right edge padded to an odd number of hops, and the whole spectrum
 * shifted and scaled by its mean and standard deviation. The model returns each stem's
 * complex spectrum on the same frames.
 *
 * What Karaoke keeps of that is each stem's share of every bin's power ([Stems]), on the
 * frame grid the cut reads by (frame `f` centred on sample `f * HOP` at [RATE]): the cut then
 * turns each bin to the sliders' levels weighted by those shares, so with every slider at
 * 100% the song plays as it is.
 */
class StemSeparator(
    /** Where the model lives, resolved when a session is first needed. */
    private val modelPath: () -> String,
    private val threads: Int,
    /** Try the XNNPACK execution provider (falls back to the CPU one); off unless measured faster. */
    private val xnnpack: () -> Boolean = { false },
) {
    /**
     * Each stem's share of every bin, 0 none of it to 255 all of it, `[stem][channel][bin][frame]`
     * over the segment's real frames.
     */
    class Stems(val values: ByteArray, val frames: Int) {
        fun share(stem: Int, channel: Int, bin: Int, frame: Int): Int =
            values[((stem * CHANNELS + channel) * BINS + bin) * frames + frame].toInt() and 0xFF
    }

    /** The stems of one segment, and how long working them out took (for the device check). */
    class Result(val stems: Stems, val millis: Long)

    @Volatile private var session: OrtSession? = null
    private val lock = Any()

    private fun session(): OrtSession? {
        session?.let { return it }
        synchronized(lock) {
            session?.let { return it }
            return runCatching {
                val path = File(modelPath()).absolutePath
                // Same fallback as the Automix trackers, for the same reduced Android runtime.
                runCatching { open(path, OrtSession.SessionOptions.OptLevel.ALL_OPT) }
                    .recoverCatching {
                        AnalysisLog.warn("Stem model failed at ALL_OPT; retrying at BASIC_OPT", it)
                        open(path, OrtSession.SessionOptions.OptLevel.BASIC_OPT)
                    }
                    .getOrThrow()
                    .also { session = it }
            }.onFailure { AnalysisLog.warn("Stem model unavailable", it) }.getOrNull()
        }
    }

    private fun open(path: String, level: OrtSession.SessionOptions.OptLevel): OrtSession {
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(threads)
            val provider = if (xnnpack()) {
                runCatching { addXnnpack(mapOf("intra_op_num_threads" to threads.toString())) }
                    .fold({ "XNNPACK" }, { AnalysisLog.warn("XNNPACK unavailable; using the CPU provider", it); "CPU" })
            } else "CPU"
            AnalysisLog.warn("stem session: $provider, $threads threads, $level")
            setOptimizationLevel(level)
            // Without the arena a segment peaks at ~0.85 GB on a phone rather than ~1.6 GB,
            // for about a sixth more time.
            setCPUArenaAllocator(false)
            setMemoryPatternOptimization(false)
        }
        return OrtEnvironment.getEnvironment().createSession(path, options)
    }

    /** Lets the model go, with the memory it holds. The next [separate] opens it again. */
    fun close() {
        synchronized(lock) {
            runCatching { session?.close() }
            session = null
        }
    }

    /**
     * The stems of planar stereo at [RATE], at most [SEGMENT_SAMPLES] long (shorter is
     * zero-padded, as at a track's end), or null when the model can't run.
     */
    fun separate(left: FloatArray, right: FloatArray): Result? {
        require(left.size == right.size && left.size in 1..SEGMENT_SAMPLES)
        val active = session() ?: return null
        val started = System.currentTimeMillis()
        return runCatching {
            val count = 4 * BINS * FRAMES
            val spectrum = FloatArray(count)
            spectrumOf(left, 0, spectrum)
            spectrumOf(right, 1, spectrum)
            val (mean, std) = normalise(spectrum)
            val input = ByteBuffer.allocateDirect(count * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
            input.asFloatBuffer().put(spectrum)
            val preparedAt = System.currentTimeMillis()

            val shape = longArrayOf(1, 4, BINS.toLong(), FRAMES.toLong())
            OnnxTensor.createTensor(OrtEnvironment.getEnvironment(), input.asFloatBuffer(), shape).use { tensor ->
                active.run(mapOf(active.inputNames.first() to tensor)).use { outputs ->
                    val ranAt = System.currentTimeMillis()
                    val buffer = (outputs.get(0) as OnnxTensor).floatBuffer
                    val out = FloatArray(buffer.remaining())
                    buffer.get(out)
                    val frames = (left.size - 1) / HOP + 1
                    val stems = sharesOf(out, mean, std, frames)
                    val done = System.currentTimeMillis()
                    Result(stems, done - started).also {
                        AnalysisLog.warn(
                            "stems ${left.size} samples in ${it.millis}ms " +
                                "(spectrum ${preparedAt - started}, run ${ranAt - preparedAt}, shares ${done - ranAt})",
                        )
                    }
                }
            }
        }.onFailure { AnalysisLog.warn("Stem separation failed", it) }.getOrNull()
    }

    /** One channel's STFT into input channels `2c` (real) and `2c + 1` (imaginary). */
    private fun spectrumOf(samples: FloatArray, channel: Int, into: FloatArray) {
        // The segment zero-padded to PADDED_SAMPLES, then reflect-padded by FFT / 2 each side.
        val half = FFT / 2
        val padded = FloatArray(PADDED_SAMPLES + FFT)
        fun at(i: Int) = if (i < samples.size) samples[i] else 0f
        for (i in 0 until PADDED_SAMPLES) padded[half + i] = at(i)
        for (i in 1..half) {
            padded[half - i] = at(i)
            padded[half + PADDED_SAMPLES - 1 + i] = at(PADDED_SAMPLES - 1 - i)
        }
        val re = FloatArray(FFT)
        val im = FloatArray(FFT)
        val norm = 1f / sqrt(FFT.toFloat())
        val realBase = (2 * channel) * BINS * FRAMES
        val imagBase = (2 * channel + 1) * BINS * FRAMES
        for (frame in 0 until FRAMES) {
            padded.copyInto(re, 0, frame * HOP, frame * HOP + FFT)
            im.fill(0f)
            KaraokeFft.transform(re, im, inverse = false)
            for (bin in 0 until BINS) {
                into[realBase + bin * FRAMES + frame] = re[bin] * norm
                into[imagBase + bin * FRAMES + frame] = im[bin] * norm
            }
        }
    }

    companion object {
        /** Shifts and scales [spectrum] in place by its mean and standard deviation; returns them. */
        internal fun normalise(spectrum: FloatArray): Pair<Float, Float> {
            val count = spectrum.size
            var sum = 0.0
            for (i in 0 until count) sum += spectrum[i]
            val mean = (sum / count).toFloat()
            var squares = 0.0
            for (i in 0 until count) {
                val d = spectrum[i] - mean
                squares += d * d
            }
            val std = sqrt(squares / (count - 1)).toFloat()
            val scale = 1f / (1e-5f + std)
            for (i in 0 until count) spectrum[i] = (spectrum[i] - mean) * scale
            return mean to std
        }

        /** Each stem's share of every bin's power, from the model's normalised stem spectra. */
        internal fun sharesOf(out: FloatArray, mean: Float, std: Float, frames: Int): Stems {
            val values = ByteArray(STEMS * CHANNELS * BINS * frames)
            val power = FloatArray(STEMS)
            for (channel in 0 until CHANNELS) {
                for (bin in 0 until BINS) {
                    for (frame in 0 until frames) {
                        var total = 0f
                        for (stem in 0 until STEMS) {
                            val re = out[((stem * 4 + 2 * channel) * BINS + bin) * FRAMES + frame] * std + mean
                            val im = out[((stem * 4 + 2 * channel + 1) * BINS + bin) * FRAMES + frame] * std + mean
                            power[stem] = re * re + im * im
                            total += power[stem]
                        }
                        for (stem in 0 until STEMS) {
                            val share = if (total > 0f) power[stem] / total else 0.25f
                            values[((stem * CHANNELS + channel) * BINS + bin) * frames + frame] =
                                (share * 255f).roundToInt().toByte()
                        }
                    }
                }
            }
            return Stems(values, frames)
        }

        /** The model's sample rate and the segment it was exported for (~7.8 s). */
        const val RATE = 44_100.0
        const val SEGMENT_SAMPLES = 343_980
        const val SEGMENT_SECONDS = SEGMENT_SAMPLES / RATE

        const val FFT = KaraokeFft.SIZE
        const val HOP = 1024
        const val BINS = FFT / 2 + 1
        const val CHANNELS = 2

        /** SCNet's own right padding: up to a whole number of hops, and an odd one. */
        private const val PADDED_SAMPLES = 345_088
        internal const val FRAMES = PADDED_SAMPLES / HOP + 1

        /** In the model's order. */
        const val STEMS = 4
        const val DRUMS = 0
        const val BASS = 1
        const val OTHER = 2
        const val VOCALS = 3
    }
}
