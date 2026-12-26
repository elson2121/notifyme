package com.notifyme.app.ui.form

import com.notifyme.app.domain.model.AdvanceAlert
import com.notifyme.app.domain.model.BillKind
import com.notifyme.app.domain.model.ChecklistItem
import com.notifyme.app.domain.model.DueTimeResolver
import com.notifyme.app.domain.model.LegalDetails
import com.notifyme.app.domain.model.LegalKind
import com.notifyme.app.domain.model.MAX_TITLE_LENGTH
import com.notifyme.app.domain.model.Money
import com.notifyme.app.domain.model.Priority
import com.notifyme.app.domain.model.Recurrence
import com.notifyme.app.domain.model.RecurrenceUnit
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.domain.model.ZonePolicy
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Currency

/** Pure (Android-free) form rules, so every rule here is unit tested on the JVM. */

const val DEFAULT_CURRENCY = "ETB"
val DEFAULT_DUE_TIME: LocalTime = LocalTime.of(9, 0)

/** Offsets offered as chips: at due time, 1 day, 3 days, 7 days before (minutes). */
val ALERT_PRESETS = listOf(0, 24 * 60, 3 * 24 * 60, 7 * 24 * 60)

private const val MAX_CUSTOM_INTERVAL = 999

enum class RecurrenceChoice { NONE, WEEKLY, MONTHLY, QUARTERLY, YEARLY, CUSTOM }

/** Each error belongs to exactly one field, so the UI can show it next to that field. */
enum class FormError {
    TITLE_REQUIRED,
    TITLE_TOO_LONG,
    DATE_REQUIRED,
    AMOUNT_INVALID,
    CURRENCY_INVALID,
    INTERVAL_INVALID,
    RECURRENCE_END_INVALID,
}

data class ChecklistDraft(val key: Long, val text: String, val done: Boolean = false)

/**
 * Everything the user can edit, as plain editable values (text fields stay strings).
 * Wall-clock date and time are kept exactly as entered; no time-zone conversion happens here.
 */
data class ReminderFormState(
    val type: ReminderType = ReminderType.PERSONAL_EVENT,
    val billKind: BillKind = BillKind.OTHER,
    val legalKind: LegalKind = LegalKind.HEARING,
    val title: String = "",
    val description: String = "",
    val dueDate: LocalDate? = null,
    /** false = all-day (no specific time). */
    val timeEnabled: Boolean = true,
    val dueTime: LocalTime = DEFAULT_DUE_TIME,
    val priority: Priority = Priority.NORMAL,
    val location: String = "",
    val amountText: String = "",
    val currency: String = DEFAULT_CURRENCY,
    val courtName: String = "",
    val caseReference: String = "",
    val clientName: String = "",
    val legalNotes: String = "",
    /** New reminders alert at the due time by default; untick to get no notification. */
    val alertOffsets: Set<Int> = setOf(0),
    val recurrenceChoice: RecurrenceChoice = RecurrenceChoice.NONE,
    val customInterval: String = "1",
    val customUnit: RecurrenceUnit = RecurrenceUnit.MONTH,
    val recurrenceEnd: LocalDate? = null,
    val checklist: List<ChecklistDraft> = emptyList(),
    /** Loaded timezone metadata from an existing reminder (used for accurate past-date checks). */
    val zoneId: ZoneId? = null,
    val zonePolicy: ZonePolicy? = null,
    /** Disabled alerts loaded from storage; kept intact unless the user explicitly toggles them. */
    val disabledAlerts: List<AdvanceAlert> = emptyList(),
)

fun usesAmount(type: ReminderType): Boolean =
    type == ReminderType.BILL || type == ReminderType.SUBSCRIPTION

/** Court dates and appointments are tied to a place, so they keep their zone; others follow the device. */
fun defaultZonePolicy(type: ReminderType): ZonePolicy =
    if (type == ReminderType.LEGAL || type == ReminderType.APPOINTMENT) ZonePolicy.FIXED else ZonePolicy.FLOATING

