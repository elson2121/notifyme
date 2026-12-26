package com.notifyme.app.platform.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.notifyme.app.NotifyMeApplication
import com.notifyme.app.domain.scheduling.AlertKey
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * Receives a fired alarm. It does almost nothing itself: the work (re-checking Room, showing the
 * notification, scheduling the next alarm) runs asynchronously via goAsync() so the receiver
 * returns quickly. Nothing here may throw: a bad or obsolete alarm is simply ignored.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NotifyMeIntents.ACTION_ALERT) return
        val reminderId = intent.getLongExtra(NotifyMeIntents.EXTRA_REMINDER_ID, -1L)
        val offset = intent.getIntExtra(NotifyMeIntents.EXTRA_OFFSET_MINUTES, Int.MIN_VALUE)
        val triggerAt = intent.getLongExtra(NotifyMeIntents.EXTRA_TRIGGER_AT, -1L)
        if (reminderId <= 0L || offset == Int.MIN_VALUE || triggerAt < 0L) return

        val app = context.applicationContext as NotifyMeApplication
        val pending = goAsync()
        app.applicationScope.launch {
            try {
                app.container.alertDelivery.deliver(AlertKey(reminderId, offset), Instant.ofEpochMilli(triggerAt))
            } catch (e: Exception) {
                // Never crash from a receiver; the next reconcile repairs the schedule.
            } finally {
                pending.finish()
            }
        }
    }
}
