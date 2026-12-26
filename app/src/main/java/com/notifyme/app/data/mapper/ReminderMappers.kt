package com.notifyme.app.data.mapper

import com.notifyme.app.data.local.db.entity.ChecklistItemEntity
import com.notifyme.app.data.local.db.entity.CompletionRecordEntity
import com.notifyme.app.data.local.db.entity.LegalDetailsEntity
import com.notifyme.app.data.local.db.entity.ReminderEntity
import com.notifyme.app.data.local.db.entity.ReminderWithDetails
import com.notifyme.app.domain.model.AdvanceAlert
import com.notifyme.app.domain.model.ChecklistItem
import com.notifyme.app.domain.model.CompletionRecord
import com.notifyme.app.domain.model.LegalDetails
import com.notifyme.app.domain.model.Money
import com.notifyme.app.domain.model.Recurrence
import com.notifyme.app.domain.model.Reminder
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private fun String?.cleaned(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

private fun Long?.toInstantOrNull(): Instant? = this?.let(Instant::ofEpochMilli)

private fun parseZone(id: String): ZoneId =
    runCatching { ZoneId.of(id) }.getOrElse { ZoneId.systemDefault() }

fun Reminder.toEntity(dueAt: Instant, createdAt: Instant, updatedAt: Instant): ReminderEntity =
    ReminderEntity(
        id = id,
        type = type,
        billKind = billKind,
        title = title.trim(),
        description = description.cleaned(),
        dueAt = dueAt.toEpochMilli(),
        dueLocal = if (allDay) dueLocal.toLocalDate().atStartOfDay() else dueLocal.truncatedTo(ChronoUnit.MINUTES),
        zoneId = zoneId.id,
        zonePolicy = zonePolicy,
        allDay = allDay,
        priority = priority,
        location = location.cleaned(),
        amountMinor = amount?.minorUnits,
        currencyCode = amount?.currencyCode,
        recurrenceUnit = recurrence?.unit,
        recurrenceInterval = recurrence?.interval ?: 1,
        recurrenceEndDate = recurrence?.endDate,
        recurrenceAnchorDay = recurrence?.anchorDay,
        snoozedUntil = snoozedUntil?.toEpochMilli(),
        createdAt = createdAt.toEpochMilli(),
        updatedAt = updatedAt.toEpochMilli(),
    )

fun Reminder.legalEntity(reminderId: Long): LegalDetailsEntity? = legal?.let {
    LegalDetailsEntity(
        reminderId = reminderId,
        legalKind = it.kind,
        caseReference = it.caseReference.cleaned(),
        courtName = it.courtName.cleaned(),
        clientName = it.clientName.cleaned(),
        notes = it.notes.cleaned(),
    )
}

fun Reminder.checklistEntities(reminderId: Long): List<ChecklistItemEntity> =
    checklist.filter { it.text.isNotBlank() }.mapIndexed { index, item ->
        ChecklistItemEntity(
            reminderId = reminderId,
            text = item.text.trim(),
            isDone = item.isDone,
            sortOrder = index,
        )
    }

fun ReminderWithDetails.toDomain(): Reminder {
    val r = reminder
    val amountMinor = r.amountMinor
    val currency = r.currencyCode
    return Reminder(
        id = r.id,
        type = r.type,
        billKind = r.billKind,
        title = r.title,
        description = r.description,
        dueLocal = r.dueLocal,
        zoneId = parseZone(r.zoneId),
        zonePolicy = r.zonePolicy,
        allDay = r.allDay,
        priority = r.priority,
        location = r.location,
        amount = if (amountMinor != null && currency != null) Money(amountMinor, currency) else null,
        recurrence = r.recurrenceUnit?.let {
            Recurrence(it, r.recurrenceInterval.coerceAtLeast(1), r.recurrenceEndDate, r.recurrenceAnchorDay)
        },
        snoozedUntil = r.snoozedUntil.toInstantOrNull(),
        advanceAlerts = alerts.sortedByDescending { it.offsetMinutes }
            .map { AdvanceAlert(it.id, it.offsetMinutes, it.enabled) },
        legal = legal?.let {
            LegalDetails(it.legalKind, it.caseReference, it.courtName, it.clientName, it.notes)
        },
        checklist = checklist.sortedBy { it.sortOrder }.map { ChecklistItem(it.id, it.text, it.isDone) },
        dueAt = Instant.ofEpochMilli(r.dueAt),
        isCompleted = r.isCompleted,
        completedAt = r.completedAt.toInstantOrNull(),
        isArchived = r.isArchived,
        archivedAt = r.archivedAt.toInstantOrNull(),
        createdAt = Instant.ofEpochMilli(r.createdAt),
        updatedAt = Instant.ofEpochMilli(r.updatedAt),
    )
}

fun CompletionRecordEntity.toDomain(): CompletionRecord {
    val minor = amountMinorSnapshot
    val currency = currencySnapshot
    return CompletionRecord(
        id = id,
        reminderId = reminderId,
        title = titleSnapshot,
        type = typeSnapshot,
        occurrenceDueAt = Instant.ofEpochMilli(occurrenceDueAt),
        completedAt = Instant.ofEpochMilli(completedAt),
        note = note,
        amount = if (minor != null && currency != null) Money(minor, currency) else null,
    )
}
