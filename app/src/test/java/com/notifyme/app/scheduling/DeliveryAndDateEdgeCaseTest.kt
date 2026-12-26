package com.notifyme.app.scheduling

import com.notifyme.app.domain.model.AdvanceAlert
import com.notifyme.app.domain.model.Recurrence
import com.notifyme.app.domain.model.RecurrenceUnit
import com.notifyme.app.domain.model.ZonePolicy
import com.notifyme.app.domain.scheduling.AlertDelivery
import com.notifyme.app.domain.scheduling.AlertKey
import com.notifyme.app.domain.scheduling.AlertPlanner
import com.notifyme.app.domain.scheduling.DeliveryOutcome
import com.notifyme.app.domain.scheduling.RecurrenceCalculator
import com.notifyme.app.domain.scheduling.ScheduleSynchronizer
import com.notifyme.app.testutil.FakeAlarmGateway
import com.notifyme.app.testutil.FakeNotifier
import com.notifyme.app.testutil.FakeReminderRepository
import com.notifyme.app.testutil.FakeScheduleRegistry
import com.notifyme.app.testutil.FakeSettingsRepository
import com.notifyme.app.testutil.testReminder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** JVM unit tests with fixed clocks and explicit zones. Not device tests. */
class DeliveryAndDateEdgeCaseTest {
    private val utc = ZoneId.of("UTC")
    private val now = Instant.parse("2026-10-22T10:00:00Z")
    private fun alerts(vararg o: Int) = o.map { AdvanceAlert(offsetMinutes = it) }
    private fun at(y: Int, m: Int, d: Int, h: Int = 9, min: Int = 0) = LocalDateTime.of(y, m, d, h, min)

    // ---- delivery robustness ----

    @Test fun aThrowingNotifierIsReportedAsFailedAndTheScheduleIsStillReconciled() = runTest {
        val due = at(2026, 11, 10)
        val repo = FakeReminderRepository(listOf(testReminder(1, due, advanceAlerts = alerts(1440, 0))))
        val gateway = FakeAlarmGateway()
        val notifier = FakeNotifier().apply { throwOnNotify = true }
        val fired = Instant.parse("2026-11-09T09:00:00Z")
        val clock = Clock.fixed(fired, ZoneOffset.UTC)
        val sync = ScheduleSynchronizer({ repo.getAllActive() }, gateway, FakeScheduleRegistry(), clock, { ZoneOffset.UTC }, dispatcher = Dispatchers.Unconfined)
        val delivery = AlertDelivery(repo, FakeSettingsRepository(), notifier, sync, clock) { ZoneOffset.UTC }
        assertEquals(DeliveryOutcome.FAILED, delivery.deliver(AlertKey(1, 1440), fired))
        assertEquals(setOf(AlertKey(1, 0)), gateway.alarms.keys) // later alert still scheduled
    }

    // ---- midnight, DST, zones, same-time alerts ----

    @Test fun reminderJustAfterMidnightAlertsOnThePreviousDay() {
        val plan = AlertPlanner.plan(testReminder(1, at(2026, 11, 10, 0, 5), advanceAlerts = alerts(1440, 0)), now, utc)
        assertEquals(listOf("2026-11-09T00:05:00Z", "2026-11-10T00:05:00Z").map(Instant::parse), plan.map { it.triggerAt })
    }

    @Test fun reminderAtOneMinuteToMidnightKeepsItsOwnDay() {
        val plan = AlertPlanner.plan(testReminder(1, at(2026, 11, 10, 23, 59), advanceAlerts = alerts(0)), now, utc)
        assertEquals(Instant.parse("2026-11-10T23:59:00Z"), plan.single().triggerAt)
    }

    @Test fun twoAlertsThatLandOnTheSameInstantStayDistinctAndSorted() {
        // 1 day before 09:00 == 1440 min; a custom 1440 duplicate collapses, 60/0 stay separate.
        val plan = AlertPlanner.plan(testReminder(1, at(2026, 11, 10), advanceAlerts = alerts(1440, 1440, 60, 0)), now, utc)
        assertEquals(listOf(1440, 60, 0), plan.map { it.key.offsetMinutes })
        assertEquals(plan.size, plan.map { it.key }.toSet().size)
    }

    @Test fun fixedZoneReminderIgnoresDeviceZoneChanges() {
        val r = testReminder(1, at(2026, 11, 10), zoneId = ZoneId.of("Africa/Addis_Ababa"), zonePolicy = ZonePolicy.FIXED, advanceAlerts = alerts(0))
        val inUtc = AlertPlanner.plan(r, now, utc).single().triggerAt
        val inNy = AlertPlanner.plan(r, now, ZoneId.of("America/New_York")).single().triggerAt
        assertEquals(inUtc, inNy)
        assertEquals(Instant.parse("2026-11-10T06:00:00Z"), inUtc)
    }

