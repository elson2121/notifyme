package com.notifyme.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.notifyme.app.data.local.db.entity.AdvanceAlertEntity
import kotlinx.coroutines.flow.Flow

/** Identity of one stored alert (reminder + offset), used to find alarms that must not exist. */
data class StoredAlertKey(val reminderId: Long, val offsetMinutes: Int)

@Dao
interface AdvanceAlertDao {

    @Insert
    suspend fun insert(alert: AdvanceAlertEntity): Long

    @Query("SELECT * FROM advance_alerts WHERE reminderId = :reminderId ORDER BY offsetMinutes DESC")
    suspend fun getForReminder(reminderId: Long): List<AdvanceAlertEntity>

    @Query("SELECT * FROM advance_alerts WHERE reminderId = :reminderId ORDER BY offsetMinutes DESC")
    fun observeForReminder(reminderId: Long): Flow<List<AdvanceAlertEntity>>

    @Query("UPDATE advance_alerts SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM advance_alerts WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    /** Alerts of completed or archived reminders: any alarm for these is obsolete. */
    @Query(
        "SELECT a.reminderId AS reminderId, a.offsetMinutes AS offsetMinutes FROM advance_alerts a " +
            "INNER JOIN reminders r ON r.id = a.reminderId WHERE r.isCompleted = 1 OR r.isArchived = 1",
    )
    suspend fun getInactiveAlertKeys(): List<StoredAlertKey>
}