/**
 * Computes the (zonePolicy, zoneId) pair to persist and validate against.
 * - Creating a reminder: default policy for [targetType] and current [deviceZone].
 * - Editing without changing type: preserves the reminder's existing policy and zone.
 * - Editing and changing type: recomputes policy for [targetType]. If both old and new policies
 *   are FIXED, preserves the explicit [originalZoneId]; otherwise uses [deviceZone] so a newly
 *   fixed reminder anchors to the current zone and a newly floating reminder follows the device.
 */
fun resolveZoneForSave(
    targetType: ReminderType,
    originalType: ReminderType?,
    originalZonePolicy: ZonePolicy?,
    originalZoneId: ZoneId?,
    deviceZone: ZoneId,
): Pair<ZonePolicy, ZoneId> {
    if (originalType == null || originalZonePolicy == null || originalZoneId == null) {
        return defaultZonePolicy(targetType) to deviceZone
    }
    if (targetType == originalType) return originalZonePolicy to originalZoneId
    val newPolicy = defaultZonePolicy(targetType)
    val newZoneId = if (newPolicy == ZonePolicy.FIXED && originalZonePolicy == ZonePolicy.FIXED) {
        originalZoneId
    } else {
        deviceZone
    }
    return newPolicy to newZoneId
}

fun resolveZoneForSave(
    targetType: ReminderType,
    original: Reminder?,
    deviceZone: ZoneId,
): Pair<ZonePolicy, ZoneId> = resolveZoneForSave(
    targetType = targetType,
    originalType = original?.type,
    originalZonePolicy = original?.zonePolicy,
    originalZoneId = original?.zoneId,
    deviceZone = deviceZone,
)

// ---------- amounts ----------

// Accepts plain digits ("1250", "1250.50") or properly grouped thousands ("1,250", "1,250.50",
// "1,000,000.25"). Commas are thousands separators only; ambiguous values such as "1,25",
// "12,34.50", "0,500", or "1.234,50" are rejected.
private val AMOUNT_REGEX = Regex("^(?:\\d{1,12}|[1-9]\\d{0,2}(?:,\\d{3}){1,3})(?:\\.\\d+)?$")
private val CURRENCY_REGEX = Regex("^[A-Z]{3}$")

fun fractionDigits(currencyCode: String): Int =
    runCatching { Currency.getInstance(currencyCode).defaultFractionDigits }.getOrDefault(2).coerceAtLeast(0)

/** "1,250.50" or "1250.50" -> 125050 (minor units). Returns null for ambiguous or invalid input. */
fun parseAmountToMinor(text: String, currencyCode: String): Long? {
    val trimmed = text.trim()
    if (!AMOUNT_REGEX.matches(trimmed)) return null
    val digits = fractionDigits(currencyCode)
    val value = BigDecimal(trimmed.replace(",", ""))
    if (value.stripTrailingZeros().scale() > digits) return null
    return runCatching {
        value.movePointRight(digits).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
    }.getOrNull()
}

fun formatAmountForEdit(minorUnits: Long, currencyCode: String): String =
    BigDecimal.valueOf(minorUnits, fractionDigits(currencyCode)).toPlainString()

// ---------- recurrence ----------

private fun choiceOf(recurrence: Recurrence?): RecurrenceChoice = when {
    recurrence == null -> RecurrenceChoice.NONE
    recurrence.unit == RecurrenceUnit.WEEK && recurrence.interval == 1 -> RecurrenceChoice.WEEKLY
    recurrence.unit == RecurrenceUnit.MONTH && recurrence.interval == 1 -> RecurrenceChoice.MONTHLY
    recurrence.unit == RecurrenceUnit.MONTH && recurrence.interval == 3 -> RecurrenceChoice.QUARTERLY
    recurrence.unit == RecurrenceUnit.YEAR && recurrence.interval == 1 -> RecurrenceChoice.YEARLY
    else -> RecurrenceChoice.CUSTOM
}

fun recurrenceOf(form: ReminderFormState): Recurrence? {
    val end = form.recurrenceEnd
    return when (form.recurrenceChoice) {
        RecurrenceChoice.NONE -> null
        RecurrenceChoice.WEEKLY -> Recurrence(RecurrenceUnit.WEEK, 1, end)
        RecurrenceChoice.MONTHLY -> Recurrence(RecurrenceUnit.MONTH, 1, end)
        RecurrenceChoice.QUARTERLY -> Recurrence(RecurrenceUnit.MONTH, 3, end)
        RecurrenceChoice.YEARLY -> Recurrence(RecurrenceUnit.YEAR, 1, end)
        RecurrenceChoice.CUSTOM ->
            Recurrence(form.customUnit, form.customInterval.trim().toIntOrNull() ?: 1, end)
    }
}

