package com.chad.pianokit

import android.content.Context

internal data class ReadingScore(
    val attempts: Int = 0,
    val correct: Int = 0,
    val streak: Int = 0,
    val totalMillis: Long = 0,
) {
    fun answer(right: Boolean, elapsed: Long) = ReadingScore(
        attempts + 1, correct + if (right) 1 else 0, if (right) streak + 1 else 0, totalMillis + elapsed,
    )
}

internal data class ReadingBest(val attempts: Int, val correct: Int, val streak: Int)

internal class ReadingProgress(context: Context) {
    private val prefs = context.getSharedPreferences("sight_reading", Context.MODE_PRIVATE)

    var level: ReadingLevel
        get() = ReadingLevel.entries.find { it.name == prefs.getString("level", null) } ?: ReadingLevel.TrebleStart
        set(value) { prefs.edit().putString("level", value.name).apply() }

    fun best(level: ReadingLevel) = ReadingBest(
        prefs.getInt("${level.name}_attempts", 0),
        prefs.getInt("${level.name}_correct", 0),
        prefs.getInt("${level.name}_streak", 0),
    )

    fun misses(): Map<Int, Int> = (0..127).mapNotNull { pitch ->
        prefs.getInt("miss_$pitch", 0).takeIf { it > 0 }?.let { pitch to it }
    }.toMap()

    fun history() = ReadingHistory(level, ReadingLevel.entries.associateWith(::best), misses())

    fun restore(history: ReadingHistory) {
        val editor = prefs.edit().clear().putString("level", history.level.name)
        history.best.forEach { (level, score) ->
            editor.putInt("${level.name}_attempts", score.attempts)
                .putInt("${level.name}_correct", score.correct)
                .putInt("${level.name}_streak", score.streak)
        }
        history.misses.forEach { (pitch, count) -> editor.putInt("miss_$pitch", count) }
        editor.apply()
    }

    fun record(level: ReadingLevel, right: Boolean, streak: Int, missed: Set<Int>): ReadingBest {
        val best = best(level)
        val next = ReadingBest(best.attempts + 1, best.correct + if (right) 1 else 0, maxOf(best.streak, streak))
        val editor = prefs.edit()
            .putInt("${level.name}_attempts", next.attempts)
            .putInt("${level.name}_correct", next.correct)
            .putInt("${level.name}_streak", next.streak)
        missed.forEach { pitch -> editor.putInt("miss_$pitch", (prefs.getInt("miss_$pitch", 0) + 1).coerceAtMost(12)) }
        editor.apply()
        return next
    }
}
