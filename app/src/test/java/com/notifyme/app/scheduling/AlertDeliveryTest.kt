package com.notifyme.app.scheduling

import com.notifyme.app.domain.model.AdvanceAlert
import com.notifyme.app.domain.model.UserSettings
import com.notifyme.app.domain.scheduling.AlertDelivery
import com.notifyme.app.domain.scheduling.AlertKey
import com.notifyme.app.domain.scheduling.DeliveryOutcome
import com.notifyme.app.domain.scheduling.ScheduleSynchronizer
import com.notifyme.app.testutil.FakeAlarmGateway
import com.notifyme.app.testutil.FakeNotifier
import com.notifyme.app.testutil.FakeReminderRepository
import com.notifyme.app.testutil.FakeScheduleRegistry
import com.notifyme.app.testutil.FakeSettingsRepository
import com.notifyme.app.testutil.testReminder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

class AlertDeliveryTest {
    private val due = LocalDateTime.of(2026, 11, 10, 9, 0)
    private val dueInstant = Instant.parse("2026-11-10T09:00:00Z")
    private val atDue = AlertKey(1, 0)

    private val notifier = FakeNotifier()
    private val gateway = FakeAlarmGateway()

    private fun reminder() = testReminder(
        1, due,
        advanceAlerts = listOf(AdvanceAlert(1, 1440), AdvanceAlert(2, 0)),
    )

    /** Builds the delivery pipeline with the clock at [now]. */
    private fun delivery(repo: FakeReminderRepository, now: Instant, settings: UserSettings = UserSettings()): AlertDelivery {
        val clock = Clock.fixed(now, ZoneOffset.UTC)
        val sync = ScheduleSynchronizer({ repo.getAllActive() }, gateway, FakeScheduleRegistry(), clock, { ZoneOffset.UTC })
        return AlertDelivery(repo, FakeSettingsRepository(settings), notifier, sync, clock) { ZoneOffset.UTC }
    }

    @Test fun validAlertIsDeliveredWithTheUsersSettings() = runTest {
        val settings = UserSettings(displayName = "Elson", hideDetailsOnLockScreen = true)
        val outcome = delivery(FakeReminderRepository(listOf(reminder())), dueInstant, settings).deliver(atDue, dueInstant)
        assertEquals(DeliveryOutcome.DELIVERED, outcome)
        assertEquals(listOf(1L to 0), notifier.posted)
        assertEquals("Elson", notifier.lastSettings.single().displayName)
    }

    @Test fun afterDeliveryTheNextAlarmsAreScheduledAndTheFiredOneIsDropped() = runTest {
        val repo = FakeReminderRepository(listOf(reminder()))
        // Fire the 1-day-before alert: the at-due alert must remain scheduled.
        val fired = Instant.parse("2026-11-09T09:00:00Z")
        delivery(repo, fired).deliver(AlertKey(1, 1440), fired)
        assertEquals(setOf(atDue), gateway.alarms.keys)
    }

    @Test fun missingReminderIsIgnoredWithoutPosting() = runTest {
        val outcome = delivery(FakeReminderRepository(), dueInstant).deliver(atDue, dueInstant)
        assertEquals(DeliveryOutcome.REMINDER_MISSING, outcome)
        assertTrue(notifier.posted.isEmpty())
    }

    @Test fun completedOrArchivedReminderIsIgnored() = runTest {
        val done = FakeReminderRepository(listOf(reminder().copy(isCompleted = true)))
        assertEquals(DeliveryOutcome.REMINDER_INACTIVE, delivery(done, dueInstant).deliver(atDue, dueInstant))
        val archived = FakeReminderRepository(listOf(reminder().copy(isArchived = true)))
        assertEquals(DeliveryOutcome.REMINDER_INACTIVE, delivery(archived, dueInstant).deliver(atDue, dueInstant))
        assertTrue(notifier.posted.isEmpty())
    }

    @Test fun removedAlertIsIgnored() = runTest {
        val repo = FakeReminderRepository(listOf(reminder().copy(advanceAlerts = listOf(AdvanceAlert(1, 1440)))))
        assertEquals(DeliveryOutcome.ALERT_REMOVED, delivery(repo, dueInstant).deliver(atDue, dueInstant))
        assertTrue(notifier.posted.isEmpty())
    }

    @Test fun staleAlarmFromBeforeAnEditIsIgnored() = runTest {
        // The due date was moved a day later after this alarm was set.
        val moved = reminder().copy(dueLocal = due.plusDays(1))
        val outcome = delivery(FakeReminderRepository(listOf(moved)), dueInstant).deliver(atDue, dueInstant)
        assertEquals(DeliveryOutcome.SCHEDULE_CHANGED, outcome)
        assertTrue(notifier.posted.isEmpty())
    }

    @Test fun anAlarmDelayedForHoursIsNotShownAsIfCurrent() = runTest {
        val late = dueInstant.plus(Duration.ofHours(13))
        assertEquals(DeliveryOutcome.TOO_LATE, delivery(FakeReminderRepository(listOf(reminder())), late).deliver(atDue, dueInstant))
        assertTrue(notifier.posted.isEmpty())
    }

    @Test fun smallDelaysFromDozeAreStillDelivered() = runTest {
        val slightlyLate = dueInstant.plus(Duration.ofMinutes(9))
        assertEquals(DeliveryOutcome.DELIVERED, delivery(FakeReminderRepository(listOf(reminder())), slightlyLate).deliver(atDue, dueInstant))
    }

    @Test fun deniedNotificationPermissionIsReportedNotThrown() = runTest {
        notifier.enabled = false
        val outcome = delivery(FakeReminderRepository(listOf(reminder())), dueInstant).deliver(atDue, dueInstant)
        assertEquals(DeliveryOutcome.NOTIFICATIONS_DISABLED, outcome)
        assertTrue(notifier.posted.isEmpty())
    }
}
