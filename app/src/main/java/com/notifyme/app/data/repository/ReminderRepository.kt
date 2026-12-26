package com.notifyme.app.data.repository

import androidx.room.withTransaction
import com.notifyme.app.data.local.db.NotifyMeDatabase
import com.notifyme.app.data.local.db.entity.AdvanceAlertEntity
import com.notifyme.app.data.local.db.entity.CompletionRecordEntity
import com.notifyme.app.data.mapper.checklistEntities
import com.notifyme.app.data.mapper.legalEntity
import com.notifyme.app.data.mapper.toDomain
import com.notifyme.app.data.mapper.toEntity
import com.notifyme.app.domain.model.CompletionRecord
import com.notifyme.app.domain.model.DueTimeResolver
import com.notifyme.app.domain.model.Recurrence
import com.notifyme.app.domain.scheduling.RecurrenceCalculator
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.domain.model.validate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

interface ReminderRepository {
    // ---- Observe (Flow) ----
    fun observe(id: Long): Flow<Reminder?>
    fun observeActive(): Flow<List<Reminder>>
    fun observeActiveByType(type: ReminderType): Flow<List<Reminder>>
    fun observeOverdue(now: Instant): Flow<List<Reminder>>
    fun observeDueBetween(from: Instant, toExclusive: Instant): Flow<List<Reminder>>
    fun observeUpcoming(from: Instant): Flow<List<Reminder>>
    fun observeArchived(): Flow<List<Reminder>>
    fun observeHistory(): Flow<List<CompletionRecord>>
    fun observeHistoryForReminder(reminderId: Long): Flow<List<CompletionRecord>>
    fun observeHistoryByType(type: ReminderType): Flow<List<CompletionRecord>>

    // ---- One-shot (suspend) ----
    suspend fun get(id: Long): Reminder?

    /** Everything not archived/completed; intended for later scheduling and recovery. */
    suspend fun getAllActive(): List<Reminder>

    /**
     * Creates (id == 0) or updates a reminder with its alerts, legal details and checklist in ONE
     * transaction. Completion/archive state and createdAt are preserved from storage on update.
     * Throws IllegalArgumentException for invalid data or an unknown id. Returns the reminder id.
     */
    suspend fun save(reminder: Reminder): Long

    /**
     * Writes a history entry (with a snapshot of the reminder). A non-repeating reminder is also
     * marked completed. A repeating reminder is moved to its next occurrence (see
     * RecurrenceCalculator) and stays active, or is marked completed when the series has ended.
     * Returns the history record id.
     */
    suspend fun recordCompletion(reminderId: Long, completedAt: Instant, note: String?): Long

    suspend fun archive(id: Long)
    suspend fun unarchive(id: Long)

    /**
     * Re-derives the cached UTC deadline of active reminders from their wall-clock time and the
     * device's CURRENT time zone (call after a time-zone change). Returns how many changed.
     */
    suspend fun refreshDueTimes(): Int

    /** Makes a completed reminder active again. History entries are kept as they are. */
    suspend fun reopen(id: Long)

    /**
     * Permanently deletes a reminder and its alerts/legal details/checklist. [keepHistory] is
     * explicit on purpose: true keeps its history entries (detached, snapshot only); false erases
     * them too.
     */
    suspend fun deleteReminder(id: Long, keepHistory: Boolean)

    suspend fun deleteHistoryRecord(recordId: Long)
}

