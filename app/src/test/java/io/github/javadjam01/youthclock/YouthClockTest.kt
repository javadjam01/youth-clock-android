package io.github.javadjam01.youthclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class YouthClockTest {
    private val utc = ZoneOffset.UTC

    private fun at(iso: String) = LocalDateTime.parse(iso).toInstant(utc)

    @Test
    fun inYouthMidpoint() {
        // Born 2000-01-01, youth 20 -> 30 (starts 2020-01-01, ends 2030-01-01).
        val config = YouthConfig(LocalDate.of(2000, 1, 1), startAge = 20, endAge = 30)
        val snap = YouthClock.snapshot(config, at("2025-01-01T00:00:00"), utc)

        assertEquals(YouthPhase.IN_YOUTH, snap.phase)
        assertEquals(5, snap.years)
        assertEquals(0, snap.daysOfYear)
        assertEquals(0, snap.hours)
        assertEquals(0, snap.minutes)
        assertEquals(0, snap.seconds)
        assertEquals(5, snap.widgetYears)
        assertEquals(0, snap.widgetDaysOfYear)
        assertTrue(snap.percentRemaining in 49.9..50.1)
    }

    @Test
    fun inYouthMatchesYearsAndDaysBreakdown() {
        // 2026-05-13 00:13:33 -> tomorrow 2026-05-14 to 2034-01-01 is 7y 232d, plus 23:46:27.
        val config = YouthConfig(LocalDate.of(1999, 1, 1), startAge = 18, endAge = 35)
        val snap = YouthClock.snapshot(config, at("2026-05-13T00:13:33"), utc)

        assertEquals(YouthPhase.IN_YOUTH, snap.phase)
        assertEquals(7, snap.years)
        assertEquals(232, snap.daysOfYear)
        assertEquals(23, snap.hours)
        assertEquals(46, snap.minutes)
        assertEquals(27, snap.seconds)
        assertEquals("7y 232d 23:46:27", YouthClock.formatInlineCountdown(snap.years, snap.daysOfYear, snap.hours, snap.minutes, snap.seconds))
        assertEquals(7, snap.widgetYears)
        assertEquals(233, snap.widgetDaysOfYear)
    }

    @Test
    fun inYouthWithTimeRemainingToday() {
        val config = YouthConfig(LocalDate.of(2000, 1, 1), startAge = 20, endAge = 30)
        val snap = YouthClock.snapshot(config, at("2029-12-31T23:59:55"), utc)

        assertEquals(YouthPhase.IN_YOUTH, snap.phase)
        assertEquals(0, snap.years)
        assertEquals(0, snap.daysOfYear)
        assertEquals(0, snap.hours)
        assertEquals(0, snap.minutes)
        assertEquals(5, snap.seconds)
        // Widget is date-only, so the day before endDate shows 1d left.
        assertEquals(1, snap.widgetDaysOfYear)
        assertEquals(1L, snap.totalDays)
    }

    @Test
    fun inYouthFractionalSecondDoesNotRoundDownEarly() {
        val config = YouthConfig(LocalDate.of(2000, 1, 1), startAge = 20, endAge = 30)
        val snap = YouthClock.snapshot(config, at("2029-12-31T23:59:59.800"), utc)

        assertEquals(0, snap.hours)
        assertEquals(0, snap.minutes)
        assertEquals(1, snap.seconds)
    }

    @Test
    fun beforeYouthCountsDownToStartAge() {
        val config = YouthConfig(LocalDate.of(2015, 6, 15), startAge = 18, endAge = 35)
        val snap = YouthClock.snapshot(config, at("2026-06-15T00:00:00"), utc)

        assertEquals(YouthPhase.BEFORE_YOUTH, snap.phase)
        assertEquals(7, snap.years)
        assertEquals(0, snap.daysOfYear)
        assertEquals(100.0, snap.percentRemaining, 0.0001)
    }

    @Test
    fun afterYouthClampsToZeroAndTracksElapsed() {
        val config = YouthConfig(LocalDate.of(1985, 3, 10), startAge = 18, endAge = 35)
        val snap = YouthClock.snapshot(config, at("2025-03-10T12:00:00"), utc)

        assertEquals(YouthPhase.AFTER_YOUTH, snap.phase)
        assertEquals(0, snap.years)
        assertEquals(0, snap.daysOfYear)
        assertEquals(0, snap.hours)
        assertEquals(0.0, snap.percentRemaining, 0.0001)
        assertEquals(5, snap.widgetYears)
        assertEquals(0, snap.widgetDaysOfYear)
    }

    @Test
    fun leapDayBirthdayClampsCleanly() {
        val config = YouthConfig(LocalDate.of(2000, 2, 29), startAge = 18, endAge = 30)
        assertEquals(LocalDate.of(2018, 2, 28), config.startDate)
        assertEquals(LocalDate.of(2030, 2, 28), config.endDate)

        val snap = YouthClock.snapshot(config, at("2026-02-28T00:00:00"), utc)
        assertEquals(YouthPhase.IN_YOUTH, snap.phase)
        assertEquals(4, snap.years)
        assertEquals(0, snap.daysOfYear)
    }

    @Test
    fun widgetCountdownPairsYearsDaysWithMillisUntilMidnight() {
        val config = YouthConfig(LocalDate.of(1999, 1, 1), startAge = 18, endAge = 35)
        val wc = YouthClock.widgetCountdown(config, at("2026-05-13T00:13:33"), utc)
        assertEquals(7, wc.years)
        assertEquals(232, wc.daysOfYear)
        assertEquals(2789L, wc.totalDays)
        assertEquals((23L * 3600 + 46L * 60 + 27L) * 1000L, wc.millisUntilMidnight)

        // Exact midnight pairs 24:00:00 with tomorrow-based years/days to avoid a 1-day jump.
        val mc = YouthClock.widgetCountdown(config, at("2033-12-31T00:00:00"), utc)
        assertEquals(0, mc.years)
        assertEquals(0, mc.daysOfYear)
        assertEquals(0L, mc.totalDays)
        assertEquals(86_400_000L, mc.millisUntilMidnight)
    }

    @Test
    fun nextMidnightTriggerHasOneSecondBuffer() {
        val trigger = YouthClock.nextWidgetRefreshTriggerMillis(
            at("2026-12-24T23:59:30"),
            utc,
            includeUrgencyBoundaries = false,
        )
        assertEquals(at("2026-12-25T00:00:01").toEpochMilli(), trigger)
    }

    @Test
    fun isAfterYouthMatchesBoundary() {
        val config = YouthConfig(LocalDate.of(2000, 1, 1), startAge = 18, endAge = 30)
        assertTrue(!YouthClock.isAfterYouth(config, at("2029-12-31T23:59:59"), utc))
        assertTrue(YouthClock.isAfterYouth(config, at("2030-01-01T00:00:00"), utc))
    }

    @Test
    fun formattingHelpersMatchReferenceStyle() {
        assertEquals("7y 232d", YouthClock.formatYearsDays(7, 232))
        assertEquals("7y 0d", YouthClock.formatYearsDays(7, 0))
        assertEquals("45d", YouthClock.formatYearsDays(0, 45))
        assertEquals("0d", YouthClock.formatYearsDays(0, 0))
        assertEquals("398w 3d", YouthClock.formatWeeksDays(2789L))
        assertEquals("1w 0d", YouthClock.formatWeeksDays(7L))
        assertEquals("0w 5d", YouthClock.formatWeeksDays(5L))
        assertEquals("0w 0d", YouthClock.formatWeeksDays(0L))
        assertEquals("398w 3d", YouthClock.formatDatePart(7, 232, 2789L, useTotalWeeks = true))
        assertEquals("7y 232d", YouthClock.formatDatePart(7, 232, 2789L, useTotalWeeks = false))
        assertEquals("38.2%", YouthClock.formatPercent(38.24))
        assertEquals("100.0%", YouthClock.formatPercent(100.5))
        assertEquals("0.0%", YouthClock.formatPercent(-2.0))
    }

    @Test
    fun widgetLayoutScalesUpAndStacksWhenTall() {
        val row4x1 = WidgetLayoutSizer.compute(290f, 76f)
        val row5x1 = WidgetLayoutSizer.compute(365f, 76f)
        val tall4x2 = WidgetLayoutSizer.compute(290f, 160f)

        assertTrue(!row4x1.stacked)
        assertTrue(!row5x1.stacked)
        assertTrue(tall4x2.stacked)
        assertTrue(row5x1.chronoSp > row4x1.chronoSp)
        assertTrue(row5x1.batteryWidthDp > row4x1.batteryWidthDp)
        assertTrue(tall4x2.chronoSp > row5x1.chronoSp)
        assertTrue(tall4x2.batteryHeightDp > row5x1.batteryHeightDp)
    }

    @Test
    fun dayUrgencyBoundaries() {
        assertEquals(DayUrgency.NORMAL, YouthClock.dayUrgency(at("2026-12-25T00:00:00"), utc))
        assertEquals(DayUrgency.NORMAL, YouthClock.dayUrgency(at("2026-12-25T21:59:59"), utc))
        assertEquals(DayUrgency.AMBER, YouthClock.dayUrgency(at("2026-12-25T22:00:00"), utc))
        assertEquals(DayUrgency.AMBER, YouthClock.dayUrgency(at("2026-12-25T23:29:59"), utc))
        assertEquals(DayUrgency.CORAL, YouthClock.dayUrgency(at("2026-12-25T23:30:00"), utc))
        assertEquals(DayUrgency.CORAL, YouthClock.dayUrgency(at("2026-12-25T23:59:59"), utc))
    }

    @Test
    fun nextWidgetRefreshHitsAmberCoralAndMidnight() {
        assertEquals(
            at("2026-12-25T22:00:00").toEpochMilli(),
            YouthClock.nextWidgetRefreshTriggerMillis(at("2026-12-25T10:00:00"), utc),
        )
        assertEquals(
            at("2026-12-25T23:30:00").toEpochMilli(),
            YouthClock.nextWidgetRefreshTriggerMillis(at("2026-12-25T22:00:00"), utc),
        )
        assertEquals(
            at("2026-12-26T00:00:01").toEpochMilli(),
            YouthClock.nextWidgetRefreshTriggerMillis(at("2026-12-25T23:30:00"), utc),
        )
        assertEquals(
            at("2026-12-26T00:00:01").toEpochMilli(),
            YouthClock.nextWidgetRefreshTriggerMillis(
                at("2026-12-25T10:00:00"),
                utc,
                includeUrgencyBoundaries = false,
            ),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidRangeThrows() {
        YouthConfig(LocalDate.of(2000, 1, 1), startAge = 30, endAge = 30)
    }
}
