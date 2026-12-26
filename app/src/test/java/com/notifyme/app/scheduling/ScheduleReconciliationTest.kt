package com.notifyme.app.scheduling

import com.notifyme.app.domain.model.AdvanceAlert
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.scheduling.AlertKey
import com.notifyme.app.domain.scheduling.ScheduleSynchronizer
import com.notifyme.app.testutil.FakeAlarmGateway
import com.notifyme.app.testutil.FakeScheduleRegistry
import com.notifyme.app.testutil.testReminder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/** JVM unit tests of the reconciler (fake clock, fake gateway, fake registry). Not device tests. */
class ScheduleReconciliationTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-22T10:00:00Z"), ZoneOffset.UTC)
    private val gateway = FakeAlarmGateway()
    private val registry = FakeScheduleRegistry()
    private var stored: List<Reminder> = emptyList()
    private var inactive: Set<AlertKey> = emptySet()
    private val due = LocalDateTime.of(2026, 11, 10, 9, 0)

    private fun sync() = ScheduleSynchronizer(
        loadActive = { stored },
        gateway = gateway,
        registry = registry,
        clock = clock,
        zoneProvider = { ZoneOffset.UTC },
        loadInactiveKeys = { inactive },
        dispatcher = Dispatchers.Unconfined,
    )

    private fun reminder(id: Long, vararg offsets: Int) =
        testReminder(id, due, advanceAlerts = offsets.map { AdvanceAlert(offsetMinutes = it) })

    @Test fun aFailedCancelIsRememberedAndRetriedByTheNextReconcile() = runTest {
        stored = listOf(reminder(1, 1440, 0))
        val s = sync()
        s.sync()
        stored = emptyList()                                  // reminder deleted
        gateway.failCancelFor += AlertKey(1, 0)
        s.sync()
        assertTrue(AlertKey(1, 0) in registry.keys)           // still tracked: the alarm may exist
        assertTrue(AlertKey(1, 1440) !in gateway.alarms.keys) // the other one was cancelled
        gateway.failCancelFor.clear()
        s.sync()
        assertTrue(gateway.alarms.isEmpty())
        assertTrue(registry.keys.isEmpty())
    }

    @Test fun aFailedRescheduleKeepsTheOlderAlarmTracked() = runTest {
        stored = listOf(reminder(1, 0))
        val s = sync()
        s.sync()
        stored = listOf(testReminder(1, due.plusDays(2), advanceAlerts = listOf(AdvanceAlert(offsetMinutes = 0))))
        gateway.failFor += AlertKey(1, 0)
        val result = s.sync()
        assertEquals(1, result.failed)
        assertTrue(AlertKey(1, 0) in registry.keys)
    }

    @Test fun theRegistryIsWrittenAheadBeforeAnyAlarmChanges() = runTest {
        // Simulates the process dying in the middle of scheduling: the first save must already
        // contain every planned key, so the next run can still cancel them if they become obsolete.
        stored = listOf(reminder(1, 1440, 0))
        val crashing = object : com.notifyme.app.domain.scheduling.AlarmGateway {
            override fun schedule(alert: com.notifyme.app.domain.scheduling.PlannedAlert) = throw CancellationException("process died")
            override fun cancel(key: AlertKey) = Unit
        }
        val s = ScheduleSynchronizer({ stored }, crashing, registry, clock, { ZoneOffset.UTC }, dispatcher = Dispatchers.Unconfined)
        try { s.sync() } catch (e: CancellationException) { /* expected */ }
        assertEquals(setOf(AlertKey(1, 1440), AlertKey(1, 0)), registry.saves.first())
        assertEquals(setOf(AlertKey(1, 1440), AlertKey(1, 0)), registry.keys)
    }

    @Test fun roomDerivedCandidatesCancelAlarmsOfCompletedRemindersEvenWithALostRegistry() = runTest {
        // An alarm exists for a reminder Room now says is completed, and the registry knows nothing.
        gateway.alarms[AlertKey(7, 0)] = com.notifyme.app.domain.scheduling.PlannedAlert(AlertKey(7, 0), Instant.parse("2026-11-10T09:00:00Z"), Instant.parse("2026-11-10T09:00:00Z"))
        stored = emptyList()
        inactive = setOf(AlertKey(7, 0))
        val result = sync().sync()
        assertTrue(gateway.alarms.isEmpty())
        assertEquals(0, result.cancelled) // not counted: it was not in the registry
    }

    @Test fun anInactiveCandidateNeverCancelsAnAlertThatIsPlanned() = runTest {
        // Defensive: a reopened reminder is planned again and must keep its alarm.
        stored = listOf(reminder(1, 0))
        inactive = setOf(AlertKey(1, 0))
        sync().sync()
        assertEquals(setOf(AlertKey(1, 0)), gateway.alarms.keys)
    }

    @Test fun aFailingInactiveLookupDoesNotStopScheduling() = runTest {
        stored = listOf(reminder(1, 0))
        val s = ScheduleSynchronizer({ stored }, gateway, registry, clock, { ZoneOffset.UTC },
            loadInactiveKeys = { throw IllegalStateException("db busy") }, dispatcher = Dispatchers.Unconfined)
        assertEquals(1, s.sync().scheduled)
    }

    @Test fun rebootRestorationRebuildsEveryFutureAlarmFromRoomOnly() = runTest {
        // After a reboot AlarmManager is empty and the registry may still list the old keys.
        stored = listOf(reminder(1, 1440, 0), reminder(2, 0))
        val s = sync()
        s.sync()
        gateway.alarms.clear()                                 // reboot wiped the OS alarms
        s.sync()                                               // what SystemEventReceiver does on BOOT_COMPLETED
        assertEquals(setOf(AlertKey(1, 1440), AlertKey(1, 0), AlertKey(2, 0)), gateway.alarms.keys)
        assertTrue(gateway.cancelled.isEmpty())
    }

    @Test fun rebootDoesNotRecreateAlertsForCompletedRemindersOrReplayPastOnes() = runTest {
        val open = reminder(1, 1440, 0)
        stored = listOf(open)
        val s = sync()
        s.sync()
        gateway.alarms.clear()
        stored = listOf(open.copy(isCompleted = true), testReminder(2, LocalDateTime.of(2026, 10, 20, 9, 0),
            advanceAlerts = listOf(AdvanceAlert(offsetMinutes = 0))))
        s.sync()
        assertTrue(gateway.alarms.isEmpty())
    }

    @Test fun timeZoneChangeMovesFloatingAlarmsToTheNewDeviceZone() = runTest {
        var zone: java.time.ZoneId = ZoneOffset.UTC
        stored = listOf(reminder(1, 0))
        val s = ScheduleSynchronizer({ stored }, gateway, registry, clock, { zone }, dispatcher = Dispatchers.Unconfined)
        s.sync()
        assertEquals(Instant.parse("2026-11-10T09:00:00Z"), gateway.alarms.getValue(AlertKey(1, 0)).triggerAt)
        zone = ZoneOffset.ofHours(3)                           // device moved to UTC+3 (e.g. Addis Ababa)
        s.sync()                                               // what TIMEZONE_CHANGED triggers
        assertEquals(Instant.parse("2026-11-10T06:00:00Z"), gateway.alarms.getValue(AlertKey(1, 0)).triggerAt)
        assertEquals(1, gateway.alarms.size)
    }

    @Test fun aNewAlarmThatPartiallySucceedsIsStillCleanedUpWhenTheReminderBecomesInactive() = runTest {
        // Brand-new reminder: its keys are NOT in the registry from an earlier run.
        val open = reminder(1, 1440, 0)
        stored = listOf(open)
        gateway.partialFailFor += AlertKey(1, 0)       // alarm is set, then the call reports failure
        val s = sync()
        val first = s.sync()
        assertEquals(1, first.failed)
        assertTrue(AlertKey(1, 0) in gateway.alarms.keys)   // the OS alarm really exists
        assertTrue(AlertKey(1, 0) in registry.keys)         // and the registry still tracks it

        // The reminder is completed; Room-derived candidates are unavailable (worst case).
        gateway.partialFailFor.clear()
        stored = listOf(open.copy(isCompleted = true))
        val second = s.sync()
        assertTrue(gateway.alarms.isEmpty())
        assertTrue(registry.keys.isEmpty())
        assertEquals(2, second.cancelled)
    }
}
