package com.notifyme.app.usecase

import com.notifyme.app.domain.model.Recurrence
import com.notifyme.app.domain.usecase.CompleteReminder
import com.notifyme.app.domain.usecase.CompletionOutcome
import com.notifyme.app.domain.usecase.canBeCompletedNow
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

class CompleteReminderTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-22T10:00:00Z"), ZoneOffset.UTC)
    private val due = LocalDateTime.of(2026, 10, 22, 9, 0)

    @Test fun completingWritesHistoryAndMarksCompleted() = runTest {
        val repo = FakeReminderRepository(listOf(testReminder(1, due)))
        assertEquals(CompletionOutcome.COMPLETED, CompleteReminder(repo, clock)(1))
        assertEquals(1, repo.history.value.size)
        assertEquals(Instant.parse("2026-10-22T10:00:00Z"), repo.history.value.single().completedAt)
        assertTrue(repo.reminders.value.single().isCompleted)
    }

    @Test fun secondCompletionDoesNotDuplicateHistory() = runTest {
        val repo = FakeReminderRepository(listOf(testReminder(1, due)))
        val useCase = CompleteReminder(repo, clock)
        useCase(1)
        assertEquals(CompletionOutcome.ALREADY_COMPLETED, useCase(1))
        assertEquals(1, repo.history.value.size)
        assertEquals(1, repo.completionCalls.size)
    }

    @Test fun repeatingReminderIsRecordedAndMovedToItsNextOccurrence() = runTest {
        val repo = FakeReminderRepository(listOf(testReminder(1, due, recurrence = Recurrence.monthly())))
        assertEquals(CompletionOutcome.COMPLETED, CompleteReminder(repo, clock)(1))
        assertEquals(1, repo.history.value.size)
        val stored = repo.reminders.value.single()
        assertFalse(stored.isCompleted) // still active, now due next month
        assertEquals(LocalDateTime.of(2026, 11, 22, 9, 0), stored.dueLocal)
    }

    @Test fun unknownReminderIsReportedNotFound() = runTest {
        assertEquals(CompletionOutcome.NOT_FOUND, CompleteReminder(FakeReminderRepository(), clock)(42))
    }

    @Test fun uiRuleMatchesUseCaseRule() {
        assertTrue(testReminder(1, due).canBeCompletedNow())
        assertTrue(testReminder(1, due, recurrence = Recurrence.monthly()).canBeCompletedNow())
        assertFalse(testReminder(1, due, isCompleted = true).canBeCompletedNow())
    }
}
