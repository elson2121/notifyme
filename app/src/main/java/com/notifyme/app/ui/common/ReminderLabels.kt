package com.notifyme.app.ui.common

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.notifyme.app.R
import com.notifyme.app.domain.model.BillKind
import com.notifyme.app.domain.model.LegalKind
import com.notifyme.app.domain.model.Recurrence
import com.notifyme.app.domain.model.RecurrenceUnit
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderFilter
import com.notifyme.app.domain.model.ReminderStatus
import com.notifyme.app.domain.model.ReminderType
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

@StringRes
fun ReminderType.labelRes(): Int = when (this) {
    ReminderType.BILL -> R.string.type_bill
    ReminderType.SUBSCRIPTION -> R.string.type_subscription
    ReminderType.PERSONAL_EVENT -> R.string.type_personal_event
    ReminderType.COMMUNITY_MEETING -> R.string.type_community_meeting
    ReminderType.DUTY -> R.string.type_duty
    ReminderType.APPOINTMENT -> R.string.type_appointment
    ReminderType.LEGAL -> R.string.type_legal
}

@StringRes
fun BillKind.labelRes(): Int = when (this) {
    BillKind.ELECTRICITY -> R.string.bill_electricity
    BillKind.WATER -> R.string.bill_water
    BillKind.INTERNET -> R.string.bill_internet
    BillKind.RENT -> R.string.bill_rent
    BillKind.OTHER -> R.string.bill_other
}

@StringRes
fun LegalKind.labelRes(): Int = when (this) {
    LegalKind.HEARING -> R.string.legal_hearing
    LegalKind.CLIENT_APPOINTMENT -> R.string.legal_client_appointment
    LegalKind.FILING_DEADLINE -> R.string.legal_filing_deadline
    LegalKind.PREPARATION_TASK -> R.string.legal_preparation_task
}

@StringRes
fun ReminderFilter.labelRes(): Int = when (this) {
    ReminderFilter.ALL -> R.string.filter_all
    ReminderFilter.UPCOMING -> R.string.filter_upcoming
    ReminderFilter.TODAY -> R.string.filter_today
    ReminderFilter.OVERDUE -> R.string.filter_overdue
    ReminderFilter.COMPLETED -> R.string.filter_completed
    ReminderFilter.ARCHIVED -> R.string.filter_archived
}

@StringRes
fun ReminderStatus.labelRes(): Int = when (this) {
    ReminderStatus.OVERDUE -> R.string.status_overdue
    ReminderStatus.DUE_TODAY -> R.string.status_due_today
    ReminderStatus.UPCOMING -> R.string.status_upcoming
    ReminderStatus.SNOOZED -> R.string.status_snoozed
    ReminderStatus.COMPLETED -> R.string.status_completed
}

/** Every status has both an icon and a text label, so urgency never relies on color alone. */
fun ReminderStatus.icon(): ImageVector = when (this) {
    ReminderStatus.OVERDUE -> Icons.Filled.Warning
    ReminderStatus.DUE_TODAY -> Icons.Filled.Notifications
    ReminderStatus.UPCOMING -> Icons.Filled.DateRange
    ReminderStatus.SNOOZED -> Icons.Filled.Refresh
    ReminderStatus.COMPLETED -> Icons.Filled.CheckCircle
}

@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
fun quantityString(@PluralsRes id: Int, count: Int): String =
    LocalContext.current.resources.getQuantityString(id, count, count)

/** "Bill · Electricity", "Legal · Court hearing", "Appointment". No sensitive fields. */
@Composable
fun reminderTypeLine(reminder: Reminder): String {
    val type = stringResource(reminder.type.labelRes())
    val billKind = reminder.billKind
    val legal = reminder.legal
    val kind = when {
        billKind != null -> stringResource(billKind.labelRes())
        legal != null -> stringResource(legal.kind.labelRes())
        else -> null
    }
    return if (kind == null) type else stringResource(R.string.type_with_kind, type, kind)
}

@Composable
fun recurrenceText(recurrence: Recurrence): String {
    val plural = when (recurrence.unit) {
        RecurrenceUnit.DAY -> R.plurals.recurrence_days
        RecurrenceUnit.WEEK -> R.plurals.recurrence_weeks
        RecurrenceUnit.MONTH -> R.plurals.recurrence_months
        RecurrenceUnit.YEAR -> R.plurals.recurrence_years
    }
    return quantityString(plural, recurrence.interval)
}

/** Wall-clock due text chosen by the user, e.g. "Oct 22, 2026, 9:00 AM" or "... (all day)". */
@Composable
fun dueText(reminder: Reminder): String {
    val locale = currentLocale()
    val date = formatDate(reminder.dueLocal.toLocalDate(), locale)
    return if (reminder.allDay) {
        stringResource(R.string.due_all_day, date)
    } else {
        stringResource(R.string.date_time_format, date, formatTime(reminder.dueLocal.toLocalTime(), locale))
    }
}

@Composable
fun instantText(instant: Instant, zone: ZoneId): String {
    val locale = currentLocale()
    val local = instant.atZone(zone)
    return stringResource(
        R.string.date_time_format,
        formatDate(local.toLocalDate(), locale),
        formatTime(local.toLocalTime(), locale),
    )
}

@Composable
fun alertOffsetText(offsetMinutes: Int): String {
    val (unit, count) = describeOffset(offsetMinutes)
    return when (unit) {
        OffsetUnit.AT_DUE -> stringResource(R.string.alert_at_due)
        OffsetUnit.DAYS -> quantityString(R.plurals.alert_days_before, count)
        OffsetUnit.HOURS -> quantityString(R.plurals.alert_hours_before, count)
        OffsetUnit.MINUTES -> quantityString(R.plurals.alert_minutes_before, count)
    }
}
