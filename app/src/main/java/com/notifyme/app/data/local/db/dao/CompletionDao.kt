package com.notifyme.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.notifyme.app.data.local.db.entity.CompletionRecordEntity
import com.notifyme.app.domain.model.ReminderType
import kotlinx.coroutines.flow.Flow

@Dao
interface CompletionDao {

    @Insert
    suspend fun insert(record: CompletionRecordEntity): Long

    @Query("SELECT * FROM completion_records ORDER BY completedAt DESC, id DESC")
    fun observeAll(): Flow<List<CompletionRecordEntity>>

    @Query(
        "SELECT * FROM completion_records WHERE reminderId = :reminderId " +
            "ORDER BY completedAt DESC, id DESC",
    )
    fun observeForReminder(reminderId: Long): Flow<List<CompletionRecordEntity>>

    @Query(
        "SELECT * FROM completion_records WHERE typeSnapshot = :type " +
            "ORDER BY completedAt DESC, id DESC",
    )
    fun observeByType(type: ReminderType): Flow<List<CompletionRecordEntity>>

    @Query("DELETE FROM completion_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM completion_records WHERE reminderId = :reminderId")
    suspend fun deleteForReminder(reminderId: Long)
}
