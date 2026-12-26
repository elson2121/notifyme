package com.notifyme.app.ui

import com.notifyme.app.domain.model.CompletionRecord
import com.notifyme.app.domain.model.ReminderFilter
import com.notifyme.app.domain.model.ReminderStatus
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.domain.model.UserSettings
import com.notifyme.app.testutil.testReminder
import com.notifyme.app.ui.home.buildHomeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class HomeStateTest {
    private val utc = ZoneId.of("UTC")
    private val now = Instant.parse("2026-10-22T10:00:00Z")

    private val overdue = testReminder(1, LocalDateTime.of(2026, 10, 21, 9, 0))
    private val today = testReminder(2, LocalDateTime.of(2026, 10, 22, 18, 0))
    private val upcomingLate = testReminder(3, LocalDateTime.of(2026, 11, 30, 9, 0))
    private val upcomingSoon = testReminder(4, LocalDateTime.of(2026, 10, 25, 9, 0))
    private val all = listOf(upcomingLate, today, overdue, upcomingSoon)

    private val history = listOf(
        CompletionRecord(1, 9, "Done", ReminderType.BILL, now, now, null, null),
    )

    private fun state(filter: ReminderFilter, settings: UserSettings = UserSettings()) =
        buildHomeState(all, history, settings, filter, now, utc)

    @Test fun countsComeFromActualDatesAndHistory() {
        val counts = state(ReminderFilter.ALL).counts
        assertEquals(1, counts.overdue)
        assertEquals(1, counts.today)
        assertEquals(2, counts.upcoming)
        assertEquals(1, counts.completed)
    }

    @Test fun allListIsSortedByDeadlineAndExcludesNothingPending() {
        assertEquals(listOf(1L, 2L, 4L, 3L), state(ReminderFilter.ALL).items.map { it.reminder.id })
    }

    @Test fun eachFilterShowsOnlyItsStatus() {
        assertEquals(listOf(1L), state(ReminderFilter.OVERDUE).items.map { it.reminder.id })
        assertEquals(listOf(2L), state(ReminderFilter.TODAY).items.map { it.reminder.id })
        assertEquals(listOf(4L, 3L), state(ReminderFilter.UPCOMING).items.map { it.reminder.id })
        assertTrue(state(ReminderFilter.OVERDUE).items.all { it.status == ReminderStatus.OVERDUE })
    }

    @Test fun completedFilterShowsHistoryAndNoPendingItems() {
        val s = state(ReminderFilter.COMPLETED)
        assertTrue(s.items.isEmpty())
        assertEquals(1, s.completed.size)
        assertEquals(4, s.pendingTotal)
    }

    @Test fun emptyDataGivesZeroCountsAndNoItems() {
        val s = buildHomeState(emptyList(), emptyList(), UserSettings(), ReminderFilter.ALL, now, utc)
        assertFalse(s.isLoading)
        assertEquals(0, s.pendingTotal)
        assertTrue(s.items.isEmpty())
        assertEquals(0, s.counts.overdue + s.counts.today + s.counts.upcoming + s.counts.completed)
    }

    @Test fun greetingUsesNameOnlyWhenPersonalizationIsOn() {
        assertEquals("Elson", state(ReminderFilter.ALL, UserSettings(displayName = " Elson ")).greetingName)
        assertEquals("", state(ReminderFilter.ALL, UserSettings(displayName = "Elson", personalizedMessages = false)).greetingName)
    }

    @Test fun archivedFilterListsArchivedRemindersAndNeverCountsThemAsPending() {
        val archived = testReminder(9, LocalDateTime.of(2026, 10, 1, 9, 0), isArchived = true)
        val s = buildHomeState(emptyList(), emptyList(), UserSettings(), ReminderFilter.ARCHIVED, now, utc, listOf(archived))
        assertEquals(listOf(9L), s.archived.map { it.id })
        assertTrue(s.items.isEmpty())
        assertEquals(0, s.pendingTotal)
        assertEquals(0, s.counts.overdue)
        // Other filters do not carry the archived list.
        assertTrue(buildHomeState(emptyList(), emptyList(), UserSettings(), ReminderFilter.ALL, now, utc, listOf(archived)).archived.isEmpty())
    }
}
