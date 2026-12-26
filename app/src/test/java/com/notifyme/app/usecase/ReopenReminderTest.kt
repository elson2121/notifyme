package com.notifyme.app.usecase

import com.notifyme.app.domain.usecase.CompleteReminder
import com.notifyme.app.domain.usecase.ReopenOutcome
import com.notifyme.app.domain.usecase.ReopenReminder
import com.notifyme.app.domain.usecase.canBeReopened
import com.notifyme.app.testutil.FakeReminderRepository
import com.notifyme.app.testutil.testReminder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

class ReopenReminderTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-22T10:00:00Z"), ZoneOffset.UTC)
    private val due = LocalDateTime.of(2026, 10, 22, 9, 0)

    @Test fun reopeningRestoresTheReminderButKeepsHistory() = runTest {
        val repo = FakeReminderRepository(listOf(testReminder(1, due)))
        CompleteReminder(repo, clock)(1)
        assertEquals(ReopenOutcome.REOPENED, ReopenReminder(repo)(1))
        assertFalse(repo.reminders.value.single().isCompleted)
        assertEquals(1, repo.history.value.size)
        // Completing again records a second entry.
        CompleteReminder(repo, clock)(1)
        assertEquals(2, repo.history.value.size)
    }

    @Test fun onlyCompletedRemindersCanBeReopened() = runTest {
        val repo = FakeReminderRepository(listOf(testReminder(1, due)))
        assertEquals(ReopenOutcome.NOT_COMPLETED, ReopenReminder(repo)(1))
        assertEquals(ReopenOutcome.NOT_FOUND, ReopenReminder(repo)(42))
        assertFalse(testReminder(1, due).canBeReopened())
        assertTrue(testReminder(1, due, isCompleted = true).canBeReopened())
    }
}
