package com.notifyme.app.domain.scheduling

import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.UserSettings

/** Sets or removes one OS alarm. Implementations must be idempotent per [AlertKey]. */
interface AlarmGateway {
    fun schedule(alert: PlannedAlert)
    fun cancel(key: AlertKey)
}

/**
 * Remembers which alarms THIS app believes it scheduled, so obsolete ones can be cancelled.
 * It is a cache, not data: Room is the source of truth and the registry can be rebuilt/lost.
 */
interface ScheduleRegistry {
    fun load(): Set<AlertKey>
    fun save(keys: Set<AlertKey>)
}

/** Removes notifications already shown for a reminder (e.g. after it is completed). */
interface NotificationDismisser {
    fun dismiss(reminderId: Long)
}

/** Shows the notification. Returns false when notifications are disabled/blocked (no crash). */
interface ReminderAlertNotifier {
    fun notify(reminder: Reminder, offsetMinutes: Int, settings: UserSettings): Boolean
}