/**
 * The intended day of the month, kept so "the 31st" survives short months. It is re-derived from
 * the chosen date whenever the date changes, and kept as stored when the user leaves the date alone
 * (an advanced occurrence may legitimately sit on the 28th while the intent is the 31st).
 */
private fun anchorDayFor(rule: Recurrence, original: Reminder?, date: LocalDate): Int? {
    if (rule.unit != RecurrenceUnit.MONTH && rule.unit != RecurrenceUnit.YEAR) return null
    val keptAnchor = original?.recurrence?.anchorDay
    return if (original != null && original.dueLocal.toLocalDate() == date && keptAnchor != null) keptAnchor else date.dayOfMonth
}

// ---------- validation ----------

fun validateForm(form: ReminderFormState): Set<FormError> {
    val errors = mutableSetOf<FormError>()
    val title = form.title.trim()
    if (title.isEmpty()) errors += FormError.TITLE_REQUIRED
    else if (title.length > MAX_TITLE_LENGTH) errors += FormError.TITLE_TOO_LONG

    if (form.dueDate == null) errors += FormError.DATE_REQUIRED

    if (usesAmount(form.type) && form.amountText.isNotBlank()) {
        val currency = form.currency.trim().uppercase()
        if (!CURRENCY_REGEX.matches(currency)) errors += FormError.CURRENCY_INVALID
        else if (parseAmountToMinor(form.amountText, currency) == null) errors += FormError.AMOUNT_INVALID
    }

    if (form.recurrenceChoice == RecurrenceChoice.CUSTOM &&
        form.customInterval.trim().toIntOrNull()?.let { it in 1..MAX_CUSTOM_INTERVAL } != true
    ) {
        errors += FormError.INTERVAL_INVALID
    }

    val end = form.recurrenceEnd
    val due = form.dueDate
    if (form.recurrenceChoice != RecurrenceChoice.NONE && end != null && due != null && end.isBefore(due)) {
        errors += FormError.RECURRENCE_END_INVALID
    }
    return errors
}

// ---------- form <-> domain ----------

/**
 * Builds the domain reminder. Call only after [validateForm] returned no errors.
 * When editing, the original's id and snooze are preserved; zone/zonePolicy follow
 * [resolveZoneForSave] (recomputed if the reminder type changed); alert ids and disabled alerts
 * are preserved unless explicitly toggled; completion state, archive state, createdAt and history
 * are preserved by the repository's save().
 */
fun buildReminder(form: ReminderFormState, original: Reminder?, deviceZone: ZoneId): Reminder {
    val date = requireNotNull(form.dueDate) { "Due date is required." }
    val allDay = !form.timeEnabled
    val currency = form.currency.trim().uppercase()
    val amount = if (usesAmount(form.type) && form.amountText.isNotBlank()) {
        Money(requireNotNull(parseAmountToMinor(form.amountText, currency)) { "Invalid amount." }, currency)
    } else {
        null
    }
    val (zonePolicy, zoneId) = resolveZoneForSave(form.type, original, deviceZone)
    val originalAlertsByOffset = original?.advanceAlerts?.associateBy { it.offsetMinutes }.orEmpty()
    val enabledAlerts = form.alertOffsets.map { offset ->
        val existing = originalAlertsByOffset[offset]
        AdvanceAlert(id = existing?.id ?: 0L, offsetMinutes = offset, enabled = true)
    }
    val preservedDisabled = form.disabledAlerts
        .filter { it.offsetMinutes !in form.alertOffsets }
        .map { disabled ->
            val existing = originalAlertsByOffset[disabled.offsetMinutes]
            AdvanceAlert(
                id = existing?.id ?: disabled.id,
                offsetMinutes = disabled.offsetMinutes,
                enabled = false,
            )
        }
    val advanceAlerts = (enabledAlerts + preservedDisabled)
        .distinctBy { it.offsetMinutes }
        .sortedByDescending { it.offsetMinutes }
    return Reminder(
        id = original?.id ?: 0L,
        type = form.type,
        billKind = if (form.type == ReminderType.BILL) form.billKind else null,
        title = form.title.trim(),
        description = form.description.trim().ifBlank { null },
        dueLocal = if (allDay) date.atStartOfDay() else date.atTime(form.dueTime),
        zoneId = zoneId,
        zonePolicy = zonePolicy,
        allDay = allDay,
        priority = form.priority,
        location = form.location.trim().ifBlank { null },
        amount = amount,
        recurrence = recurrenceOf(form)?.let { it.copy(anchorDay = anchorDayFor(it, original, date)) },
        snoozedUntil = original?.snoozedUntil,
        advanceAlerts = advanceAlerts,
        legal = if (form.type == ReminderType.LEGAL) {
            LegalDetails(
                kind = form.legalKind,
                caseReference = form.caseReference.trim().ifBlank { null },
                courtName = form.courtName.trim().ifBlank { null },
                clientName = form.clientName.trim().ifBlank { null },
                notes = form.legalNotes.trim().ifBlank { null },
            )
        } else {
            null
        },
        checklist = form.checklist
            .filter { it.text.isNotBlank() }
            .map { ChecklistItem(text = it.text.trim(), isDone = it.done) },
    )
}

