package com.notifyme.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.notifyme.app.data.local.db.entity.ReminderEntity
import com.notifyme.app.data.local.db.entity.ReminderWithDetails
import com.notifyme.app.domain.model.ReminderType
import kotlinx.coroutines.flow.Flow

/**
 * "Active" = not archived and not completed. Time arguments are epoch milliseconds.
 * Flows re-emit when the data changes, NOT as the clock advances: callers re-query with a new
 * `now` when they need time-based refresh.
 */
@Dao
interface ReminderDao {

    @Insert
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getEntity(id: Long): ReminderEntity?

    @Transaction
    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getWithDetails(id: Long): ReminderWithDetails?

    @Transaction
    @Query("SELECT * FROM reminders WHERE id = :id")
    fun observeWithDetails(id: Long): Flow<ReminderWithDetails?>

    @Transaction
    @Query(
        "SELECT * FROM reminders WHERE isArchived = 0 AND isCompleted = 0 " +
            "ORDER BY dueAt ASC, id ASC",
    )
    fun observeActive(): Flow<List<ReminderWithDetails>>

    /** One-shot list of everything that may need alarms (used by later scheduling/recovery). */
    @Transaction
    @Query(
        "SELECT * FROM reminders WHERE isArchived = 0 AND isCompleted = 0 " +
            "ORDER BY dueAt ASC, id ASC",
    )
    suspend fun getAllActive(): List<ReminderWithDetails>

    @Transaction
    @Query(
        "SELECT * FROM reminders WHERE isArchived = 0 AND isCompleted = 0 AND type = :type " +
            "ORDER BY dueAt ASC, id ASC",
    )
    fun observeActiveByType(type: ReminderType): Flow<List<ReminderWithDetails>>

    /** Past deadline and not currently snoozed. */
    @Transaction
    @Query(
        "SELECT * FROM reminders WHERE isArchived = 0 AND isCompleted = 0 AND dueAt < :now " +
            "AND (snoozedUntil IS NULL OR snoozedUntil <= :now) ORDER BY dueAt ASC, id ASC",
    )
    fun observeOverdue(now: Long): Flow<List<ReminderWithDetails>>

    /** Deadline in [fromMillis, toMillis). Use for "due today" / "due this week". */
    @Transaction
    @Query(
        "SELECT * FROM reminders WHERE isArchived = 0 AND isCompleted = 0 " +
            "AND dueAt >= :fromMillis AND dueAt < :toMillis ORDER BY dueAt ASC, id ASC",
    )
    fun observeDueBetween(fromMillis: Long, toMillis: Long): Flow<List<ReminderWithDetails>>

    @Transaction
    @Query(
        "SELECT * FROM reminders WHERE isArchived = 0 AND isCompleted = 0 AND dueAt >= :fromMillis " +
            "ORDER BY dueAt ASC, id ASC",
    )
    fun observeUpcoming(fromMillis: Long): Flow<List<ReminderWithDetails>>

    @Transaction
    @Query("SELECT * FROM reminders WHERE isArchived = 1 ORDER BY archivedAt DESC, id DESC")
    fun observeArchived(): Flow<List<ReminderWithDetails>>

    /** Return value = rows changed (0 if the id does not exist). */
    @Query("UPDATE reminders SET isArchived = 1, archivedAt = :now, updatedAt = :now WHERE id = :id")
    suspend fun archive(id: Long, now: Long): Int

    @Query("UPDATE reminders SET isArchived = 0, archivedAt = NULL, updatedAt = :now WHERE id = :id")
    suspend fun unarchive(id: Long, now: Long): Int

    @Query(
        "UPDATE reminders SET isCompleted = 1, completedAt = :completedAt, updatedAt = :now " +
            "WHERE id = :id",
    )
    suspend fun markCompleted(id: Long, completedAt: Long, now: Long): Int

    /** Reverts a completed reminder to active. Completion history rows are NOT touched. */
    @Query("UPDATE reminders SET isCompleted = 0, completedAt = NULL, updatedAt = :now WHERE id = :id")
    suspend fun markReopened(id: Long, now: Long): Int

    /** Re-derives only the cached UTC deadline (used after a time-zone change). */
    @Query("UPDATE reminders SET dueAt = :dueAt WHERE id = :id")
    suspend fun updateDueAt(id: Long, dueAt: Long): Int

    /** Hard delete. Alerts, legal details and checklist cascade; history rows are kept (SET NULL). */
    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}
