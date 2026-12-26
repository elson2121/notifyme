package com.notifyme.app.domain.model

import java.time.Instant
import java.time.ZoneId

/** Urgency of a reminder, always computed from its dates and completion state (never stored). */
enum class ReminderStatus { OVERDUE, DUE_TODAY, UPCOMING, SNOOZED, COMPLETED }

/** Home list filters. ALL = every pending (not completed, not archived) reminder. */
enum class ReminderFilter { ALL, UPCOMING, TODAY, OVERDUE, COMPLETED, ARCHIVED }

/** Which statuses each filter shows. Snoozed items are pending, so they appear under Upcoming. */
fun ReminderFilter.includes(status: ReminderStatus): Boolean = when (this) {
    ReminderFilter.ALL -> status != ReminderStatus.COMPLETED
    ReminderFilter.UPCOMING -> status == ReminderStatus.UPCOMING || status == ReminderStatus.SNOOZED
    ReminderFilter.TODAY -> status == ReminderStatus.DUE_TODAY
    ReminderFilter.OVERDUE -> status == ReminderStatus.OVERDUE
    ReminderFilter.COMPLETED -> status == ReminderStatus.COMPLETED
    // Archived reminders are listed separately (not by status), so no pending status matches.
    ReminderFilter.ARCHIVED -> false
}

object ReminderStatusClassifier {

    /** Deadline resolved in the CURRENT device zone (so it stays right after a zone change). */
    fun effectiveDueAt(reminder: Reminder, deviceZone: ZoneId): Instant =
        DueTimeResolver.resolve(
            dueLocal = reminder.dueLocal,
            allDay = reminder.allDay,
            policy = reminder.zonePolicy,
            storedZone = reminder.zoneId,
            deviceZone = deviceZone,
        )

    /**
     * Precedence: COMPLETED > SNOOZED (snooze still in the future) > OVERDUE (deadline passed) >
     * DUE_TODAY (deadline later today, device zone) > UPCOMING. A timed reminder earlier today
     * that has already passed is therefore OVERDUE, never DUE_TODAY; an all-day reminder for today
     * is DUE_TODAY until the day ends.
     */
    fun classify(reminder: Reminder, now: Instant, deviceZone: ZoneId): ReminderStatus {
        if (reminder.isCompleted) return ReminderStatus.COMPLETED
        val snoozedUntil = reminder.snoozedUntil
        if (snoozedUntil != null && snoozedUntil.isAfter(now)) return ReminderStatus.SNOOZED
        val dueAt = effectiveDueAt(reminder, deviceZone)
        if (dueAt.isBefore(now)) return ReminderStatus.OVERDUE
        val startOfTomorrow = now.atZone(deviceZone).toLocalDate().plusDays(1)
            .atStartOfDay(deviceZone).toInstant()
        return if (dueAt.isBefore(startOfTomorrow)) ReminderStatus.DUE_TODAY else ReminderStatus.UPCOMING
    }
}
