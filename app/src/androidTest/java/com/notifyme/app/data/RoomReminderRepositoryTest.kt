package com.notifyme.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.notifyme.app.data.local.db.NotifyMeDatabase
import com.notifyme.app.data.repository.RoomReminderRepository
import com.notifyme.app.domain.model.AdvanceAlert
import com.notifyme.app.domain.model.BillKind
import com.notifyme.app.domain.model.ChecklistItem
import com.notifyme.app.domain.model.LegalDetails
import com.notifyme.app.domain.model.LegalKind
import com.notifyme.app.domain.model.Money
import com.notifyme.app.domain.model.Recurrence
import com.notifyme.app.domain.model.RecurrenceUnit
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.domain.model.ZonePolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Runs on a device/emulator against a REAL in-memory Room database:
 * ./gradlew connectedDebugAndroidTest
 * (Written but not executed by the author: no Android SDK was available.)
 */
@RunWith(AndroidJUnit4::class)
class RoomReminderRepositoryTest {
    private lateinit var db: NotifyMeDatabase
    private lateinit var repo: RoomReminderRepository
    private val clock = Clock.fixed(Instant.parse("2026-10-22T10:00:00Z"), ZoneOffset.UTC)
    private val addis = ZoneId.of("Africa/Addis_Ababa")
    private var deviceZone: ZoneId = ZoneOffset.UTC

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            NotifyMeDatabase::class.java,
        ).allowMainThreadQueries().build()
        repo = RoomReminderRepository(db, clock) { deviceZone }
    }

    @After fun tearDown() = db.close()

    private fun bill() = Reminder(
        type = ReminderType.BILL,
        billKind = BillKind.RENT,
        title = "Rent",
        description = "Monthly",
        dueLocal = LocalDateTime.of(2026, 12, 1, 8, 15),
        zoneId = addis,
        zonePolicy = ZonePolicy.FLOATING,
        amount = Money(450_000, "ETB"),
        recurrence = Recurrence.quarterly(),
        advanceAlerts = listOf(AdvanceAlert(offsetMinutes = 10080), AdvanceAlert(offsetMinutes = 0)),
        checklist = listOf(ChecklistItem(text = "A", isDone = true), ChecklistItem(text = "B")),
    )

    @Test fun createdReminderLoadsBackExactly() = runBlocking {
        val id = repo.save(bill())
        val loaded = repo.get(id)!!
        assertEquals(LocalDateTime.of(2026, 12, 1, 8, 15), loaded.dueLocal)
        assertEquals(addis, loaded.zoneId)
        assertFalse(loaded.allDay)
        assertEquals(Money(450_000, "ETB"), loaded.amount)
        assertEquals(Recurrence.quarterly(), loaded.recurrence)
        assertEquals(listOf(10080, 0), loaded.advanceAlerts.map { it.offsetMinutes })
        assertEquals(listOf("A", "B"), loaded.checklist.map { it.text })
        assertEquals(clock.instant(), loaded.createdAt)
        assertTrue(repo.observeActive().first().any { it.id == id })
    }

    @Test fun legalDetailsPersist() = runBlocking {
        val id = repo.save(
            bill().copy(
                type = ReminderType.LEGAL, billKind = null, amount = null, recurrence = null,
                legal = LegalDetails(LegalKind.HEARING, "C-1", "Court", "Client", "Note"),
            ),
        )
        assertEquals(LegalDetails(LegalKind.HEARING, "C-1", "Court", "Client", "Note"), repo.get(id)!!.legal)
    }

    @Test fun editKeepsIdCreatedAtAndCompletionHistory() = runBlocking {
        val id = repo.save(bill())
        repo.recordCompletion(id, Instant.parse("2026-10-23T09:00:00Z"), "paid") // recurring: history + next occurrence
        val before = repo.get(id)!!

        repo.save(before.copy(title = "Rent (updated)", advanceAlerts = listOf(AdvanceAlert(offsetMinutes = 1440))))

        val after = repo.get(id)!!
        assertEquals(id, after.id)
        assertEquals("Rent (updated)", after.title)
        assertEquals(before.createdAt, after.createdAt)
        assertEquals(listOf(1440), after.advanceAlerts.map { it.offsetMinutes })
        assertEquals(1, repo.observeHistoryForReminder(id).first().size)
    }

    @Test fun editingACompletedReminderKeepsItCompleted() = runBlocking {
        val id = repo.save(bill().copy(recurrence = null))
        repo.recordCompletion(id, Instant.parse("2026-10-23T09:00:00Z"), null)
        val completed = repo.get(id)!!
        assertTrue(completed.isCompleted)

        repo.save(completed.copy(title = "Renamed"))

        val after = repo.get(id)!!
        assertTrue(after.isCompleted)
        assertEquals(1, repo.observeHistory().first().size)
    }

    @Test fun alertRowIdsStayStableForUnchangedOffsets() = runBlocking {
        val id = repo.save(bill())
        val idAt7Days = db.advanceAlertDao().getForReminder(id).first { it.offsetMinutes == 10080 }.id
        repo.save(repo.get(id)!!.copy(advanceAlerts = listOf(AdvanceAlert(offsetMinutes = 10080), AdvanceAlert(offsetMinutes = 1440))))
        val rows = db.advanceAlertDao().getForReminder(id)
        assertEquals(listOf(10080, 1440), rows.map { it.offsetMinutes })
        assertEquals(idAt7Days, rows.first { it.offsetMinutes == 10080 }.id)
    }

    @Test fun reopenRestoresActiveStateAndKeepsHistory() = runBlocking {
        val id = repo.save(bill().copy(recurrence = null))
        repo.recordCompletion(id, Instant.parse("2026-10-23T09:00:00Z"), null)
        assertTrue(repo.observeActive().first().none { it.id == id })

        repo.reopen(id)

        assertFalse(repo.get(id)!!.isCompleted)
        assertTrue(repo.observeActive().first().any { it.id == id })
        assertEquals(1, repo.observeHistory().first().size)
    }

    @Test fun invalidReminderIsRejectedAndNothingIsStored() = runBlocking {
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.save(bill().copy(title = " ")) } }
        assertTrue(repo.observeActive().first().isEmpty())
        assertNotNull(repo) // database remains usable
    }

    @Test fun completingARepeatingReminderMovesItAndKeepsTheIntendedDay() = runBlocking {
        val id = repo.save(
            bill().copy(
                dueLocal = LocalDateTime.of(2026, 10, 31, 8, 0),
                recurrence = Recurrence(RecurrenceUnit.MONTH, 1, anchorDay = 31),
            ),
        )
        val completedAt = Instant.parse("2026-10-22T10:00:00Z")

        repo.recordCompletion(id, completedAt, null)
        val afterFirst = repo.get(id)!!
        assertFalse(afterFirst.isCompleted)
        assertEquals(LocalDateTime.of(2026, 11, 30, 8, 0), afterFirst.dueLocal) // Nov has 30 days
        assertEquals(31, afterFirst.recurrence?.anchorDay)
        assertEquals(Instant.parse("2026-11-30T08:00:00Z").toEpochMilli(), db.reminderDao().getEntity(id)!!.dueAt)

        repo.recordCompletion(id, completedAt, null)
        assertEquals(LocalDateTime.of(2026, 12, 31, 8, 0), repo.get(id)!!.dueLocal) // back to the 31st
        assertEquals(2, repo.observeHistoryForReminder(id).first().size)
    }

    @Test fun aRepeatingReminderThatReachedItsEndDateIsCompleted() = runBlocking {
        val id = repo.save(
            bill().copy(
                dueLocal = LocalDateTime.of(2026, 10, 31, 8, 0),
                recurrence = Recurrence(RecurrenceUnit.MONTH, 1, endDate = java.time.LocalDate.of(2026, 11, 15), anchorDay = 31),
            ),
        )
        repo.recordCompletion(id, Instant.parse("2026-10-22T10:00:00Z"), null)
        assertTrue(repo.get(id)!!.isCompleted) // next would be Nov 30, after the end date
    }

    @Test fun refreshDueTimesFollowsTheDeviceZoneForFloatingReminders() = runBlocking {
        val id = repo.save(bill()) // FLOATING 2026-12-01 08:15, saved while the device zone is UTC
        val before = db.reminderDao().getEntity(id)!!.dueAt
        deviceZone = addis
        assertEquals(1, repo.refreshDueTimes())
        val after = db.reminderDao().getEntity(id)!!.dueAt
        assertEquals(3 * 60 * 60 * 1000L, before - after) // 08:15 in Addis is 3 hours earlier in UTC
        assertEquals(0, repo.refreshDueTimes())           // nothing more to change
    }

    @Test fun inactiveAlertKeysListOnlyAlertsOfCompletedOrArchivedReminders() = runBlocking {
        val open = repo.save(bill().copy(recurrence = null, advanceAlerts = listOf(AdvanceAlert(offsetMinutes = 0))))
        val done = repo.save(bill().copy(recurrence = null, advanceAlerts = listOf(AdvanceAlert(offsetMinutes = 1440), AdvanceAlert(offsetMinutes = 0))))
        val archived = repo.save(bill().copy(recurrence = null, advanceAlerts = listOf(AdvanceAlert(offsetMinutes = 60))))
        repo.recordCompletion(done, Instant.parse("2026-10-22T10:00:00Z"), null)
        repo.archive(archived)
        val keys = db.advanceAlertDao().getInactiveAlertKeys().map { it.reminderId to it.offsetMinutes }.toSet()
        assertEquals(setOf(done to 1440, done to 0, archived to 60), keys)
        assertFalse(keys.any { it.first == open })
        repo.reopen(done)
        assertEquals(setOf(archived to 60), db.advanceAlertDao().getInactiveAlertKeys().map { it.reminderId to it.offsetMinutes }.toSet())
    }
}
