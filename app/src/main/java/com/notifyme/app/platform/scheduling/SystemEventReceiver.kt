package com.notifyme.app.platform.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.notifyme.app.NotifyMeApplication
import kotlinx.coroutines.launch

/**
 * Rebuilds the alarms from Room after events that clear or invalidate them:
 * - BOOT_COMPLETED: alarms are lost on reboot. This fires after the user unlocks the phone,
 *   because the database lives in credential-protected storage. Nothing can be delivered while
 *   the phone is off, and alerts that came due during that time are NOT replayed.
 * - MY_PACKAGE_REPLACED: alarms are cleared when the app is updated.
 * - TIMEZONE_CHANGED / TIME_SET: cached deadlines are re-derived for the new zone/clock first.
 * - Exact-alarm permission changes: re-schedule with the right alarm type.
 * Android does not send these to a force-stopped app until the user opens it again.
 */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as NotifyMeApplication
        val pending = goAsync()
        app.applicationScope.launch {
            try {
                when (action) {
                    Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED ->
                        app.container.reminderRepository.refreshDueTimes() // also re-syncs alarms
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED,
                    NotifyMeIntents.ACTION_EXACT_ALARM_STATE_CHANGED ->
                        app.container.scheduleSynchronizer.sync()
                }
            } catch (e: Exception) {
                // Reconciled again on the next app start or edit.
            } finally {
                pending.finish()
            }
        }
    }
}
