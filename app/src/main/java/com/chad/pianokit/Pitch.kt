package com.chad.pianokit

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class TunedNote(val midi: Int, val cents: Double) {
    val name get() = chromaticNames[pitchClass(midi)] + octave(midi)
}

internal fun tunedNote(frequency: Double, referenceA: Double): TunedNote {
    val exact = 69 + centsBetween(frequency, referenceA) / 100
    val midi = exact.roundToInt()
    return TunedNote(midi, (exact - midi) * 100)
}

private fun centsBetween(frequency: Double, reference: Double) = 1200 * ln(frequency / reference) / ln(2.0)

internal data class PitchReading(
    val frequency: Double,
    val note: TunedNote,
    val reference: Double,
    val fading: Boolean = false,
)

internal class PitchStabilizer {
    private val recent = ArrayDeque<Double>()
    private var smoothedCents: Double? = null
    private var reading: PitchReading? = null
    private var misses = 0

    fun update(frequency: Double?, reference: Double): PitchReading? {
        if (frequency == null || !frequency.isFinite() || frequency <= 0) {
            misses++
            if (reading == null || misses >= 5) {
                recent.clear()
                smoothedCents = null
                reading = null
            } else if (misses >= 2) {
                reading = reading?.copy(fading = true)
            }
            return reading
        }

        misses = 0
        recent.addLast(centsBetween(frequency, 440.0))
        if (recent.size > 5) recent.removeFirst()
        if (recent.size < 3) return null
        val median = recent.sorted()[recent.size / 2]
        val previous = smoothedCents
        val cents = if (previous == null || abs(median - previous) > 100) median
            else previous + (median - previous) * 0.28
        smoothedCents = cents
        val hz = 440.0 * 2.0.pow(cents / 1200)
        val exact = 69 + (cents - centsBetween(reference, 440.0)) / 100
        val held = reading?.takeIf { it.reference == reference }?.note?.midi
        val midi = if (held != null && abs(exact - held) <= 0.60) held else exact.roundToInt()
        return PitchReading(hz, TunedNote(midi, (exact - midi) * 100), reference).also { reading = it }
    }
}

internal class YinDetector(private val sampleRate: Int, frameSize: Int) {
    private val window = frameSize / 2
    private val maxLag = minOf(window - 1, sampleRate / 24)
    private val minLag = maxOf(2, sampleRate / 4500)

    fun frequency(samples: ShortArray): Double? {
        if (samples.size < window + maxLag) return null
        val mean = (0 until window).sumOf { samples[it].toDouble() } / window
        val rms = sqrt((0 until window).sumOf {
            val value = samples[it] - mean
            value * value
        } / window)
        if (rms < 80) return null

        var cumulative = 0.0
        var previousNormalized = 1.0
        var left = 0.0
        var center = 0.0
        for (lag in 1..maxLag) {
            val sum = difference(samples, lag, stride = 2)
            cumulative += sum
            val normalized = if (cumulative > 0) sum * lag / cumulative else 1.0
            if (lag > minLag && previousNormalized < 0.12 && normalized >= previousNormalized) {
                val period = lag - 1
                val refined = if (period >= 80) refinePeriod(samples, period)
                    else period + peakOffset(left, center, sum)
                return sampleRate / refined
            }
            previousNormalized = normalized
            left = center
            center = sum
        }
        return null
    }

    private fun difference(samples: ShortArray, lag: Int, stride: Int): Double {
        var sum = 0.0
        for (i in 0 until window step stride) {
            val delta = (samples[i] - samples[i + lag]).toDouble()
            sum += delta * delta
        }
        return sum
    }

    private fun refinePeriod(samples: ShortArray, period: Int): Double {
        val radius = minOf(period / 16, samples.size - window - period)
        var sumX2 = 0.0
        var sumX4 = 0.0
        var sumY = 0.0
        var sumXY = 0.0
        var sumX2Y = 0.0
        for (offset in -radius..radius) {
            val x2 = offset.toDouble() * offset
            val y = difference(samples, period + offset, stride = 1)
            sumX2 += x2
            sumX4 += x2 * x2
            sumY += y
            sumXY += offset * y
            sumX2Y += x2 * y
        }
        val count = 2 * radius + 1
        val linear = sumXY / sumX2
        val quadratic = (sumX2Y - sumX2 * sumY / count) / (sumX4 - sumX2 * sumX2 / count)
        return if (quadratic > 0) period + (-linear / (2 * quadratic)).coerceIn(-radius.toDouble(), radius.toDouble())
            else period.toDouble()
    }

    private fun peakOffset(left: Double, center: Double, right: Double): Double {
        val curve = left - 2 * center + right
        return if (curve > 1e-9) (0.5 * (left - right) / curve).coerceIn(-0.5, 0.5) else 0.0
    }
}
