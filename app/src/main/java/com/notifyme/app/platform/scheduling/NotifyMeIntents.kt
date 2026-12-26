package com.notifyme.app.platform.scheduling

import android.net.Uri
import com.notifyme.app.domain.scheduling.AlertKey

/** Intent constants shared by the alarm gateway, receivers and the notification tap action. */
object NotifyMeIntents {
    const val ACTION_ALERT = "com.notifyme.app.action.ALERT"
    const val EXTRA_REMINDER_ID = "com.notifyme.app.extra.REMINDER_ID"
    const val EXTRA_OFFSET_MINUTES = "com.notifyme.app.extra.OFFSET_MINUTES"
    const val EXTRA_TRIGGER_AT = "com.notifyme.app.extra.TRIGGER_AT"

    /** Sent by Android when the user grants/revokes exact-alarm access (API 31+). */
    const val ACTION_EXACT_ALARM_STATE_CHANGED =
        "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"

    /**
     * A PendingIntent is identified by its data URI, so one unique URI per alert makes re-scheduling
     * REPLACE the existing alarm (no duplicates) and lets us cancel exactly that alarm later.
     */
    fun alertUri(key: AlertKey): Uri = Uri.parse("notifyme://alert/${key.reminderId}/${key.offsetMinutes}")

    fun reminderUri(reminderId: Long): Uri = Uri.parse("notifyme://reminder/$reminderId")
}
