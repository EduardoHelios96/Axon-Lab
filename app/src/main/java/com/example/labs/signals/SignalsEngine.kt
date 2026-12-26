package com.example.labs.signals

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure Kotlin JVM Fourier DFT, Nyquist-Shannon & Aliasing Engine (0 android.*, 0 org.json.*).
 * Supports arbitrary N in [8, 128] (including non-power-of-two).
 * Strictly isolated from Global AXON cognitive EMA%.
 */
data class DftSpectrum(
    val n: Int,
    val sampleRateHz: Double,
    val real: DoubleArray,
    val imag: DoubleArray,
    val singleSidedFreqHz: DoubleArray,
    val singleSidedMag: DoubleArray,
    val singleSidedPhaseRad: DoubleArray,
    val binResolutionHz: Double,
    val timeEnergy: Double,
    val freqEnergyScaled: Double
) {
    val parsevalError: Double get() = abs(timeEnergy - freqEnergyScaled)
}

enum class SignalsQuestionKind {
    ALIAS_OCCURS,
    ALIAS_FREQ,
    NYQUIST_PARSEVAL
}

data class SignalsExamQuestion(
    val id: String,
    val conceptTag: String,
    val kind: SignalsQuestionKind,
    val replaySeed: Long,
    val promptEs: String,
    val promptEn: String,
    val optionsEs: List<String>,
    val optionsEn: List<String>,
    val correctOptionIndex: Int,
    val derivationEs: String,
    val derivationEn: String
) {
    fun prompt(isSpanish: Boolean): String = if (isSpanish) promptEs else promptEn
    fun options(isSpanish: Boolean): List<String> = if (isSpanish) optionsEs else optionsEn
    fun derivation(isSpanish: Boolean): String = if (isSpanish) derivationEs else derivationEn
}

object SignalsEngine {

    const val MIN_N: Int = 8
    const val MAX_N: Int = 128
    const val EPSILON: Double = 1e-9

    fun nyquistRate(fMaxHz: Double): Double = 2.0 * abs(fMaxHz)

    /** Strict Nyquist-Shannon sampling condition: fs > 2 * fMax (exact equality still aliases sin to 0). */
    fun isAliasing(freqHz: Double, sampleRateHz: Double): Boolean {
        if (sampleRateHz <= 0.0 || !sampleRateHz.isFinite() || !freqHz.isFinite()) return true
        return abs(freqHz) >= sampleRateHz / 2.0 - EPSILON
    }

    /** Exact folded alias frequency in [0, fs/2]: |f - fs * round(f / fs)|. */
    fun aliasFrequency(freqHz: Double, sampleRateHz: Double): Double {
        if (sampleRateHz <= 0.0 || !sampleRateHz.isFinite() || !freqHz.isFinite()) return 0.0
        val f = abs(freqHz)
        val k = (f / sampleRateHz).roundToLong().toDouble()
        return abs(f - sampleRateHz * k).coerceIn(0.0, sampleRateHz / 2.0)
    }

    fun hannWindow(n: Int): DoubleArray {
        val len = n.coerceIn(MIN_N, MAX_N)
        val denom = (len - 1).coerceAtLeast(1).toDouble()
        return DoubleArray(len) { i ->
            0.5 * (1.0 - cos(2.0 * PI * i / denom))
        }
    }

    fun sampleDualTone(
        f1Hz: Double,
        a1: Double,
        f2Hz: Double,
        a2: Double,
        sampleRateHz: Double,
        n: Int,
        applyHann: Boolean = false
    ): DoubleArray {
        val len = n.coerceIn(MIN_N, MAX_N)
        val fs = sampleRateHz.coerceAtLeast(1.0)
        val win = if (applyHann) hannWindow(len) else null
        return DoubleArray(len) { idx ->
            val t = idx.toDouble() / fs
            val raw = a1 * sin(2.0 * PI * f1Hz * t) + a2 * sin(2.0 * PI * f2Hz * t)
            if (win != null) raw * win[idx] else raw
        }
    }

