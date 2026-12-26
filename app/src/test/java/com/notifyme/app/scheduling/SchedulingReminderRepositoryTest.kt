package com.notifyme.app.scheduling

import com.notifyme.app.data.repository.SchedulingReminderRepository
import com.notifyme.app.domain.model.AdvanceAlert
import com.notifyme.app.domain.model.Recurrence
import com.notifyme.app.domain.model.RecurrenceUnit
import com.notifyme.app.domain.scheduling.AlertKey
import com.notifyme.app.domain.scheduling.ScheduleSynchronizer
import com.notifyme.app.testutil.FakeAlarmGateway
import com.notifyme.app.testutil.FakeDismisser
import com.notifyme.app.testutil.FakeReminderRepository
import com.notifyme.app.testutil.FakeScheduleRegistry
import com.notifyme.app.testutil.testReminder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Persist first, then keep alarms in step: the contract every screen relies on. */
class SchedulingReminderRepositoryTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-22T10:00:00Z"), ZoneOffset.UTC)
    private val delegate = FakeReminderRepository()
    private val gateway = FakeAlarmGateway()
    private val dismisser = FakeDismisser()
    private val due = LocalDateTime.of(2026, 11, 10, 9, 0)

    private fun repo(loadActive: suspend () -> List<com.notifyme.app.domain.model.Reminder> = { delegate.getAllActive() }) =
        SchedulingReminderRepository(
            delegate,
            ScheduleSynchronizer(loadActive, gateway, FakeScheduleRegistry(), clock, { ZoneOffset.UTC }),
            dismisser,
        )

    private fun newReminder(vararg offsets: Int, recurrence: Recurrence? = null) =
        testReminder(0, due, recurrence = recurrence, advanceAlerts = offsets.map { AdvanceAlert(offsetMinutes = it) })

    @Test fun creatingPersistsThenSchedulesEveryAlert() = runTest {
        val id = repo().save(newReminder(10080, 1440, 0))
        assertEquals(1, delegate.reminders.value.size)
        assertEquals(setOf(AlertKey(id, 10080), AlertKey(id, 1440), AlertKey(id, 0)), gateway.alarms.keys)
    }

    @Test fun editingReschedulesAndCancelsObsoleteAlerts() = runTest {
        val repository = repo()
        val id = repository.save(newReminder(1440, 0))
        val stored = delegate.get(id)!!
        repository.save(stored.copy(dueLocal = due.plusDays(2), advanceAlerts = listOf(AdvanceAlert(offsetMinutes = 0))))
        assertEquals(setOf(AlertKey(id, 0)), gateway.alarms.keys)
        assertEquals(Instant.parse("2026-11-12T09:00:00Z"), gateway.alarms.getValue(AlertKey(id, 0)).triggerAt)
    }

    @Test fun completingCancelsAlarmsAndDismissesShownNotifications() = runTest {
        val repository = repo()
        val id = repository.save(newReminder(1440, 0))
        repository.recordCompletion(id, clock.instant(), null)
        assertTrue(gateway.alarms.isEmpty())
        assertEquals(listOf(id), dismisser.dismissed)
        assertEquals(1, delegate.history.value.size)
    }

    @Test fun completingARepeatingReminderSchedulesTheNextOccurrenceOnly() = runTest {
        val repository = repo()
        val rule = Recurrence(RecurrenceUnit.MONTH, 1, anchorDay = 10)
        val id = repository.save(newReminder(0, recurrence = rule))
        assertEquals(Instant.parse("2026-11-10T09:00:00Z"), gateway.alarms.getValue(AlertKey(id, 0)).triggerAt)

        repository.recordCompletion(id, clock.instant(), null)

        assertFalse(delegate.get(id)!!.isCompleted)                      // still active
        assertEquals(1, gateway.alarms.size)                              // one alarm, not two
        assertEquals(Instant.parse("2026-12-10T09:00:00Z"), gateway.alarms.getValue(AlertKey(id, 0)).triggerAt)
        assertEquals(1, delegate.history.value.size)
    }

    @Test fun reopeningSchedulesFutureAlertsAgain() = runTest {
        val repository = repo()
        val id = repository.save(newReminder(1440, 0))
        repository.recordCompletion(id, clock.instant(), null)
        assertTrue(gateway.alarms.isEmpty())
        repository.reopen(id)
        assertEquals(setOf(AlertKey(id, 1440), AlertKey(id, 0)), gateway.alarms.keys)
        assertEquals(1, delegate.history.value.size) // history kept
    }

    @Test fun archivingAndDeletingCancelAlarms() = runTest {
        val repository = repo()
        val a = repository.save(newReminder(0))
        val b = repository.save(newReminder(0))
        repository.archive(a)
        assertEquals(setOf(AlertKey(b, 0)), gateway.alarms.keys)
        repository.deleteReminder(b, keepHistory = true)
        assertTrue(gateway.alarms.isEmpty())
        assertEquals(listOf(a, b), dismisser.dismissed)
    }

    @Test fun aFailedSaveSchedulesNothing() = runTest {
        delegate.failSave = true
        assertThrows(IllegalStateException::class.java) { kotlinx.coroutines.runBlocking { repo().save(newReminder(0)) } }
        assertTrue(gateway.alarms.isEmpty())
        assertTrue(delegate.reminders.value.isEmpty())
    }

    @Test fun aSchedulingFailureNeverLosesOrFailsTheSavedReminder() = runTest {
        val id = repo(loadActive = { throw IllegalStateException("simulated scheduling failure") }).save(newReminder(0))
        assertEquals(1, delegate.reminders.value.size)
        assertEquals(id, delegate.reminders.value.single().id)
        // A later reconcile repairs the missing alarm.
        repo().save(delegate.get(id)!!)
        assertEquals(setOf(AlertKey(id, 0)), gateway.alarms.keys)
    }
}