fun Reminder.toFormState(): ReminderFormState {
    val recurrence = recurrence
    return ReminderFormState(
        type = type,
        billKind = billKind ?: BillKind.OTHER,
        legalKind = legal?.kind ?: LegalKind.HEARING,
        title = title,
        description = description.orEmpty(),
        dueDate = dueLocal.toLocalDate(),
        timeEnabled = !allDay,
        dueTime = if (allDay) DEFAULT_DUE_TIME else dueLocal.toLocalTime(),
        priority = priority,
        location = location.orEmpty(),
        amountText = amount?.let { formatAmountForEdit(it.minorUnits, it.currencyCode) }.orEmpty(),
        currency = amount?.currencyCode ?: DEFAULT_CURRENCY,
        courtName = legal?.courtName.orEmpty(),
        caseReference = legal?.caseReference.orEmpty(),
        clientName = legal?.clientName.orEmpty(),
        legalNotes = legal?.notes.orEmpty(),
        alertOffsets = advanceAlerts.filter { it.enabled }.map { it.offsetMinutes }.toSet(),
        recurrenceChoice = choiceOf(recurrence),
        customInterval = (recurrence?.interval ?: 1).toString(),
        customUnit = recurrence?.unit ?: RecurrenceUnit.MONTH,
        recurrenceEnd = recurrence?.endDate,
        checklist = checklist.mapIndexed { index, item ->
            ChecklistDraft(key = index + 1L, text = item.text, done = item.isDone)
        },
        zoneId = zoneId,
        zonePolicy = zonePolicy,
        disabledAlerts = advanceAlerts.filter { !it.enabled },
    )
}

/**
 * True when the chosen deadline is already behind us (allowed, but the UI warns).
 * Uses [zonePolicy] and [storedZone] (defaulting to the loaded reminder's zone metadata, or the
 * default policy for [ReminderFormState.type]) so FIXED-zone reminders are checked in their own
 * time zone rather than the device's floating zone.
 */
fun ReminderFormState.dueIsInPast(
    now: Instant,
    deviceZone: ZoneId,
    zonePolicy: ZonePolicy = this.zonePolicy ?: defaultZonePolicy(type),
    storedZone: ZoneId = this.zoneId ?: deviceZone,
): Boolean {
    val date = dueDate ?: return false
    val dueLocal = if (timeEnabled) date.atTime(dueTime) else date.atStartOfDay()
    return DueTimeResolver.resolve(
        dueLocal = dueLocal,
        allDay = !timeEnabled,
        policy = zonePolicy,
        storedZone = storedZone,
        deviceZone = deviceZone,
    ).isBefore(now)
}

// ---------- date picker bridge ----------

/** Material date pickers speak in UTC-midnight milliseconds; these avoid off-by-one-day bugs. */
fun localDateToPickerMillis(date: LocalDate): Long =
    date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

fun pickerMillisToLocalDate(millis: Long): LocalDate =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
