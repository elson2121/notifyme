package com.notifyme.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.notifyme.app.data.local.db.entity.ChecklistItemEntity
import com.notifyme.app.data.local.db.entity.LegalDetailsEntity

@Dao
interface LegalChecklistDao {

    /** Replaces the row for the same reminder (primary key = reminderId). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLegal(details: LegalDetailsEntity)

    @Query("DELETE FROM legal_details WHERE reminderId = :reminderId")
    suspend fun deleteLegal(reminderId: Long)

    @Insert
    suspend fun insertChecklist(items: List<ChecklistItemEntity>)

    @Query("DELETE FROM checklist_items WHERE reminderId = :reminderId")
    suspend fun deleteChecklist(reminderId: Long)
}
