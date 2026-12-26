package com.notifyme.app.domain.scheduling

import com.notifyme.app.domain.model.LegalKind
import com.notifyme.app.domain.model.MessageTone
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.domain.model.UserSettings

/** Which notification title applies. "SOON" = an advance alert, "NOW" = the at-due-time alert. */
enum class NotificationTitleKind {
    BILL_SOON, BILL_NOW,
    SUBSCRIPTION_SOON, SUBSCRIPTION_NOW,
    HEARING_SOON, HEARING_NOW,
    CLIENT_SOON, CLIENT_NOW,
    FILING_SOON, FILING_NOW,
    PREPARATION_SOON, PREPARATION_NOW,
    APPOINTMENT_SOON, APPOINTMENT_NOW,
    MEETING_SOON, MEETING_NOW,
    EVENT_SOON, EVENT_NOW,
    DUTY_SOON, DUTY_NOW,
}

fun notificationTitleKind(reminder: Reminder, offsetMinutes: Int): NotificationTitleKind {
    val now = offsetMinutes <= 0
    return when (reminder.type) {
        ReminderType.BILL -> if (now) NotificationTitleKind.BILL_NOW else NotificationTitleKind.BILL_SOON
        ReminderType.SUBSCRIPTION -> if (now) NotificationTitleKind.SUBSCRIPTION_NOW else NotificationTitleKind.SUBSCRIPTION_SOON
        ReminderType.LEGAL -> when (reminder.legal?.kind ?: LegalKind.HEARING) {
            LegalKind.HEARING -> if (now) NotificationTitleKind.HEARING_NOW else NotificationTitleKind.HEARING_SOON
            LegalKind.CLIENT_APPOINTMENT -> if (now) NotificationTitleKind.CLIENT_NOW else NotificationTitleKind.CLIENT_SOON
            LegalKind.FILING_DEADLINE -> if (now) NotificationTitleKind.FILING_NOW else NotificationTitleKind.FILING_SOON
            LegalKind.PREPARATION_TASK -> if (now) NotificationTitleKind.PREPARATION_NOW else NotificationTitleKind.PREPARATION_SOON
        }
        ReminderType.APPOINTMENT -> if (now) NotificationTitleKind.APPOINTMENT_NOW else NotificationTitleKind.APPOINTMENT_SOON
        ReminderType.COMMUNITY_MEETING -> if (now) NotificationTitleKind.MEETING_NOW else NotificationTitleKind.MEETING_SOON
        ReminderType.PERSONAL_EVENT -> if (now) NotificationTitleKind.EVENT_NOW else NotificationTitleKind.EVENT_SOON
        ReminderType.DUTY -> if (now) NotificationTitleKind.DUTY_NOW else NotificationTitleKind.DUTY_SOON
    }
}

/**
 * The tone of the greeting, or null when no greeting must be added: personalization is off, no
 * name is saved, or the tone is [MessageTone.OFF]. The tone shapes only the greeting.
 */
fun greetingTone(settings: UserSettings): MessageTone? =
    if (settings.personalizedMessages && settings.displayName.isNotBlank() && settings.tone != MessageTone.OFF) {
        settings.tone
    } else {
        null
    }
