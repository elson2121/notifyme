package com.notifyme.app.data.local.db.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.notifyme.app.domain.model.BillKind
import com.notifyme.app.domain.model.LegalKind
import com.notifyme.app.domain.model.Priority
import com.notifyme.app.domain.model.RecurrenceUnit
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.domain.model.ZonePolicy
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Main reminder row. All timestamps are epoch milliseconds (UTC). Rows are normally ARCHIVED
 * (soft) rather than deleted. Recurrence is embedded (0..1 per reminder): unit == null means
 * "does not repeat".
 */
@Entity(
    tableName = "reminders",
    indices = [
        Index(value = ["isArchived", "isCompleted", "dueAt"]),
        Index(value = ["type"]),
    ],
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: ReminderType,
    val billKind: BillKind? = null,
    val title: String,
    val description: String? = null,
    /** Derived UTC deadline used for sorting/querying (see DueTimeResolver). */
    val dueAt: Long,
    /** Authoritative wall-clock due time (all-day: date at 00:00). ISO-8601 text. */
    val dueLocal: LocalDateTime,
    /** IANA zone id captured when saved. Used as-is when zonePolicy == FIXED. */
    val zoneId: String,
    val zonePolicy: ZonePolicy,
    val allDay: Boolean,
    val priority: Priority,
    val location: String? = null,
    /** Amount in minor units (e.g. cents). */
    val amountMinor: Long? = null,
    val currencyCode: String? = null,
    val recurrenceUnit: RecurrenceUnit? = null,
    val recurrenceInterval: Int = 1,
    val recurrenceEndDate: LocalDate? = null,
    /** Added in schema v2: intended day of month for MONTH/YEAR recurrence (null for older rows). */
    val recurrenceAnchorDay: Int? = null,
    val snoozedUntil: Long? = null,
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val isArchived: Boolean = false,
    val archivedAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

/** One advance alert; offsetMinutes = minutes BEFORE due time (0 = at due time). */
@Entity(
    tableName = "advance_alerts",
    foreignKeys = [
        ForeignKey(
            entity = ReminderEntity::class,
            parentColumns = ["id"],
            childColumns = ["reminderId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["reminderId", "offsetMinutes"], unique = true)],
)
data class AdvanceAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val reminderId: Long,
    val offsetMinutes: Int,
    val enabled: Boolean = true,
)

/** Sensitive legal/court details, 0..1 per reminder (primary key = reminder id). */
@Entity(
    tableName = "legal_details",
    foreignKeys = [
        ForeignKey(
            entity = ReminderEntity::class,
            parentColumns = ["id"],
            childColumns = ["reminderId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class LegalDetailsEntity(
    @PrimaryKey val reminderId: Long,
    val legalKind: LegalKind,
    val caseReference: String? = null,
    val courtName: String? = null,
    val clientName: String? = null,
    val notes: String? = null,
)

@Entity(
    tableName = "checklist_items",
    foreignKeys = [
        ForeignKey(
            entity = ReminderEntity::class,
            parentColumns = ["id"],
            childColumns = ["reminderId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["reminderId", "sortOrder"])],
)
data class ChecklistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val reminderId: Long,
    val text: String,
    val isDone: Boolean = false,
    val sortOrder: Int,
)

/**
 * History row. reminderId is SET NULL if the reminder row is hard-deleted, and the snapshot
 * columns keep the entry meaningful. One row per completed occurrence.
 */
@Entity(
    tableName = "completion_records",
    foreignKeys = [
        ForeignKey(
            entity = ReminderEntity::class,
            parentColumns = ["id"],
            childColumns = ["reminderId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index(value = ["reminderId"]), Index(value = ["completedAt"])],
)
data class CompletionRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val reminderId: Long?,
    val titleSnapshot: String,
    val typeSnapshot: ReminderType,
    /** The due deadline (epoch ms) of the occurrence that was completed. */
    val occurrenceDueAt: Long,
    val completedAt: Long,
    val note: String? = null,
    val amountMinorSnapshot: Long? = null,
    val currencySnapshot: String? = null,
)

/** Read model: a reminder with its child rows, loaded in one transaction. */
data class ReminderWithDetails(
    @Embedded val reminder: ReminderEntity,
    @Relation(parentColumn = "id", entityColumn = "reminderId")
    val alerts: List<AdvanceAlertEntity>,
    @Relation(parentColumn = "id", entityColumn = "reminderId")
    val legal: LegalDetailsEntity?,
    @Relation(parentColumn = "id", entityColumn = "reminderId")
    val checklist: List<ChecklistItemEntity>,
)
