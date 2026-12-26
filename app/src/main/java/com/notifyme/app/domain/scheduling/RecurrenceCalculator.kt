package com.notifyme.app.domain.scheduling

import com.notifyme.app.domain.model.Recurrence
import com.notifyme.app.domain.model.RecurrenceUnit
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * Computes the next occurrence of a repeating reminder in WALL-CLOCK time (local date + time).
 * Working in local time keeps "9:00" at 9:00 across daylight-saving changes; converting to an
 * instant happens later with the right zone (DueTimeResolver).
 *
 * Documented semantics (the stored model keeps ONE row holding the current occurrence):
 * - MONTH/YEAR steps keep the intended day of the month ([Recurrence.anchorDay], or the current
 *   day when unknown) and clamp it to short months: Jan 31 -> Feb 28/29 -> Mar 31.
 *   A Feb 29 yearly reminder lands on Feb 28 in common years and returns to Feb 29 in leap years.
 * - DAY/WEEK steps add whole days/weeks.
 * - The next occurrence is the first one strictly after BOTH the current one and [notBefore]
 *   (normally the completion time), so completing late skips missed occurrences instead of
 *   creating a chain of stale overdue items.
 * - Returns null when the next occurrence would fall after the end date (series finished).
 */
object RecurrenceCalculator {

    private const val MAX_STEPS = 100_000

    fun nextAfter(
        current: LocalDateTime,
        recurrence: Recurrence,
        notBefore: LocalDateTime = current,
    ): LocalDateTime? {
        var candidate = current
        var steps = 0
        do {
            candidate = step(candidate, recurrence)
            if (++steps > MAX_STEPS) return null
        } while (!candidate.isAfter(notBefore))
        val end = recurrence.endDate
        return if (end != null && candidate.toLocalDate().isAfter(end)) null else candidate
    }

    private fun step(current: LocalDateTime, recurrence: Recurrence): LocalDateTime {
        val interval = recurrence.interval.coerceAtLeast(1).toLong()
        return when (recurrence.unit) {
            RecurrenceUnit.DAY -> current.plusDays(interval)
            RecurrenceUnit.WEEK -> current.plusWeeks(interval)
            RecurrenceUnit.MONTH -> addMonths(current, interval, recurrence.anchorDay)
            RecurrenceUnit.YEAR -> addMonths(current, interval * 12, recurrence.anchorDay)
        }
    }

    private fun addMonths(current: LocalDateTime, months: Long, anchorDay: Int?): LocalDateTime {
        val target = YearMonth.from(current).plusMonths(months)
        val day = minOf(anchorDay ?: current.dayOfMonth, target.lengthOfMonth())
        return LocalDateTime.of(target.atDay(day), current.toLocalTime())
    }
}
