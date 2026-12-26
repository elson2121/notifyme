package com.notifyme.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

const val MAX_TITLE_LENGTH = 120

/** Amount in minor units (e.g. cents) to avoid floating-point money. [currencyCode] is ISO 4217. */
data class Money(val minorUnits: Long, val currencyCode: String)

/** Repeat rule. Quarterly/annual/custom are expressed through [unit] and [interval]. */
data class Recurrence(
    val unit: RecurrenceUnit,
    val interval: Int = 1,
    val endDate: LocalDate? = null,
    /**
     * Intended day of the month (1-31) for MONTH/YEAR rules, so a reminder due on the 31st
     * returns to the 31st after a short month. Null = use the current due day (older data).
     */
    val anchorDay: Int? = null,
) {
    companion object {
        fun monthly() = Recurrence(RecurrenceUnit.MONTH, 1)
        fun quarterly() = Recurrence(RecurrenceUnit.MONTH, 3)
        fun annual() = Recurrence(RecurrenceUnit.YEAR, 1)
    }
}

/**
 * One advance alert. [offsetMinutes] is minutes BEFORE the due time (0 = at due time,
 * 1440 = one day before, 10080 = seven days before). Offsets, not absolute times, are stored
 * so changing the due date recalculates alerts.
 */
data class AdvanceAlert(
    val id: Long = 0L,
    val offsetMinutes: Int,
    val enabled: Boolean = true,
) {
    companion object {
        const val AT_DUE_TIME = 0
        const val ONE_DAY = 24 * 60
        const val SEVEN_DAYS = 7 * 24 * 60
    }
}

/** Sensitive legal/court details. Kept in a separate table; stored only on this device. */
data class LegalDetails(
    val kind: LegalKind,
    val caseReference: String? = null,
    val courtName: String? = null,
    val clientName: String? = null,
    val notes: String? = null,
)

/** Preparation checklist item. Order in the list is the display order. */
data class ChecklistItem(
    val id: Long = 0L,
    val text: String,
    val isDone: Boolean = false,
)

/**
 * A reminder with its related rows.
 *
 * Time model: [dueLocal] (wall-clock) + [zoneId] + [zonePolicy] are authoritative. [dueAt] is the
 * derived UTC instant used for queries; it is filled in when loaded and ignored on save (it is
 * recomputed). For [allDay] reminders [dueLocal] is the date at 00:00 and [dueAt] is the last
 * millisecond of that local day (the deadline), see [DueTimeResolver].
 *
 * Lifecycle fields (completion, archive, createdAt/updatedAt) are read-only here: save() keeps the
 * stored values; change them via recordCompletion/archive/unarchive.
 */
data class Reminder(
    val id: Long = 0L,
    val type: ReminderType,
    val billKind: BillKind? = null,
    val title: String,
    val description: String? = null,
    val dueLocal: LocalDateTime,
    val zoneId: ZoneId,
    val zonePolicy: ZonePolicy = ZonePolicy.FLOATING,
    val allDay: Boolean = false,
    val priority: Priority = Priority.NORMAL,
    val location: String? = null,
    val amount: Money? = null,
    val recurrence: Recurrence? = null,
    val snoozedUntil: Instant? = null,
    val advanceAlerts: List<AdvanceAlert> = emptyList(),
    val legal: LegalDetails? = null,
    val checklist: List<ChecklistItem> = emptyList(),
    // Read-only, populated when loaded from storage:
    val dueAt: Instant? = null,
    val isCompleted: Boolean = false,
    val completedAt: Instant? = null,
    val isArchived: Boolean = false,
    val archivedAt: Instant? = null,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
)

/** A permanent history entry. Holds a snapshot so history survives archiving or deleting the reminder. */
data class CompletionRecord(
    val id: Long,
    val reminderId: Long?,
    val title: String,
    val type: ReminderType,
    val occurrenceDueAt: Instant,
    val completedAt: Instant,
    val note: String?,
    val amount: Money?,
)

private val CURRENCY_REGEX = Regex("^[A-Z]{3}$")

/**
 * Validates business rules before saving. Messages deliberately never include user content
 * (titles, names, case references) so they are safe to surface or log.
 */
fun Reminder.validate() {
    require(title.isNotBlank()) { "Title must not be blank." }
    require(title.trim().length <= MAX_TITLE_LENGTH) { "Title is too long." }
    require(billKind == null || type == ReminderType.BILL) { "Bill kind is only valid for bills." }
    require(legal == null || type == ReminderType.LEGAL) { "Legal details are only valid for legal reminders." }
    require(type != ReminderType.LEGAL || legal != null) { "Legal reminders need legal details." }
    amount?.let {
        require(it.minorUnits >= 0) { "Amount must not be negative." }
        require(CURRENCY_REGEX.matches(it.currencyCode)) { "Currency must be a 3-letter uppercase code." }
    }
    recurrence?.let {
        require(it.interval >= 1) { "Recurrence interval must be at least 1." }
        require(it.anchorDay == null || it.anchorDay in 1..31) { "Recurrence anchor day is invalid." }
        require(it.endDate == null || !it.endDate.isBefore(dueLocal.toLocalDate())) {
            "Recurrence end date must not be before the due date."
        }
    }
    require(advanceAlerts.all { it.offsetMinutes >= 0 }) { "Alert offsets must not be negative." }
    require(advanceAlerts.map { it.offsetMinutes }.toSet().size == advanceAlerts.size) {
        "Alert offsets must be unique."
    }
}