class RoomReminderRepository(
    private val database: NotifyMeDatabase,
    private val clock: Clock = Clock.systemUTC(),
    private val deviceZone: () -> ZoneId = { ZoneId.systemDefault() },
) : ReminderRepository {

    private val reminders = database.reminderDao()
    private val alerts = database.advanceAlertDao()
    private val legalChecklist = database.legalChecklistDao()
    private val completions = database.completionDao()

    override fun observe(id: Long): Flow<Reminder?> =
        reminders.observeWithDetails(id).map { it?.toDomain() }

    override fun observeActive() = reminders.observeActive().map { list -> list.map { it.toDomain() } }

    override fun observeActiveByType(type: ReminderType) =
        reminders.observeActiveByType(type).map { list -> list.map { it.toDomain() } }

    override fun observeOverdue(now: Instant) =
        reminders.observeOverdue(now.toEpochMilli()).map { list -> list.map { it.toDomain() } }

    override fun observeDueBetween(from: Instant, toExclusive: Instant) =
        reminders.observeDueBetween(from.toEpochMilli(), toExclusive.toEpochMilli())
            .map { list -> list.map { it.toDomain() } }

    override fun observeUpcoming(from: Instant) =
        reminders.observeUpcoming(from.toEpochMilli()).map { list -> list.map { it.toDomain() } }

    override fun observeArchived() = reminders.observeArchived().map { list -> list.map { it.toDomain() } }

    override fun observeHistory() = completions.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeHistoryForReminder(reminderId: Long) =
        completions.observeForReminder(reminderId).map { list -> list.map { it.toDomain() } }

    override fun observeHistoryByType(type: ReminderType) =
        completions.observeByType(type).map { list -> list.map { it.toDomain() } }

    override suspend fun get(id: Long): Reminder? = reminders.getWithDetails(id)?.toDomain()

    override suspend fun getAllActive(): List<Reminder> = reminders.getAllActive().map { it.toDomain() }

    override suspend fun save(reminder: Reminder): Long {
        reminder.validate()
        return database.withTransaction {
            val now = clock.instant()
            val dueAt = DueTimeResolver.resolve(
                dueLocal = reminder.dueLocal,
                allDay = reminder.allDay,
                policy = reminder.zonePolicy,
                storedZone = reminder.zoneId,
                deviceZone = deviceZone(),
            )
            val reminderId: Long
            if (reminder.id == 0L) {
                reminderId = reminders.insert(reminder.toEntity(dueAt, createdAt = now, updatedAt = now))
            } else {
                val existing = reminders.getEntity(reminder.id)
                    ?: throw IllegalArgumentException("Reminder not found.")
                reminderId = existing.id
                reminders.update(
                    reminder.toEntity(dueAt, createdAt = Instant.ofEpochMilli(existing.createdAt), updatedAt = now)
                        .copy(
                            isCompleted = existing.isCompleted,
                            completedAt = existing.completedAt,
                            isArchived = existing.isArchived,
                            archivedAt = existing.archivedAt,
                        ),
                )
            }
            syncAlerts(reminderId, reminder)
            val legal = reminder.legalEntity(reminderId)
            if (legal != null) legalChecklist.upsertLegal(legal) else legalChecklist.deleteLegal(reminderId)
            legalChecklist.deleteChecklist(reminderId)
            val checklist = reminder.checklistEntities(reminderId)
            if (checklist.isNotEmpty()) legalChecklist.insertChecklist(checklist)
            reminderId
        }
    }

    /** Diff by offset so alert row ids stay stable across edits (helps later alarm bookkeeping). */
    private suspend fun syncAlerts(reminderId: Long, reminder: Reminder) {
        val existing = alerts.getForReminder(reminderId)
        val wanted = reminder.advanceAlerts.associateBy { it.offsetMinutes }
        val staleIds = existing.filter { it.offsetMinutes !in wanted }.map { it.id }
        if (staleIds.isNotEmpty()) alerts.deleteByIds(staleIds)
        val existingByOffset = existing.associateBy { it.offsetMinutes }
        wanted.values.forEach { alert ->
            val current = existingByOffset[alert.offsetMinutes]
            if (current == null) {
                alerts.insert(AdvanceAlertEntity(reminderId = reminderId, offsetMinutes = alert.offsetMinutes, enabled = alert.enabled))
            } else if (current.enabled != alert.enabled) {
                alerts.setEnabled(current.id, alert.enabled)
            }
        }
    }

    override suspend fun recordCompletion(reminderId: Long, completedAt: Instant, note: String?): Long =
        database.withTransaction {
            val reminder = reminders.getEntity(reminderId)
                ?: throw IllegalArgumentException("Reminder not found.")
            val recordId = completions.insert(
                CompletionRecordEntity(
                    reminderId = reminderId,
                    titleSnapshot = reminder.title,
                    typeSnapshot = reminder.type,
                    occurrenceDueAt = reminder.dueAt,
                    completedAt = completedAt.toEpochMilli(),
                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                    amountMinorSnapshot = reminder.amountMinor,
                    currencySnapshot = reminder.currencyCode,
                ),
            )
            val unit = reminder.recurrenceUnit
            if (unit == null) {
                reminders.markCompleted(reminderId, completedAt.toEpochMilli(), clock.millis())
            } else {
                val rule = Recurrence(unit, reminder.recurrenceInterval, reminder.recurrenceEndDate, reminder.recurrenceAnchorDay)
                val device = deviceZone()
                val storedZone = runCatching { ZoneId.of(reminder.zoneId) }.getOrElse { device }
                val zone = DueTimeResolver.effectiveZone(reminder.zonePolicy, storedZone, device)
                val next = RecurrenceCalculator.nextAfter(
                    current = reminder.dueLocal,
                    recurrence = rule,
                    notBefore = completedAt.atZone(zone).toLocalDateTime(),
                )
                if (next == null) {
                    // The series has reached its end date: this was the last occurrence.
                    reminders.markCompleted(reminderId, completedAt.toEpochMilli(), clock.millis())
                } else {
                    val nextDueAt = DueTimeResolver.resolve(next, reminder.allDay, reminder.zonePolicy, storedZone, device)
                    reminders.update(
                        reminder.copy(
                            dueLocal = next,
                            dueAt = nextDueAt.toEpochMilli(),
                            snoozedUntil = null,
                            updatedAt = clock.millis(),
                        ),
                    )
                }
            }
            recordId
        }

    override suspend fun refreshDueTimes(): Int = database.withTransaction {
        val device = deviceZone()
        var changed = 0
        reminders.getAllActive().forEach { details ->
            val r = details.reminder
            val storedZone = runCatching { ZoneId.of(r.zoneId) }.getOrElse { device }
            val due = DueTimeResolver.resolve(r.dueLocal, r.allDay, r.zonePolicy, storedZone, device).toEpochMilli()
            if (due != r.dueAt) {
                reminders.updateDueAt(r.id, due)
                changed++
            }
        }
        changed
    }

    override suspend fun archive(id: Long) {
        reminders.archive(id, clock.millis())
    }

    override suspend fun unarchive(id: Long) {
        reminders.unarchive(id, clock.millis())
    }

    override suspend fun reopen(id: Long) {
        reminders.markReopened(id, clock.millis())
    }

    override suspend fun deleteReminder(id: Long, keepHistory: Boolean) {
        database.withTransaction {
            if (!keepHistory) completions.deleteForReminder(id)
            reminders.deleteById(id)
        }
    }

    override suspend fun deleteHistoryRecord(recordId: Long) = completions.deleteById(recordId)
}
