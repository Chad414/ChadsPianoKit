package com.chad.pianokit

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class TunedNote(val midi: Int, val cents: Double) {
    val name get() = chromaticNames[pitchClass(midi)] + octave(midi)
}

internal fun tunedNote(frequency: Double, referenceA: Double): TunedNote {
    val exact = 69 + 12 * ln(frequency / referenceA) / ln(2.0)
    val midi = exact.roundToInt()
    return TunedNote(midi, (exact - midi) * 100)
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
        if (rms < 50) return null

        var cumulative = 0.0
        var previousNormalized = 1.0
        var left = 0.0
        var center = 0.0
        for (lag in 1..maxLag) {
            var sum = 0.0
            for (i in 0 until window) {
                val delta = (samples[i] - samples[i + lag]).toDouble()
                sum += delta * delta
            }
            cumulative += sum
            val normalized = if (cumulative > 0) sum * lag / cumulative else 1.0
            if (lag > minLag && previousNormalized < 0.15 && normalized >= previousNormalized) {
                val right = sum
                val denom = left - 2 * center + right
                val offset = if (abs(denom) > 1e-9) (0.5 * (left - right) / denom).coerceIn(-0.5, 0.5) else 0.0
                return sampleRate / (lag - 1 + offset)
            }
            previousNormalized = normalized
            left = center
            center = sum
        }
        return null
    }
}
