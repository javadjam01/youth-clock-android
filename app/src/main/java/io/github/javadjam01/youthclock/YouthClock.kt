package io.github.javadjam01.youthclock

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class YouthPhase {
    BEFORE_YOUTH,
    IN_YOUTH,
    AFTER_YOUTH,
}

enum class DayUrgency {
    /** 00:00:00–21:59:59: calm default accent. */
    NORMAL,

    /** 22:00:00–23:29:59 (last 2 hours): soft warm amber. */
    AMBER,

    /** 23:30:00–23:59:59 (last 30 minutes): soft coral/red. */
    CORAL,
}

data class YouthConfig(
    val birthDate: LocalDate,
    val startAge: Int,
    val endAge: Int,
) {
    init {
        require(startAge in MIN_START_AGE..MAX_START_AGE) { "Start age out of range: $startAge" }
        require(endAge in MIN_END_AGE..MAX_END_AGE) { "End age out of range: $endAge" }
        require(endAge > startAge) { "End age must exceed start age" }
    }

    val startDate: LocalDate get() = birthDate.plusYears(startAge.toLong())
    val endDate: LocalDate get() = birthDate.plusYears(endAge.toLong())

    companion object {
        const val MIN_START_AGE = 0
        const val MAX_START_AGE = 99
        const val MIN_END_AGE = 1
        const val MAX_END_AGE = 120
        const val DEFAULT_START_AGE = 18
        const val DEFAULT_END_AGE = 35
    }
}

data class YouthSnapshot(
    val phase: YouthPhase,
    val years: Int,
    val daysOfYear: Int,
    val countdownDays: Long,
    val hours: Int,
    val minutes: Int,
    val seconds: Int,
    val widgetYears: Int,
    val widgetDaysOfYear: Int,
    val totalDays: Long,
    val percentRemaining: Double,
    val startDate: LocalDate,
    val endDate: LocalDate,
)

data class WidgetCountdown(
    val years: Int,
    val daysOfYear: Int,
    val totalDays: Long,
    val millisUntilMidnight: Long,
)

object YouthClock {
    @Volatile
    private var cachedLocale: Locale? = null

    @Volatile
    private var cachedDateFormatter: DateTimeFormatter? = null

    fun snapshot(
        config: YouthConfig,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): YouthSnapshot {
        val nowLocal = now.atZone(zone).toLocalDateTime().withNano(0)
        val today = nowLocal.toLocalDate()
        val startDate = config.startDate
        val endDate = config.endDate
        val startLocal = startDate.atStartOfDay()
        val endLocal = endDate.atStartOfDay()

        return when {
            nowLocal.isBefore(startLocal) -> {
                val b = calendarCountdown(nowLocal, startDate)
                val (wy, wd) = yearsAndDays(today, startDate)
                YouthSnapshot(
                    phase = YouthPhase.BEFORE_YOUTH,
                    years = b.years,
                    daysOfYear = b.daysOfYear,
                    countdownDays = b.totalDays,
                    hours = b.hours,
                    minutes = b.minutes,
                    seconds = b.seconds,
                    widgetYears = wy,
                    widgetDaysOfYear = wd,
                    totalDays = ChronoUnit.DAYS.between(today, startDate),
                    percentRemaining = 100.0,
                    startDate = startDate,
                    endDate = endDate,
                )
            }

            nowLocal.isBefore(endLocal) -> {
                val b = calendarCountdown(nowLocal, endDate)
                val (wy, wd) = yearsAndDays(today, endDate)
                val startInstant = startLocal.atZone(zone).toInstant()
                val endInstant = endLocal.atZone(zone).toInstant()
                val totalMs = Duration.between(startInstant, endInstant).toMillis()
                val remainingMs = Duration.between(now, endInstant).toMillis()
                val percent = if (totalMs > 0L) {
                    (remainingMs.toDouble() * 100.0 / totalMs.toDouble()).coerceIn(0.0, 100.0)
                } else {
                    0.0
                }
                YouthSnapshot(
                    phase = YouthPhase.IN_YOUTH,
                    years = b.years,
                    daysOfYear = b.daysOfYear,
                    countdownDays = b.totalDays,
                    hours = b.hours,
                    minutes = b.minutes,
                    seconds = b.seconds,
                    widgetYears = wy,
                    widgetDaysOfYear = wd,
                    totalDays = ChronoUnit.DAYS.between(today, endDate),
                    percentRemaining = percent,
                    startDate = startDate,
                    endDate = endDate,
                )
            }

            else -> {
                val (ey, ed) = yearsAndDays(endDate, today)
                YouthSnapshot(
                    phase = YouthPhase.AFTER_YOUTH,
                    years = 0,
                    daysOfYear = 0,
                    countdownDays = 0L,
                    hours = 0,
                    minutes = 0,
                    seconds = 0,
                    widgetYears = ey,
                    widgetDaysOfYear = ed,
                    totalDays = ChronoUnit.DAYS.between(endDate, today),
                    percentRemaining = 0.0,
                    startDate = startDate,
                    endDate = endDate,
                )
            }
        }
    }