    fun computeDft(samples: DoubleArray, sampleRateHz: Double): DftSpectrum {
        val n = samples.size.coerceAtLeast(1)
        val fs = sampleRateHz.coerceAtLeast(1e-6)
        val real = DoubleArray(n)
        val imag = DoubleArray(n)
        val twoPiOverN = 2.0 * PI / n.toDouble()

        var timeEnergy = 0.0
        for (idx in 0 until n) {
            val v = samples[idx]
            timeEnergy += v * v
        }

        var freqPowerSum = 0.0
        for (k in 0 until n) {
            var re = 0.0
            var im = 0.0
            for (idx in 0 until n) {
                val angle = twoPiOverN * k * idx
                val v = samples[idx]
                re += v * cos(angle)
                im -= v * sin(angle)
            }
            real[k] = re
            imag[k] = im
            freqPowerSum += re * re + im * im
        }

        val halfBins = n / 2 + 1
        val df = fs / n.toDouble()
        val freqs = DoubleArray(halfBins)
        val mags = DoubleArray(halfBins)
        val phases = DoubleArray(halfBins)
        val isEven = (n % 2 == 0)

        for (k in 0 until halfBins) {
            freqs[k] = k * df
            val rawMag = sqrt(real[k] * real[k] + imag[k] * imag[k])
            val scale = when {
                k == 0 -> 1.0 / n.toDouble()
                isEven && k == n / 2 -> 1.0 / n.toDouble()
                else -> 2.0 / n.toDouble()
            }
            mags[k] = rawMag * scale
            phases[k] = atan2(imag[k], real[k])
        }

        return DftSpectrum(
            n = n,
            sampleRateHz = fs,
            real = real,
            imag = imag,
            singleSidedFreqHz = freqs,
            singleSidedMag = mags,
            singleSidedPhaseRad = phases,
            binResolutionHz = df,
            timeEnergy = timeEnergy,
            freqEnergyScaled = freqPowerSum / n.toDouble()
        )
    }

    fun idftReal(real: DoubleArray, imag: DoubleArray): DoubleArray {
        val n = real.size.coerceAtLeast(1)
        val out = DoubleArray(n)
        val twoPiOverN = 2.0 * PI / n.toDouble()
        for (idx in 0 until n) {
            var sum = 0.0
            for (k in 0 until n) {
                val angle = twoPiOverN * k * idx
                sum += real[k] * cos(angle) - imag[k] * sin(angle)
            }
            out[idx] = sum / n.toDouble()
        }
        return out
    }

    fun maxReconstructionError(original: DoubleArray, reconstructed: DoubleArray): Double {
        val count = minOf(original.size, reconstructed.size)
        var maxErr = 0.0
        for (i in 0 until count) {
            val e = abs(original[i] - reconstructed[i])
            if (e > maxErr) maxErr = e
        }
        return maxErr
    }

