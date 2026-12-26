package com.notifyme.app.platform.notification

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.notifyme.app.MainActivity
import com.notifyme.app.R
import com.notifyme.app.domain.model.MessageTone
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.UserSettings
import com.notifyme.app.domain.scheduling.NotificationDismisser
import com.notifyme.app.domain.scheduling.NotificationTitleKind
import com.notifyme.app.domain.scheduling.ReminderAlertNotifier
import com.notifyme.app.domain.scheduling.greetingTone
import com.notifyme.app.domain.scheduling.notificationTitleKind
import com.notifyme.app.platform.scheduling.NotifyMeIntents
import com.notifyme.app.ui.common.OffsetUnit
import com.notifyme.app.ui.common.describeOffset

/**
 * Builds and shows reminder notifications.
 *
 * Privacy: the notification always shows the reminder TITLE and timing in the unlocked shade, but
 * never the case reference, client or court (those are not used at all). When "hide details on the
 * lock screen" is on (default), the lock screen shows only a generic public version.
 */
class ReminderNotificationPoster(private val context: Context) : ReminderAlertNotifier, NotificationDismisser {

    @SuppressLint("MissingPermission") // guarded by areNotificationsEnabled() below
    override fun notify(reminder: Reminder, offsetMinutes: Int, settings: UserSettings): Boolean {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false // permission denied or app-level block
        NotificationChannels.ensure(context)

        val channelId = if (offsetMinutes <= 0) NotificationChannels.DUE else NotificationChannels.ADVANCE
        val title = context.getString(titleRes(notificationTitleKind(reminder, offsetMinutes)))
        val greeting = greetingTone(settings)?.let { greeting(it, settings.displayName.trim()) }.orEmpty()
        val base = context.getString(R.string.notif_body, reminder.title, timingText(offsetMinutes))
        val body = if (greeting.isEmpty()) base else "$greeting $base"

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(tapIntent(reminder.id))

        if (settings.hideDetailsOnLockScreen) {
            val publicVersion = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_stat_notify)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(context.getString(R.string.notif_public_text))
                .build()
            builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(publicVersion)
        } else {
            builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        }

        manager.notify(tagFor(reminder.id, offsetMinutes), 0, builder.build())
        return true
    }

    override fun dismiss(reminderId: Long) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val prefix = "reminder-$reminderId:"
        manager.activeNotifications
            .filter { it.tag?.startsWith(prefix) == true }
            .forEach { manager.cancel(it.tag, it.id) }
    }

    private fun tapIntent(reminderId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setData(NotifyMeIntents.reminderUri(reminderId))
            .putExtra(NotifyMeIntents.EXTRA_REMINDER_ID, reminderId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun greeting(tone: MessageTone, name: String): String {
        val res = when (tone) {
            MessageTone.FRIENDLY -> R.string.notif_greeting_friendly
            MessageTone.CALM -> R.string.notif_greeting_calm
            MessageTone.PROFESSIONAL -> R.string.notif_greeting_professional
            MessageTone.LIGHTLY_PLAYFUL -> R.string.notif_greeting_playful
            MessageTone.OFF -> return ""
        }
        return context.getString(res, name)
    }

    private fun timingText(offsetMinutes: Int): String {
        val (unit, count) = describeOffset(offsetMinutes)
        val resources = context.resources
        return when (unit) {
            OffsetUnit.AT_DUE -> context.getString(R.string.notif_due_now)
            OffsetUnit.DAYS -> resources.getQuantityString(R.plurals.notif_due_days, count, count)
            OffsetUnit.HOURS -> resources.getQuantityString(R.plurals.notif_due_hours, count, count)
            OffsetUnit.MINUTES -> resources.getQuantityString(R.plurals.notif_due_minutes, count, count)
        }
    }

    private fun titleRes(kind: NotificationTitleKind): Int = when (kind) {
        NotificationTitleKind.BILL_SOON -> R.string.notif_title_bill_soon
        NotificationTitleKind.BILL_NOW -> R.string.notif_title_bill_now
        NotificationTitleKind.SUBSCRIPTION_SOON -> R.string.notif_title_subscription_soon
        NotificationTitleKind.SUBSCRIPTION_NOW -> R.string.notif_title_subscription_now
        NotificationTitleKind.HEARING_SOON -> R.string.notif_title_hearing_soon
        NotificationTitleKind.HEARING_NOW -> R.string.notif_title_hearing_now
        NotificationTitleKind.CLIENT_SOON -> R.string.notif_title_client_soon
        NotificationTitleKind.CLIENT_NOW -> R.string.notif_title_client_now
        NotificationTitleKind.FILING_SOON -> R.string.notif_title_filing_soon
        NotificationTitleKind.FILING_NOW -> R.string.notif_title_filing_now
        NotificationTitleKind.PREPARATION_SOON -> R.string.notif_title_preparation_soon
        NotificationTitleKind.PREPARATION_NOW -> R.string.notif_title_preparation_now
        NotificationTitleKind.APPOINTMENT_SOON -> R.string.notif_title_appointment_soon
        NotificationTitleKind.APPOINTMENT_NOW -> R.string.notif_title_appointment_now
        NotificationTitleKind.MEETING_SOON -> R.string.notif_title_meeting_soon
        NotificationTitleKind.MEETING_NOW -> R.string.notif_title_meeting_now
        NotificationTitleKind.EVENT_SOON -> R.string.notif_title_event_soon
        NotificationTitleKind.EVENT_NOW -> R.string.notif_title_event_now
        NotificationTitleKind.DUTY_SOON -> R.string.notif_title_duty_soon
        NotificationTitleKind.DUTY_NOW -> R.string.notif_title_duty_now
    }

    companion object {
        /** Unique per alert: lets us replace the same alert and dismiss all of a reminder's alerts. */
        fun tagFor(reminderId: Long, offsetMinutes: Int) = "reminder-$reminderId:$offsetMinutes"
    }
}