    /**
     * Date+time countdown specifically for the widget's TextView (years/days or total weeks)
     * paired with a native Chronometer counting down to the next local midnight (0..24h).
     */
    fun widgetCountdown(
        config: YouthConfig,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): WidgetCountdown {
        val nowLocal = now.atZone(zone).toLocalDateTime().withNano(0)
        val today = nowLocal.toLocalDate()
        val targetDate = when {
            nowLocal.isBefore(config.startDate.atStartOfDay()) -> config.startDate
            nowLocal.isBefore(config.endDate.atStartOfDay()) -> config.endDate
            else -> return WidgetCountdown(0, 0, 0L, 0L)
        }
        val tomorrow = today.plusDays(1)
        val (years, days) = yearsAndDays(tomorrow, targetDate)
        val totalDays = ChronoUnit.DAYS.between(tomorrow, targetDate).coerceAtLeast(0L)
        val untilMidnightMs = Duration.between(
            nowLocal.atZone(zone).toInstant(),
            tomorrow.atStartOfDay(zone).toInstant(),
        ).toMillis().coerceAtLeast(0L)
        return WidgetCountdown(years, days, totalDays, untilMidnightMs)
    }

    /**
     * Classifies how close the current day is to ending based on remaining wall-clock
     * time until local midnight (last 2h = AMBER, last 30m = CORAL).
     */
    fun dayUrgency(now: Instant, zone: ZoneId = ZoneId.systemDefault()): DayUrgency {
        val nowLocal = now.atZone(zone).toLocalDateTime().withNano(0)
        val tomorrowStart = nowLocal.toLocalDate().plusDays(1).atStartOfDay()
        val secondsLeft = Duration.between(
            nowLocal.atZone(zone).toInstant(),
            tomorrowStart.atZone(zone).toInstant(),
        ).seconds
        return when {
            secondsLeft <= CORAL_THRESHOLD_SECONDS -> DayUrgency.CORAL
            secondsLeft <= AMBER_THRESHOLD_SECONDS -> DayUrgency.AMBER
            else -> DayUrgency.NORMAL
        }
    }

