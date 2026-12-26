package com.notifyme.app.platform.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.notifyme.app.R

/**
 * Two channels so users can tune them separately in Android's notification settings:
 * advance alerts (before the deadline) and due-time alerts. Sound, vibration and importance are
 * channel settings: after creation only the USER can change them, and device volume, Do Not
 * Disturb and per-channel blocking always apply. Re-running this only refreshes the localized
 * names/descriptions, so it is safe to call whenever the language may have changed.
 */
object NotificationChannels {
    const val ADVANCE = "advance_alerts"
    const val DUE = "due_alerts"

    fun ensure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(ADVANCE, context.getString(R.string.channel_advance_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.channel_advance_desc)
                enableVibration(true)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(DUE, context.getString(R.string.channel_due_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.channel_due_desc)
                enableVibration(true)
            },
        )
    }
}
