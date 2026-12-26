package com.notifyme.app.scheduling

import com.notifyme.app.domain.model.Recurrence
import com.notifyme.app.domain.model.RecurrenceUnit
import com.notifyme.app.domain.scheduling.RecurrenceCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class RecurrenceCalculatorTest {
    private fun at(y: Int, m: Int, d: Int, h: Int = 9, min: Int = 0) = LocalDateTime.of(y, m, d, h, min)
    private val monthly31 = Recurrence(RecurrenceUnit.MONTH, 1, anchorDay = 31)

    @Test fun monthlyOnThe31stClampsToShortMonthsAndReturnsToThe31st() {
        val feb = RecurrenceCalculator.nextAfter(at(2027, 1, 31), monthly31)
        assertEquals(at(2027, 2, 28), feb)
        val mar = RecurrenceCalculator.nextAfter(feb!!, monthly31)
        assertEquals(at(2027, 3, 31), mar)
        assertEquals(at(2027, 4, 30), RecurrenceCalculator.nextAfter(mar!!, monthly31))
    }

    @Test fun leapYearFebruaryUsesThe29th() =
        assertEquals(at(2028, 2, 29), RecurrenceCalculator.nextAfter(at(2028, 1, 31), monthly31))

    @Test fun withoutAnchorTheCurrentDayIsUsed() {
        // Older rows have no anchor: the day is not "remembered", documented behaviour.
        val rule = Recurrence(RecurrenceUnit.MONTH, 1)
        val feb = RecurrenceCalculator.nextAfter(at(2027, 1, 31), rule)!!
        assertEquals(at(2027, 2, 28), feb)
        assertEquals(at(2027, 3, 28), RecurrenceCalculator.nextAfter(feb, rule))
    }

    @Test fun quarterlyStepsThreeMonthsKeepingTheDay() {
        val rule = Recurrence(RecurrenceUnit.MONTH, 3, anchorDay = 30)
        val first = RecurrenceCalculator.nextAfter(at(2026, 11, 30), rule)!!
        assertEquals(at(2027, 2, 28), first)
        assertEquals(at(2027, 5, 30), RecurrenceCalculator.nextAfter(first, rule))
    }

    @Test fun yearlyLeapDayReturnsToFeb29InTheNextLeapYear() {
        val rule = Recurrence(RecurrenceUnit.YEAR, 1, anchorDay = 29)
        var current = at(2028, 2, 29)
        val seen = mutableListOf<LocalDateTime>()
        repeat(4) {
            current = RecurrenceCalculator.nextAfter(current, rule)!!
            seen += current
        }
        assertEquals(listOf(at(2029, 2, 28), at(2030, 2, 28), at(2031, 2, 28), at(2032, 2, 29)), seen)
    }

    @Test fun dailyWeeklyAndCustomIntervals() {
        assertEquals(at(2026, 10, 23), RecurrenceCalculator.nextAfter(at(2026, 10, 22), Recurrence(RecurrenceUnit.DAY, 1)))
        assertEquals(at(2026, 10, 29), RecurrenceCalculator.nextAfter(at(2026, 10, 22), Recurrence(RecurrenceUnit.WEEK, 1)))
        assertEquals(at(2026, 11, 5), RecurrenceCalculator.nextAfter(at(2026, 10, 22), Recurrence(RecurrenceUnit.WEEK, 2)))
        assertEquals(at(2026, 10, 25), RecurrenceCalculator.nextAfter(at(2026, 10, 22), Recurrence(RecurrenceUnit.DAY, 3)))
    }

    @Test fun timeOfDayIsPreserved() =
        assertEquals(at(2026, 12, 1, 14, 45), RecurrenceCalculator.nextAfter(at(2026, 11, 1, 14, 45), Recurrence(RecurrenceUnit.MONTH, 1, anchorDay = 1)))

    @Test fun completingLateSkipsMissedOccurrences() {
        val rule = Recurrence(RecurrenceUnit.MONTH, 1, anchorDay = 15)
        val next = RecurrenceCalculator.nextAfter(at(2026, 1, 15), rule, notBefore = at(2026, 4, 20))
        assertEquals(at(2026, 5, 15), next)
    }

    @Test fun nextOccurrenceIsStrictlyAfterNotBefore() {
        val rule = Recurrence(RecurrenceUnit.MONTH, 1, anchorDay = 15)
        assertEquals(at(2026, 3, 15), RecurrenceCalculator.nextAfter(at(2026, 1, 15), rule, notBefore = at(2026, 2, 15)))
    }

    @Test fun seriesEndsAfterTheEndDate() {
        val rule = Recurrence(RecurrenceUnit.MONTH, 1, endDate = LocalDate.of(2026, 12, 15), anchorDay = 15)
        assertEquals(at(2026, 12, 15), RecurrenceCalculator.nextAfter(at(2026, 11, 15), rule)) // end date itself is allowed
        assertNull(RecurrenceCalculator.nextAfter(at(2026, 12, 15), rule))
    }
}
