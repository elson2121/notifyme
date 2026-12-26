package com.notifyme.app.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.notifyme.app.data.local.db.dao.AdvanceAlertDao
import com.notifyme.app.data.local.db.dao.CompletionDao
import com.notifyme.app.data.local.db.dao.LegalChecklistDao
import com.notifyme.app.data.local.db.dao.ReminderDao
import com.notifyme.app.data.local.db.entity.AdvanceAlertEntity
import com.notifyme.app.data.local.db.entity.ChecklistItemEntity
import com.notifyme.app.data.local.db.entity.CompletionRecordEntity
import com.notifyme.app.data.local.db.entity.LegalDetailsEntity
import com.notifyme.app.data.local.db.entity.ReminderEntity

/**
 * Local SQLite database via Room. NOTE: the database file is NOT encrypted. It lives in the app's
 * private storage (other apps cannot read it on a non-rooted device), but it is plain SQLite.
 *
 * Version history: 1 = initial schema; 2 = adds reminders.recurrenceAnchorDay (nullable).
 * Version strategy: Every future schema change MUST bump
 * [version], add a [Migration] to [Migrations.ALL], and commit the exported schema JSON from
 * app/schemas. Destructive migration is never enabled, so user data is never silently erased.
 */
@Database(
    entities = [
        ReminderEntity::class,
        AdvanceAlertEntity::class,
        LegalDetailsEntity::class,
        ChecklistItemEntity::class,
        CompletionRecordEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class NotifyMeDatabase : RoomDatabase() {

    abstract fun reminderDao(): ReminderDao
    abstract fun advanceAlertDao(): AdvanceAlertDao
    abstract fun legalChecklistDao(): LegalChecklistDao
    abstract fun completionDao(): CompletionDao

    companion object {
        const val NAME = "notifyme.db"

        /** Builds the database. Room opens it lazily on a background thread at first use. */
        fun create(context: Context): NotifyMeDatabase =
            Room.databaseBuilder(context.applicationContext, NotifyMeDatabase::class.java, NAME)
                .addMigrations(*Migrations.ALL)
                .build()
    }
}

/** All schema migrations, in order. Existing rows are kept; no destructive fallback exists. */
object Migrations {
    /** Plain nullable column: existing reminders keep every value and get NULL here. */
    const val ADD_ANCHOR_DAY_SQL = "ALTER TABLE reminders ADD COLUMN recurrenceAnchorDay INTEGER"

    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(ADD_ANCHOR_DAY_SQL)
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
