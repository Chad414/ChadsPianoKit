package com.chad.pianokit

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

internal data class PracticeDay(val millis: Long = 0, val notes: Int = 0)
internal data class PracticeSession(val startedAt: Instant, val millis: Long)
internal data class PracticeSummary(
    val today: PracticeDay,
    val week: List<Pair<LocalDate, PracticeDay>>,
    val streak: Int,
    val lastSession: PracticeSession?,
) {
    val weekMillis: Long get() = week.sumOf { it.second.millis }
}

internal fun practiceDuration(millis: Long): String {
    val seconds = millis / 1_000
    return when {
        seconds >= 3_600 -> "${seconds / 3_600} hr ${seconds % 3_600 / 60} min"
        seconds >= 60 -> "${seconds / 60} min ${seconds % 60} sec"
        millis in 1..999 -> "<1 sec"
        else -> "$seconds sec"
    }
}

internal class PracticeLog(
    initialDays: Map<LocalDate, PracticeDay> = emptyMap(),
    var lastSession: PracticeSession? = null,
) {
    private val days = initialDays.toMutableMap()
    private var lastEvent: Instant? = null

    fun dayTotals(): Map<LocalDate, PracticeDay> = days.toMap()

    fun record(at: Instant, pressed: Boolean, zone: ZoneId): Boolean {
        val previous = lastEvent
        val gap = previous?.let { Duration.between(it, at).toMillis() }
        if (previous != null && gap != null && gap in 0..30_000) {
            var start: Instant = previous
            while (start < at) {
                val date = start.atZone(zone).toLocalDate()
                val end = minOf(at, date.plusDays(1).atStartOfDay(zone).toInstant())
                val day = days[date] ?: PracticeDay()
                days[date] = day.copy(millis = day.millis + Duration.between(start, end).toMillis())
                start = end
            }
            lastSession = lastSession?.let { it.copy(millis = it.millis + gap) }
        } else if (pressed) {
            lastSession = PracticeSession(at, 0)
        } else {
            endSession()
            return false
        }

        if (pressed) {
            val date = at.atZone(zone).toLocalDate()
            val day = days[date] ?: PracticeDay()
            days[date] = day.copy(notes = day.notes + 1)
        }
        lastEvent = at
        return true
    }

    fun endSession() {
        lastEvent = null
    }

    fun summary(today: LocalDate): PracticeSummary {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val week = List(7) { monday.plusDays(it.toLong()) }.map { it to (days[it] ?: PracticeDay()) }
        val todayStats = days[today] ?: PracticeDay()
        var date = if (todayStats.millis >= 60_000) today else today.minusDays(1)
        var streak = 0
        while ((days[date]?.millis ?: 0) >= 60_000) {
            streak++
            date = date.minusDays(1)
        }
        return PracticeSummary(todayStats, week, streak, lastSession)
    }
}
