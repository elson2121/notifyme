package com.notifyme.app.scheduling

import com.notifyme.app.domain.model.AdvanceAlert
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.scheduling.AlertKey
import com.notifyme.app.domain.scheduling.ScheduleSynchronizer
import com.notifyme.app.testutil.FakeAlarmGateway
import com.notifyme.app.testutil.FakeScheduleRegistry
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

class ScheduleSynchronizerTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-22T10:00:00Z"), ZoneOffset.UTC)
    private val gateway = FakeAlarmGateway()
    private val registry = FakeScheduleRegistry()
    private var stored: List<Reminder> = emptyList()

    private fun synchronizer(max: Int = ScheduleSynchronizer.MAX_ALARMS) =
        ScheduleSynchronizer({ stored }, gateway, registry, clock, { ZoneOffset.UTC }, max)

    private fun reminder(id: Long, due: LocalDateTime, vararg offsets: Int) =
        testReminder(id, due, advanceAlerts = offsets.map { AdvanceAlert(offsetMinutes = it) })

    private val due = LocalDateTime.of(2026, 11, 10, 9, 0)

    @Test fun schedulesEveryPlannedAlertOnce() = runTest {
        stored = listOf(reminder(1, due, 10080, 1440, 0), reminder(2, due.plusDays(1), 0))
        val result = synchronizer().sync()
        assertEquals(4, result.scheduled)
        assertEquals(setOf(AlertKey(1, 10080), AlertKey(1, 1440), AlertKey(1, 0), AlertKey(2, 0)), gateway.alarms.keys)
        assertEquals(gateway.alarms.keys, registry.keys)
    }

    @Test fun repeatedSyncNeverCreatesDuplicateAlarms() = runTest {
        stored = listOf(reminder(1, due, 1440, 0))
        val s = synchronizer()
        repeat(3) { s.sync() }
        assertEquals(2, gateway.alarms.size)           // one alarm per AlertKey, however often we sync
        assertTrue(gateway.cancelled.isEmpty())        // nothing is cancelled when nothing changed
        assertEquals(gateway.alarms.keys, registry.keys)
    }

    @Test fun editingTheAlertsCancelsObsoleteOnesAndKeepsTheRest() = runTest {
        stored = listOf(reminder(1, due, 1440, 0))
        val s = synchronizer()
        s.sync()
        stored = listOf(reminder(1, due, 0, 10080))
        val result = s.sync()
        assertEquals(setOf(AlertKey(1, 0), AlertKey(1, 10080)), gateway.alarms.keys)
        assertEquals(listOf(AlertKey(1, 1440)), gateway.cancelled)
        assertEquals(1, result.cancelled)
    }

    @Test fun editingTheDueDateMovesEveryAlarm() = runTest {
        stored = listOf(reminder(1, due, 1440, 0))
        val s = synchronizer()
        s.sync()
        stored = listOf(reminder(1, due.plusDays(5), 1440, 0))
        s.sync()
        assertEquals(Instant.parse("2026-11-14T09:00:00Z"), gateway.alarms.getValue(AlertKey(1, 1440)).triggerAt)
        assertEquals(Instant.parse("2026-11-15T09:00:00Z"), gateway.alarms.getValue(AlertKey(1, 0)).triggerAt)
        assertEquals(2, gateway.alarms.size)
    }

    @Test fun completingCancelsAllAlertsAndReopeningRestoresThem() = runTest {
        val open = reminder(1, due, 1440, 0)
        stored = listOf(open)
        val s = synchronizer()
        s.sync()
        stored = listOf(open.copy(isCompleted = true))
        s.sync()
        assertTrue(gateway.alarms.isEmpty())
        assertTrue(registry.keys.isEmpty())

        stored = listOf(open) // reopened
        s.sync()
        assertEquals(setOf(AlertKey(1, 1440), AlertKey(1, 0)), gateway.alarms.keys)
    }

    @Test fun deletedOrArchivedRemindersLoseTheirAlarms() = runTest {
        stored = listOf(reminder(1, due, 0), reminder(2, due, 0))
        val s = synchronizer()
        s.sync()
        stored = listOf(reminder(2, due, 0)) // reminder 1 deleted
        s.sync()
        assertEquals(setOf(AlertKey(2, 0)), gateway.alarms.keys)
    }

    @Test fun overdueRemindersGetNoAlarms() = runTest {
        stored = listOf(reminder(1, LocalDateTime.of(2026, 9, 1, 9, 0), 10080, 1440, 0))
        assertEquals(0, synchronizer().sync().scheduled)
        assertTrue(gateway.alarms.isEmpty())
    }

    @Test fun oneFailingAlarmDoesNotBlockTheOthers() = runTest {
        stored = listOf(reminder(1, due, 1440, 0))
        gateway.failFor += AlertKey(1, 1440)
        val result = synchronizer().sync()
        assertEquals(1, result.failed)
        assertEquals(setOf(AlertKey(1, 0)), gateway.alarms.keys)
        // The failed key stays tracked (harmless if nothing exists) and is retried by the next sync.
        assertTrue(AlertKey(1, 1440) in registry.keys)
        gateway.failFor.clear()
        synchronizer().sync()
        assertEquals(2, gateway.alarms.size)
    }

    @Test fun onlyTheEarliestAlarmsAreScheduledWhenOverTheLimit() = runTest {
        stored = listOf(reminder(1, due, 0), reminder(2, due.plusDays(1), 0), reminder(3, due.plusDays(2), 0))
        synchronizer(max = 2).sync()
        assertEquals(setOf(AlertKey(1, 0), AlertKey(2, 0)), gateway.alarms.keys)
    }

    @Test fun aLostRegistryDoesNotBreakSchedulingAndAlarmsAreRebuiltFromRoom() = runTest {
        stored = listOf(reminder(1, due, 0))
        val s = synchronizer()
        s.sync()
        gateway.alarms.clear()       // e.g. cleared by a reboot
        registry.keys = emptySet()   // and the registry was lost too
        s.sync()
        assertEquals(setOf(AlertKey(1, 0)), gateway.alarms.keys)
    }
}