    /** Fast phase check for alarm scheduling without computing full breakdown. */
    fun isAfterYouth(
        config: YouthConfig,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean = !now.atZone(zone).toLocalDateTime().isBefore(config.endDate.atStartOfDay())

    /**
     * Next local RTC trigger for the widget: 22:00 (amber), 23:30 (coral), or
     * next day 00:00:01 (rollover back to calm accent).
     */
    fun nextWidgetRefreshTriggerMillis(
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
        includeUrgencyBoundaries: Boolean = true,
    ): Long {
        val today = now.atZone(zone).toLocalDate()
        val midnightTomorrow = today.plusDays(1).atTime(0, 0, 1).atZone(zone).toInstant()
        if (!includeUrgencyBoundaries) return midnightTomorrow.toEpochMilli()

        val tAmber = today.atTime(22, 0).atZone(zone).toInstant()
        if (tAmber.isAfter(now)) return tAmber.toEpochMilli()
        val tCoral = today.atTime(23, 30).atZone(zone).toInstant()
        if (tCoral.isAfter(now)) return tCoral.toEpochMilli()
        return midnightTomorrow.toEpochMilli()
    }

    private const val AMBER_THRESHOLD_SECONDS = 2L * 3600L
    private const val CORAL_THRESHOLD_SECONDS = 30L * 60L

    fun formatYearsDays(years: Int, daysOfYear: Int): String =
        if (years > 0) "${years}y ${daysOfYear}d" else "${daysOfYear}d"

    fun formatWeeksDays(totalDays: Long): String {
        val safe = totalDays.coerceAtLeast(0L)
        val weeks = safe / 7L
        val days = safe % 7L
        return "${weeks}w ${days}d"
    }

    fun formatDatePart(years: Int, daysOfYear: Int, totalDays: Long, useTotalWeeks: Boolean): String =
        if (useTotalWeeks) formatWeeksDays(totalDays) else formatYearsDays(years, daysOfYear)

    fun formatInlineCountdown(
        years: Int,
        daysOfYear: Int,
        hours: Int,
        minutes: Int,
        seconds: Int,
    ): String = "${formatYearsDays(years, daysOfYear)} ${formatHms(hours, minutes, seconds)}"

    fun formatPercent(percentRemaining: Double): String {
        val tenths = (percentRemaining.coerceIn(0.0, 100.0) * 10.0 + 0.5).toInt().coerceIn(0, 1000)
        return "${tenths / 10}.${tenths % 10}%"
    }

    fun formatHms(hours: Int, minutes: Int, seconds: Int): String = buildString(8) {
        appendTwoDigits(hours)
        append(':')
        appendTwoDigits(minutes)
        append(':')
        appendTwoDigits(seconds)
    }

    fun formatDate(date: LocalDate): String {
        val locale = Locale.getDefault()
        val formatter = if (locale == cachedLocale && cachedDateFormatter != null) {
            cachedDateFormatter!!
        } else {
            DateTimeFormatter.ofPattern("d MMM yyyy", locale).also {
                cachedLocale = locale
                cachedDateFormatter = it
            }
        }
        return date.format(formatter)
    }

    private fun StringBuilder.appendTwoDigits(value: Int) {
        val clamped = value.coerceIn(0, 99)
        append(('0' + (clamped / 10)))
        append(('0' + (clamped % 10)))
    }

    private fun yearsAndDays(fromInclusive: LocalDate, toInclusive: LocalDate): Pair<Int, Int> {
        val years = Period.between(fromInclusive, toInclusive).years
        val anchor = fromInclusive.plusYears(years.toLong())
        val days = ChronoUnit.DAYS.between(anchor, toInclusive).toInt()
        return years to days
    }

    private data class Breakdown(
        val years: Int,
        val daysOfYear: Int,
        val totalDays: Long,
        val hours: Int,
        val minutes: Int,
        val seconds: Int,
    )

    private fun calendarCountdown(nowLocal: LocalDateTime, targetDate: LocalDate): Breakdown {
        val today = nowLocal.toLocalDate()
        if (nowLocal.toLocalTime() == LocalTime.MIDNIGHT) {
            val (y, d) = yearsAndDays(today, targetDate)
            val totalDays = ChronoUnit.DAYS.between(today, targetDate).coerceAtLeast(0L)
            return Breakdown(y, d, totalDays, 0, 0, 0)
        }

        val tomorrow = today.plusDays(1)
        val (y, d) = yearsAndDays(tomorrow, targetDate)
        val totalDays = ChronoUnit.DAYS.between(tomorrow, targetDate).coerceAtLeast(0L)
        val untilMidnight = Duration.between(nowLocal, tomorrow.atStartOfDay()).seconds
        return Breakdown(
            years = y,
            daysOfYear = d,
            totalDays = totalDays,
            hours = (untilMidnight / 3600L).toInt(),
            minutes = ((untilMidnight % 3600L) / 60L).toInt(),
            seconds = (untilMidnight % 60L).toInt(),
        )
    }
}
