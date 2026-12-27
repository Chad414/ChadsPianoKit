package com.chad.pianokit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class PracticeLogTest {
    @Test fun weekPagingStopsAtOldestNonemptyWeekAndDoesNotPageWithOnlyCurrentData() {
        val today = LocalDate.parse("2026-12-23")
        val current = PracticeDay(1, 1)
        val older = PracticeDay(300_000, 8)
        val prior = today.minusDays(7)
        val noHistory = PracticeLog(mapOf(today to current, today.minusDays(100) to PracticeDay(0, 1))).summary(today)
        assertEquals(0, noHistory.oldestWeekOffset)
        assertEquals(current, noHistory.weekAt(10).toMap()[today])
        val history = PracticeLog(mapOf(today to current, prior to older)).summary(today)
        assertEquals(1, history.oldestWeekOffset)
        assertEquals(older, history.weekAt(100).toMap()[prior])
        assertEquals(current, history.weekAt(-1).toMap()[today])
    }

    @Test fun retentionKeepsTodayAnd1825PreviousDays() {
        val today = LocalDate.parse("2026-12-23")
        val oldest = today.minusDays(1825)
        val log = PracticeLog(mapOf(oldest to PracticeDay(1, 0), oldest.minusDays(1) to PracticeDay(1, 0)))
        log.prune(today)
        assertEquals(setOf(oldest), log.dayTotals().keys)
    }
    private val start = Instant.parse("2026-01-05T12:00:00Z")
    private val utc = ZoneOffset.UTC
    private val monday = LocalDate.parse("2026-01-05")

    @Test
    fun timesOnlyIntervalsWithinSessionAndCountsPresses() {
        val log = PracticeLog()
        log.record(start, true, utc)
        log.record(start.plusSeconds(30), false, utc)
        assertFalse(log.record(start.plusSeconds(61), false, utc))
        log.record(start.plusSeconds(65), true, utc)
        log.record(start.plusSeconds(70), true, utc)
        assertEquals(PracticeDay(35_000, 3), log.summary(monday).today)
        assertEquals(PracticeSession(start.plusSeconds(65), 5_000), log.lastSession)
    }

    @Test
    fun splitsTimeAndCountsPressOnTheirLocalDatesAcrossMidnight() {
        val zone = ZoneId.of("America/New_York")
        val log = PracticeLog()
        val beforeMidnight = Instant.parse("2026-01-05T04:59:55Z")
        log.record(beforeMidnight, true, zone)
        log.record(beforeMidnight.plusSeconds(12), true, zone)
        assertEquals(PracticeDay(5_000, 1), log.summary(monday.minusDays(1)).today)
        val summary = log.summary(monday)
        assertEquals(PracticeDay(7_000, 1), summary.today)
        assertEquals(7_000, summary.weekMillis)
        assertEquals(7, summary.week.size)
        assertEquals(PracticeSession(beforeMidnight, 12_000), log.lastSession)
    }

    @Test
    fun streakAllowsTodayToBeUnfinishedButDoesNotSkipEarlierDays() {
        val log = PracticeLog(
            mapOf(
                monday.minusDays(3) to PracticeDay(60_000),
                monday.minusDays(2) to PracticeDay(60_000),
                monday.minusDays(1) to PracticeDay(61_000),
                monday to PracticeDay(59_999),
            ),
        )
        assertEquals(3, log.summary(monday).streak)
        assertEquals(0, log.summary(monday.plusDays(1)).streak)
        log.record(start, true, utc)
        log.record(start.plusSeconds(1), false, utc)
        assertEquals(4, log.summary(monday).streak)
    }

    @Test
    fun reopeningPreservesTotalsButDoesNotBridgeTheGap() {
        val first = PracticeLog()
        first.record(start, true, utc)
        first.record(start.plusSeconds(5), false, utc)
        val reopened = PracticeLog(first.dayTotals(), first.lastSession)
        assertEquals(first.summary(monday), reopened.summary(monday))
        reopened.record(start.plusSeconds(10), true, utc)
        reopened.endSession()
        assertFalse(reopened.record(start.plusSeconds(11), false, utc))
        assertEquals(PracticeDay(5_000, 2), reopened.summary(monday).today)
        assertEquals(PracticeSession(start.plusSeconds(10), 0), reopened.lastSession)
    }
}
