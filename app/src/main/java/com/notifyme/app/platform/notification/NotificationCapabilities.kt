package com.notifyme.app.platform.notification

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/** Read-only checks of what Android currently allows, plus the system screens to change it. */
class NotificationCapabilities(private val context: Context) {

    /** False when POST_NOTIFICATIONS is denied (Android 13+) or notifications are blocked for the app. */
    fun notificationsEnabled(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /**
     * True when notifications are on for the app but the USER has switched off one of our channels
     * in Android's settings (Android then silently drops that channel's notifications). We respect
     * that choice and only report it.
     */
    fun anyChannelBlocked(): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return listOf(NotificationChannels.ADVANCE, NotificationChannels.DUE).any { id ->
            manager.getNotificationChannel(id)?.importance == NotificationManager.IMPORTANCE_NONE
        }
    }

    /** Always true below Android 12. From Android 12 the user/system may withhold exact alarms. */
    fun exactAlarmsAllowed(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun notificationSettingsIntent(): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    fun exactAlarmSettingsIntent(): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
        } else {
            null
        }

    fun batterySettingsIntent(): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}