    @Test fun fallBackOverlapResolvesToTheEarlierOffsetAndSchedulesOnce() {
        val ny = ZoneId.of("America/New_York")
        // 2026-11-01 01:30 happens twice in New York; java.time picks the first (EDT, UTC-4).
        val plan = AlertPlanner.plan(testReminder(1, at(2026, 11, 1, 1, 30), advanceAlerts = alerts(0)), now, ny)
        assertEquals(1, plan.size)
        assertEquals(Instant.parse("2026-11-01T05:30:00Z"), plan.single().triggerAt)
    }

    @Test fun clockMovedForwardPastAnAlertDropsItWithoutReplay() {
        val r = testReminder(1, at(2026, 11, 10), advanceAlerts = alerts(1440, 0))
        val later = Instant.parse("2026-11-09T12:00:00Z") // clock jumped past the 1-day alert
        assertEquals(listOf(0), AlertPlanner.plan(r, later, utc).map { it.key.offsetMinutes })
    }

    @Test fun clockMovedBackwardBringsEarlierAlertsBack() {
        val r = testReminder(1, at(2026, 11, 10), advanceAlerts = alerts(1440, 0))
        val earlier = Instant.parse("2026-11-01T00:00:00Z")
        assertEquals(listOf(1440, 0), AlertPlanner.plan(r, earlier, utc).map { it.key.offsetMinutes })
    }

    @Test fun pastDueDateProducesNoAlarmsForAnyOffset() {
        assertTrue(AlertPlanner.plan(testReminder(1, at(2026, 10, 1), advanceAlerts = alerts(10080, 1440, 0)), now, utc).isEmpty())
    }

    // ---- recurrence edge cases (existing rules, not new ones) ----

    @Test fun yearlyFeb29ReturnsToFeb29InTheNextLeapYear() {
        val rule = Recurrence(RecurrenceUnit.YEAR, 1, anchorDay = 29)
        var d = at(2028, 2, 29)
        d = RecurrenceCalculator.nextAfter(d, rule)!!
        assertEquals(at(2029, 2, 28), d)
        repeat(2) { d = RecurrenceCalculator.nextAfter(d, rule)!! }
        assertEquals(at(2031, 2, 28), d)
        d = RecurrenceCalculator.nextAfter(d, rule)!!
        assertEquals(at(2032, 2, 29), d)
    }

    @Test fun recurrenceNearMidnightKeepsTheTimeOfDay() {
        val rule = Recurrence(RecurrenceUnit.DAY, 1)
        assertEquals(at(2026, 12, 1, 0, 5), RecurrenceCalculator.nextAfter(at(2026, 11, 30, 0, 5), rule))
        assertEquals(at(2026, 12, 1, 23, 59), RecurrenceCalculator.nextAfter(at(2026, 11, 30, 23, 59), rule))
    }

    @Test fun completingAfterTheEndDateFinishesTheSeries() {
        val rule = Recurrence(RecurrenceUnit.MONTH, 1, LocalDate.of(2026, 12, 15), 15)
        assertEquals(at(2026, 12, 15), RecurrenceCalculator.nextAfter(at(2026, 11, 15), rule))
        assertNull(RecurrenceCalculator.nextAfter(at(2026, 12, 15), rule))
    }

    @Test fun lateCompletionSkipsMissedOccurrencesInsteadOfCreatingAnOverdueChain() {
        val rule = Recurrence(RecurrenceUnit.WEEK, 1)
        val next = RecurrenceCalculator.nextAfter(at(2026, 9, 1), rule, notBefore = at(2026, 10, 22, 10))
        assertEquals(at(2026, 10, 27), next)
    }

    @Test fun anAdvancedRecurringReminderGetsFreshAlertsForItsNextOccurrence() {
        val rule = Recurrence(RecurrenceUnit.MONTH, 1, anchorDay = 31)
        val next = RecurrenceCalculator.nextAfter(at(2026, 10, 31), rule)!!   // Nov 30
        val plan = AlertPlanner.plan(testReminder(1, next, recurrence = rule, advanceAlerts = alerts(1440, 0)), now, utc)
        assertEquals(listOf("2026-11-29T09:00:00Z", "2026-11-30T09:00:00Z").map(Instant::parse), plan.map { it.triggerAt })
    }
}
