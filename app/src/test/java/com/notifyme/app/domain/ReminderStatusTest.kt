package com.notifyme.app.domain

import com.notifyme.app.domain.model.ReminderFilter
import com.notifyme.app.domain.model.ReminderStatus
import com.notifyme.app.domain.model.ReminderStatusClassifier
import com.notifyme.app.domain.model.includes
import com.notifyme.app.testutil.testReminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderStatusTest {
    private val utc = ZoneId.of("UTC")
    private val now = Instant.parse("2026-10-22T10:00:00Z")

    private fun status(r: com.notifyme.app.domain.model.Reminder) =
        ReminderStatusClassifier.classify(r, now, utc)

    @Test fun completedWinsOverEverything() =
        assertEquals(ReminderStatus.COMPLETED, status(testReminder(1, LocalDateTime.of(2026, 1, 1, 9, 0), isCompleted = true)))

    @Test fun timedEarlierTodayIsOverdueNotToday() =
        assertEquals(ReminderStatus.OVERDUE, status(testReminder(1, LocalDateTime.of(2026, 10, 22, 8, 0))))

    @Test fun timedLaterTodayIsDueToday() =
        assertEquals(ReminderStatus.DUE_TODAY, status(testReminder(1, LocalDateTime.of(2026, 10, 22, 15, 0))))

    @Test fun dueExactlyNowIsDueToday() =
        assertEquals(ReminderStatus.DUE_TODAY, status(testReminder(1, LocalDateTime.of(2026, 10, 22, 10, 0))))

    @Test fun allDayTodayIsDueTodayUntilTheDayEnds() =
        assertEquals(ReminderStatus.DUE_TODAY, status(testReminder(1, LocalDateTime.of(2026, 10, 22, 0, 0), allDay = true)))

    @Test fun allDayYesterdayIsOverdue() =
        assertEquals(ReminderStatus.OVERDUE, status(testReminder(1, LocalDateTime.of(2026, 10, 21, 0, 0), allDay = true)))

    @Test fun tomorrowIsUpcoming() =
        assertEquals(ReminderStatus.UPCOMING, status(testReminder(1, LocalDateTime.of(2026, 10, 23, 0, 30))))

    @Test fun futureSnoozeIsSnoozedEvenIfPastDue() =
        assertEquals(
            ReminderStatus.SNOOZED,
            status(testReminder(1, LocalDateTime.of(2026, 10, 20, 9, 0), snoozedUntil = Instant.parse("2026-10-22T12:00:00Z"))),
        )

    @Test fun expiredSnoozeFallsBackToOverdue() =
        assertEquals(
            ReminderStatus.OVERDUE,
            status(testReminder(1, LocalDateTime.of(2026, 10, 20, 9, 0), snoozedUntil = Instant.parse("2026-10-22T09:00:00Z"))),
        )

    @Test fun filtersMapStatusesWithoutOverlapOrGaps() {
        assertTrue(ReminderFilter.ALL.includes(ReminderStatus.OVERDUE))
        assertFalse(ReminderFilter.ALL.includes(ReminderStatus.COMPLETED))
        assertTrue(ReminderFilter.UPCOMING.includes(ReminderStatus.SNOOZED))
        assertFalse(ReminderFilter.UPCOMING.includes(ReminderStatus.DUE_TODAY))
        assertTrue(ReminderFilter.TODAY.includes(ReminderStatus.DUE_TODAY))
        assertFalse(ReminderFilter.TODAY.includes(ReminderStatus.OVERDUE))
        assertTrue(ReminderFilter.OVERDUE.includes(ReminderStatus.OVERDUE))
        assertTrue(ReminderFilter.COMPLETED.includes(ReminderStatus.COMPLETED))
    }
}