    fun generateExamQuestion(seed: Long, index: Int): SignalsExamQuestion {
        val rng = Random(seed + index * 131L)
        return when (index % 3) {
            0 -> {
                val fsChoices = listOf(40, 60, 80, 100)
                val fs = fsChoices[rng.nextInt(fsChoices.size)]
                val f = when (rng.nextInt(3)) {
                    0 -> (fs * 0.30).toInt()
                    1 -> fs / 2 // exact Nyquist blind spot!
                    else -> (fs * 0.75).toInt()
                }
                val alias = isAliasing(f.toDouble(), fs.toDouble())
                val fAlias = aliasFrequency(f.toDouble(), fs.toDouble())
                SignalsExamQuestion(
                    id = "sig_nyq_${seed}_$index",
                    conceptTag = "signals_nyquist_strict",
                    kind = SignalsQuestionKind.ALIAS_OCCURS,
                    replaySeed = seed,
                    promptEs = "Una onda sin(2π·${f}t) se muestrea a fₛ = $fs Hz. ¿Ocurre aliasing o pérdida por Nyquist?",
                    promptEn = "A wave sin(2π·${f}t) is sampled at fₛ = $fs Hz. Does aliasing / Nyquist loss occur?",
                    optionsEs = listOf("Sí (fₛ no cumple fₛ > 2f)", "No (reconstrucción exacta)"),
                    optionsEn = listOf("Yes (fails strict fₛ > 2f)", "No (exact reconstruction)"),
                    correctOptionIndex = if (alias) 0 else 1,
                    derivationEs = "Nyquist estricto exige fₛ > ${2 * f} Hz. Con fₛ=$fs Hz, f_alias=${fmt1(fAlias)} Hz.",
                    derivationEn = "Strict Nyquist requires fₛ > ${2 * f} Hz. At fₛ=$fs Hz, f_alias=${fmt1(fAlias)} Hz."
                )
            }
            1 -> {
                val fs = listOf(100, 120, 160)[rng.nextInt(3)]
                val mult = listOf(0.7, 0.8, 1.3, 1.8)[rng.nextInt(4)]
                val f = (fs * mult).toInt()
                val fAlias = aliasFrequency(f.toDouble(), fs.toDouble()).toInt()
                val distractors = listOf(
                    (fAlias + 15).coerceAtMost(fs / 2),
                    (abs(f - fs / 2)).coerceIn(0, fs / 2),
                    (f % fs).coerceIn(0, fs)
                ).filter { it != fAlias }.distinct().take(3).toMutableList()
                var pad = 5
                while (distractors.size < 3) {
                    val cand = (fAlias + pad) % (fs / 2 + 1)
                    if (cand != fAlias && cand !in distractors) distractors.add(cand)
                    pad += 7
                }
                val opts = (listOf(fAlias) + distractors).shuffled(rng)
                SignalsExamQuestion(
                    id = "sig_fold_${seed}_$index",
                    conceptTag = "signals_alias_fold",
                    kind = SignalsQuestionKind.ALIAS_FREQ,
                    replaySeed = seed,
                    promptEs = "¿A qué frecuencia aparente f_alias se pliega f = $f Hz cuando fₛ = $fs Hz?",
                    promptEn = "What apparent frequency f_alias does f = $f Hz fold to when fₛ = $fs Hz?",
                    optionsEs = opts.map { "$it Hz" },
                    optionsEn = opts.map { "$it Hz" },
                    correctOptionIndex = opts.indexOf(fAlias),
                    derivationEs = "f_alias = |f − fₛ·round(f/fₛ)| = |$f − $fs·${(f.toDouble() / fs).roundToLong()}| = $fAlias Hz.",
                    derivationEn = "f_alias = |f − fₛ·round(f/fₛ)| = |$f − $fs·${(f.toDouble() / fs).roundToLong()}| = $fAlias Hz."
                )
            }
            else -> {
                val n = listOf(16, 20, 32, 48, 64)[rng.nextInt(5)]
                val fs = listOf(80, 100, 128, 160)[rng.nextInt(4)]
                val df = fs.toDouble() / n.toDouble()
                val correctLabel = "${fmt2(df)} Hz"
                val opts = listOf(
                    correctLabel,
                    "${fmt2(df * 2.0)} Hz",
                    "${fmt2(df / 2.0)} Hz",
                    "${fmt2(fs.toDouble() / (n * 2))} Hz"
                ).shuffled(rng)
                SignalsExamQuestion(
                    id = "sig_df_${seed}_$index",
                    conceptTag = "signals_dft_resolution",
                    kind = SignalsQuestionKind.NYQUIST_PARSEVAL,
                    replaySeed = seed,
                    promptEs = "DFT con fₛ = $fs Hz y N = $n muestras. ¿Cuál es la resolución de bin Δf?",
                    promptEn = "DFT with fₛ = $fs Hz and N = $n samples. What is the bin resolution Δf?",
                    optionsEs = opts,
                    optionsEn = opts,
                    correctOptionIndex = opts.indexOf(correctLabel),
                    derivationEs = "Δf = fₛ / N = $fs / $n = $correctLabel. Parseval conserva energía con factor 1/N.",
                    derivationEn = "Δf = fₛ / N = $fs / $n = $correctLabel. Parseval preserves energy via factor 1/N."
                )
            }
        }
    }

    fun generateExamSet(seed: Long, count: Int = 5): List<SignalsExamQuestion> =
        List(count.coerceAtLeast(1)) { idx -> generateExamQuestion(seed, idx) }

    private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
}
