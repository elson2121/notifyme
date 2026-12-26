package com.notifyme.app.usecase

import com.notifyme.app.data.repository.SchedulingReminderRepository
import com.notifyme.app.domain.model.AdvanceAlert
import com.notifyme.app.domain.scheduling.AlertKey
import com.notifyme.app.domain.scheduling.ScheduleSynchronizer
import com.notifyme.app.domain.usecase.ArchiveReminder
import com.notifyme.app.domain.usecase.CompleteReminder
import com.notifyme.app.domain.usecase.DeleteReminder
import com.notifyme.app.domain.usecase.ManageOutcome
import com.notifyme.app.domain.usecase.ReopenReminder
import com.notifyme.app.domain.usecase.RestoreReminder
import com.notifyme.app.testutil.FakeAlarmGateway
import com.notifyme.app.testutil.FakeDismisser
import com.notifyme.app.testutil.FakeReminderRepository
import com.notifyme.app.testutil.FakeScheduleRegistry
import com.notifyme.app.testutil.testReminder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * JVM unit tests (fake clock/gateway/repository, NOT a device). The use cases run on the real
 * SchedulingReminderRepository + ScheduleSynchronizer, so these check that every screen action
 * ends with the alarms reconciled.
 */
class ManageReminderTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-22T10:00:00Z"), ZoneOffset.UTC)
    private val store = FakeReminderRepository()
    private val gateway = FakeAlarmGateway()
    private val dismisser = FakeDismisser()
    private val due = LocalDateTime.of(2026, 11, 10, 9, 0)
    private val repo = SchedulingReminderRepository(
        store,
        ScheduleSynchronizer({ store.getAllActive() }, gateway, FakeScheduleRegistry(), clock, { ZoneOffset.UTC }, dispatcher = Dispatchers.Unconfined),
        dismisser,
    )
    private val archive = ArchiveReminder(repo)
    private val restore = RestoreReminder(repo)
    private val delete = DeleteReminder(repo)

    private suspend fun create() = repo.save(testReminder(0, due, advanceAlerts = listOf(AdvanceAlert(offsetMinutes = 1440), AdvanceAlert(offsetMinutes = 0))))

    @Test fun creatingSchedulesEveryAlertAndEditingReplacesTheOldSchedule() = runTest {
        val id = create()
        assertEquals(setOf(AlertKey(id, 1440), AlertKey(id, 0)), gateway.alarms.keys)
        repo.save(store.get(id)!!.copy(dueLocal = due.plusDays(3), advanceAlerts = listOf(AdvanceAlert(offsetMinutes = 0))))
        assertEquals(setOf(AlertKey(id, 0)), gateway.alarms.keys)
        assertEquals(Instant.parse("2026-11-13T09:00:00Z"), gateway.alarms.getValue(AlertKey(id, 0)).triggerAt)
    }

    @Test fun completingCancelsAlarmsAndReopeningRestoresThem() = runTest {
        val id = create()
        CompleteReminder(repo, clock)(id)
        assertTrue(gateway.alarms.isEmpty())
        assertEquals(listOf(id), dismisser.dismissed)
        ReopenReminder(repo)(id)
        assertEquals(setOf(AlertKey(id, 1440), AlertKey(id, 0)), gateway.alarms.keys)
    }

    @Test fun archivingCancelsAlarmsAndRestoringRebuildsThemFromRoom() = runTest {
        val id = create()
        assertEquals(ManageOutcome.DONE, archive(id))
        assertTrue(gateway.alarms.isEmpty())
        assertTrue(store.get(id)!!.isArchived)
        assertEquals(ManageOutcome.DONE, restore(id))
        assertEquals(setOf(AlertKey(id, 1440), AlertKey(id, 0)), gateway.alarms.keys)
    }

    @Test fun deletingRemovesTheReminderItsAlarmsAndShownNotifications() = runTest {
        val id = create()
        val other = create()
        assertEquals(ManageOutcome.DONE, delete(id))
        assertEquals(null, store.get(id))
        assertEquals(setOf(AlertKey(other, 1440), AlertKey(other, 0)), gateway.alarms.keys) // others untouched
        assertTrue(id in dismisser.dismissed)
    }

    @Test fun deletingKeepsCompletionHistoryByDefault() = runTest {
        val id = create()
        CompleteReminder(repo, clock)(id)
        delete(id)
        assertEquals(1, store.history.value.size)
    }

    @Test fun invalidTargetsAreRejectedWithoutChangingAnything() = runTest {
        val id = create()
        assertEquals(ManageOutcome.NOT_FOUND, archive(999))
        assertEquals(ManageOutcome.NOT_FOUND, delete(999))
        assertEquals(ManageOutcome.NOT_APPLICABLE, restore(id))   // not archived
        archive(id)
        assertEquals(ManageOutcome.NOT_APPLICABLE, archive(id))   // already archived
        assertTrue(gateway.alarms.isEmpty())
    }
}
