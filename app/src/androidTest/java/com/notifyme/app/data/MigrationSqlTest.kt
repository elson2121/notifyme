package com.notifyme.app.data

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.notifyme.app.data.local.db.Migrations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Checks the version 1 -> 2 migration statement on a real SQLite database holding an existing row:
 * the column is added, the row survives untouched, and the new value is NULL.
 * (A full Room upgrade test needs the exported 1.json schema; see PROJECT_CONTEXT.md for the
 * manual upgrade check on a device that already has Stage 6 data.)
 */
@RunWith(AndroidJUnit4::class)
class MigrationSqlTest {

    @Test fun addingTheAnchorDayColumnKeepsExistingRows() {
        val db = SQLiteDatabase.create(null)
        try {
            db.execSQL("CREATE TABLE reminders (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, recurrenceUnit TEXT)")
            db.execSQL("INSERT INTO reminders (title, recurrenceUnit) VALUES ('Rent', 'MONTH')")

            db.execSQL(Migrations.ADD_ANCHOR_DAY_SQL)

            val columns = mutableListOf<String>()
            db.rawQuery("PRAGMA table_info(reminders)", null).use { c ->
                while (c.moveToNext()) columns += c.getString(c.getColumnIndexOrThrow("name"))
            }
            assertTrue("recurrenceAnchorDay" in columns)
            db.rawQuery("SELECT title, recurrenceUnit, recurrenceAnchorDay FROM reminders", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Rent", c.getString(0))
                assertEquals("MONTH", c.getString(1))
                assertTrue(c.isNull(2))
                assertEquals(1, c.count)
            }
        } finally {
            db.close()
        }
    }

    @Test fun migrationIsRegisteredFromVersion1To2() {
        assertEquals(1, Migrations.MIGRATION_1_2.startVersion)
        assertEquals(2, Migrations.MIGRATION_1_2.endVersion)
        assertTrue(Migrations.ALL.contains(Migrations.MIGRATION_1_2))
    }
}
