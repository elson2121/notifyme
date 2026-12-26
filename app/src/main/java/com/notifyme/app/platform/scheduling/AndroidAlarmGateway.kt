package com.notifyme.app.platform.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.notifyme.app.domain.scheduling.AlarmGateway
import com.notifyme.app.domain.scheduling.AlarmMode
import com.notifyme.app.domain.scheduling.AlarmModePolicy
import com.notifyme.app.domain.scheduling.AlertKey
import com.notifyme.app.domain.scheduling.PlannedAlert

/**
 * Sets alarms with AlarmManager.
 *
 * Exact vs inexact (documented policy):
 * - Alerts less than a day before the deadline (including "at due time") are time-sensitive, so
 *   they use setExactAndAllowWhileIdle when Android allows exact alarms for the app.
 * - Alerts a day or more ahead do not need minute precision, so they always use the inexact
 *   setAndAllowWhileIdle (battery friendly; may be delayed).
 * - If exact access is missing or revoked, ALL alerts fall back to inexact and may arrive late.
 * Both still fire in Doze (idle) mode, but neither survives a force-stop, and some phone makers'
 * battery managers can delay or block them. The app cannot override those limits.
 */
class AndroidAlarmGateway(private val context: Context) : AlarmGateway {

    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    override fun schedule(alert: PlannedAlert) {
        val pending = pendingIntent(alert.key, alert.triggerAt.toEpochMilli(), create = true)
            ?: error("Could not create the alarm intent.")
        val triggerMillis = alert.triggerAt.toEpochMilli()
        if (AlarmModePolicy.choose(alert.key.offsetMinutes, canScheduleExact()) == AlarmMode.EXACT) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
                return
            } catch (e: SecurityException) {
                // Exact access was revoked a moment ago: use the inexact alarm instead.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
    }

    override fun cancel(key: AlertKey) {
        pendingIntent(key, triggerMillis = 0L, create = false)?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    /** True when an alarm for this alert currently exists (used by tests and diagnostics). */
    fun isScheduled(key: AlertKey): Boolean = pendingIntent(key, 0L, create = false) != null

    private fun pendingIntent(key: AlertKey, triggerMillis: Long, create: Boolean): PendingIntent? {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(NotifyMeIntents.ACTION_ALERT)
            .setData(NotifyMeIntents.alertUri(key))
        if (create) {
            intent.putExtra(NotifyMeIntents.EXTRA_REMINDER_ID, key.reminderId)
                .putExtra(NotifyMeIntents.EXTRA_OFFSET_MINUTES, key.offsetMinutes)
                .putExtra(NotifyMeIntents.EXTRA_TRIGGER_AT, triggerMillis)
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or
            if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, 0, intent, flags)
    }
}
