package com.notifyme.app.scheduling

import com.notifyme.app.domain.model.AdvanceAlert
import com.notifyme.app.domain.model.ZonePolicy
import com.notifyme.app.domain.scheduling.AlarmMode
import com.notifyme.app.domain.scheduling.AlarmModePolicy
import com.notifyme.app.domain.scheduling.AlertKey
import com.notifyme.app.domain.scheduling.AlertPlanner
import com.notifyme.app.testutil.testReminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class AlertPlannerTest {
    private val utc = ZoneId.of("UTC")
    private val now = Instant.parse("2026-10-22T10:00:00Z")
    private val week = 10080
    private val day = 1440

    private fun alerts(vararg offsets: Int) = offsets.map { AdvanceAlert(offsetMinutes = it) }
    private fun reminder(id: Long = 1, due: LocalDateTime, vararg offsets: Int) =
        testReminder(id, due, advanceAlerts = alerts(*offsets))

    @Test fun multipleAlertsAreCalculatedFromTheSavedDueDateAndTime() {
        val plan = AlertPlanner.plan(reminder(1, LocalDateTime.of(2026, 11, 10, 9, 0), week, day, 0), now, utc)
        assertEquals(
            listOf("2026-11-03T09:00:00Z", "2026-11-09T09:00:00Z", "2026-11-10T09:00:00Z").map(Instant::parse),
            plan.map { it.triggerAt },
        )
        assertEquals(listOf(week, day, 0), plan.map { it.key.offsetMinutes })
        assertTrue(plan.all { it.dueAt == Instant.parse("2026-11-10T09:00:00Z") })
    }

    @Test fun alertsInThePastAreSkippedNotReplayed() {
        // Due in 3 days: the 7-day-before alert is already past.
        val plan = AlertPlanner.plan(reminder(1, LocalDateTime.of(2026, 10, 25, 9, 0), week, day, 0), now, utc)
        assertEquals(listOf(day, 0), plan.map { it.key.offsetMinutes })
    }

    @Test fun overdueReminderProducesNoAlarmsAtAll() =
        assertTrue(AlertPlanner.plan(reminder(1, LocalDateTime.of(2026, 10, 1, 9, 0), week, day, 0), now, utc).isEmpty())

    @Test fun aTriggerExactlyNowIsNotScheduled() =
        assertTrue(AlertPlanner.plan(reminder(1, LocalDateTime.of(2026, 10, 22, 10, 0), 0), now, utc).isEmpty())

    @Test fun completedArchivedAndUnsavedRemindersAreNeverPlanned() {
        val due = LocalDateTime.of(2026, 11, 10, 9, 0)
        assertTrue(AlertPlanner.plan(testReminder(1, due, isCompleted = true, advanceAlerts = alerts(0)), now, utc).isEmpty())
        assertTrue(AlertPlanner.plan(testReminder(1, due, isArchived = true, advanceAlerts = alerts(0)), now, utc).isEmpty())
        assertTrue(AlertPlanner.plan(reminder(0, due, 0), now, utc).isEmpty())
    }

    @Test fun disabledAndDuplicateAlertsAreIgnored() {
        val r = testReminder(
            1, LocalDateTime.of(2026, 11, 10, 9, 0),
            advanceAlerts = listOf(AdvanceAlert(1, day, enabled = false), AdvanceAlert(2, 0), AdvanceAlert(3, 0)),
        )
        assertEquals(listOf(0), AlertPlanner.plan(r, now, utc).map { it.key.offsetMinutes })
    }

    @Test fun reminderWithNoAlertsStaysSilent() =
        assertTrue(AlertPlanner.plan(reminder(1, LocalDateTime.of(2026, 11, 10, 9, 0)), now, utc).isEmpty())

    @Test fun allDayRemindersAlertAtNineInTheMorning() {
        val r = testReminder(1, LocalDateTime.of(2026, 11, 10, 0, 0), allDay = true, advanceAlerts = alerts(day, 0))
        assertEquals(
            listOf("2026-11-09T09:00:00Z", "2026-11-10T09:00:00Z").map(Instant::parse),
            AlertPlanner.plan(r, now, utc).map { it.triggerAt },
        )
    }

    @Test fun fixedZoneUsesStoredZoneAndFloatingUsesDeviceZone() {
        val addis = ZoneId.of("Africa/Addis_Ababa")
        val due = LocalDateTime.of(2026, 11, 10, 9, 0)
        val fixed = testReminder(1, due, zoneId = addis, zonePolicy = ZonePolicy.FIXED, advanceAlerts = alerts(0))
        val floating = fixed.copy(zonePolicy = ZonePolicy.FLOATING)
        assertEquals(Instant.parse("2026-11-10T06:00:00Z"), AlertPlanner.plan(fixed, now, utc).single().triggerAt)
        assertEquals(Instant.parse("2026-11-10T09:00:00Z"), AlertPlanner.plan(floating, now, utc).single().triggerAt)
        // The same wall-clock reminder moves with the device when the user travels.
        assertEquals(Instant.parse("2026-11-10T06:00:00Z"), AlertPlanner.plan(floating, now, addis).single().triggerAt)
    }

    @Test fun daysBeforeKeepTheWallClockTimeAcrossDaylightSaving() {
        val ny = ZoneId.of("America/New_York")
        // US clocks spring forward on 2027-03-14. Due Mar 15 09:00 EDT; "2 days before" is Mar 13 09:00 EST.
        val r = testReminder(1, LocalDateTime.of(2027, 3, 15, 9, 0), zoneId = ny, zonePolicy = ZonePolicy.FIXED, advanceAlerts = alerts(2 * day))
        assertEquals(Instant.parse("2027-03-13T14:00:00Z"), AlertPlanner.triggerAt(r, 2 * day, utc)) // 09:00 EST, not 08:00
    }

    @Test fun aTimeInsideTheSpringForwardGapShiftsForwardInsteadOfFailing() {
        val ny = ZoneId.of("America/New_York")
        val r = testReminder(1, LocalDateTime.of(2027, 3, 14, 2, 30), zoneId = ny, zonePolicy = ZonePolicy.FIXED, advanceAlerts = alerts(0))
        assertEquals(Instant.parse("2027-03-14T07:30:00Z"), AlertPlanner.triggerAt(r, 0, utc)) // 03:30 EDT
    }

    @Test fun planAcrossRemindersIsSortedByTriggerTime() {
        val a = reminder(1, LocalDateTime.of(2026, 11, 20, 9, 0), 0)
        val b = reminder(2, LocalDateTime.of(2026, 11, 10, 9, 0), 0)
        assertEquals(listOf(2L, 1L), AlertPlanner.plan(listOf(a, b), now, utc).map { it.key.reminderId })
    }

    @Test fun alertKeysAreUniquePerReminderAndOffsetAndRoundTrip() {
        val keys = listOf(AlertKey(1, 0), AlertKey(1, 1440), AlertKey(2, 0), AlertKey(12, 0), AlertKey(1, 20))
        assertEquals(keys.size, keys.map { it.serialize() }.toSet().size)
        keys.forEach { assertEquals(it, AlertKey.parse(it.serialize())) }
        assertNull(AlertKey.parse("garbage"))
        assertNull(AlertKey.parse("1:2:3"))
    }

    @Test fun exactAlarmsOnlyForTimeSensitiveAlertsAndOnlyWhenAllowed() {
        assertEquals(AlarmMode.EXACT, AlarmModePolicy.choose(0, exactAllowed = true))
        assertEquals(AlarmMode.EXACT, AlarmModePolicy.choose(120, exactAllowed = true))
        assertEquals(AlarmMode.INEXACT, AlarmModePolicy.choose(1440, exactAllowed = true))
        assertEquals(AlarmMode.INEXACT, AlarmModePolicy.choose(10080, exactAllowed = true))
        // Permission denied / revoked: everything falls back to inexact.
        assertEquals(AlarmMode.INEXACT, AlarmModePolicy.choose(0, exactAllowed = false))
    }
}
