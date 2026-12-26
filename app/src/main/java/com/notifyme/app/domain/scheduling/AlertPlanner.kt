package com.notifyme.app.domain.scheduling

import com.notifyme.app.domain.model.DueTimeResolver
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderStatusClassifier
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * Stable identity of one alert: the reminder plus its offset. No two alerts of a reminder can share
 * an offset (enforced by the database), so this is unique, survives restarts and edits, and is used
 * to build the alarm's PendingIntent identity (so re-scheduling replaces instead of duplicating).
 */
data class AlertKey(val reminderId: Long, val offsetMinutes: Int) {
    fun serialize(): String = "$reminderId:$offsetMinutes"

    companion object {
        fun parse(value: String): AlertKey? {
            val parts = value.split(':')
            if (parts.size != 2) return null
            val id = parts[0].toLongOrNull() ?: return null
            val offset = parts[1].toIntOrNull() ?: return null
            return AlertKey(id, offset)
        }
    }
}

/** One alarm that should exist: when it fires and the deadline it is about. */
data class PlannedAlert(val key: AlertKey, val triggerAt: Instant, val dueAt: Instant)

/**
 * Pure alert-time calculation (no Android, injectable time), so every rule is unit tested.
 *
 * Rules:
 * - Only active reminders (not completed, not archived) are planned.
 * - trigger = due wall-clock time minus the offset, resolved in the reminder's effective zone.
 *   Subtracting in wall-clock time keeps "1 day before at 09:00" at 09:00 across DST changes.
 * - All-day reminders have no time of day, so alerts use [ALL_DAY_ALERT_TIME] on the due date.
 * - Alerts whose trigger time is not in the future are skipped. An overdue reminder therefore
 *   produces no alarms, and nothing is ever replayed for the past.
 * - Disabled alerts are ignored; duplicate offsets collapse into one.
 */
object AlertPlanner {

    val ALL_DAY_ALERT_TIME: LocalTime = LocalTime.of(9, 0)

    fun triggerAt(reminder: Reminder, offsetMinutes: Int, deviceZone: ZoneId): Instant {
        val zone = DueTimeResolver.effectiveZone(reminder.zonePolicy, reminder.zoneId, deviceZone)
        val reference = if (reminder.allDay) {
            reminder.dueLocal.toLocalDate().atTime(ALL_DAY_ALERT_TIME)
        } else {
            reminder.dueLocal
        }
        return reference.minusMinutes(offsetMinutes.toLong()).atZone(zone).toInstant()
    }

    fun isSchedulable(reminder: Reminder): Boolean =
        reminder.id > 0L && !reminder.isCompleted && !reminder.isArchived

    fun plan(reminder: Reminder, now: Instant, deviceZone: ZoneId): List<PlannedAlert> {
        if (!isSchedulable(reminder)) return emptyList()
        val dueAt = ReminderStatusClassifier.effectiveDueAt(reminder, deviceZone)
        return reminder.advanceAlerts
            .filter { it.enabled && it.offsetMinutes >= 0 }
            .distinctBy { it.offsetMinutes }
            .map { PlannedAlert(AlertKey(reminder.id, it.offsetMinutes), triggerAt(reminder, it.offsetMinutes, deviceZone), dueAt) }
            .filter { it.triggerAt.isAfter(now) }
    }

    fun plan(reminders: List<Reminder>, now: Instant, deviceZone: ZoneId): List<PlannedAlert> =
        reminders.flatMap { plan(it, now, deviceZone) }
            .sortedWith(compareBy({ it.triggerAt }, { it.key.reminderId }, { it.key.offsetMinutes }))
}
