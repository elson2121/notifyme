package com.notifyme.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.notifyme.app.data.local.db.NotifyMeDatabase
import com.notifyme.app.data.repository.RoomReminderRepository
import com.notifyme.app.domain.model.AdvanceAlert
import com.notifyme.app.domain.model.BillKind
import com.notifyme.app.domain.model.Money
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.domain.model.ZonePolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Stage 10: the archive / restore / delete guarantees of Stage 9 were only covered with in-memory
 * fakes. These tests run them against a REAL in-memory Room database (real queries, real foreign
 * keys): ./gradlew connectedDebugAndroidTest
 * (Written but NOT executed by the author: no Android SDK or device was available.)
 */
@RunWith(AndroidJUnit4::class)
class RoomArchiveDeleteTest {
    private lateinit var db: NotifyMeDatabase
    private lateinit var repo: RoomReminderRepository
    private val clock = Clock.fixed(Instant.parse("2026-10-22T10:00:00Z"), ZoneOffset.UTC)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            NotifyMeDatabase::class.java,
        ).allowMainThreadQueries().build()
        repo = RoomReminderRepository(db, clock) { ZoneOffset.UTC }
    }

    @After fun tearDown() = db.close()

    private fun rent(title: String = "Rent") = Reminder(
        type = ReminderType.BILL,
        billKind = BillKind.RENT,
        title = title,
        dueLocal = LocalDateTime.of(2026, 12, 1, 8, 15),
        zoneId = ZoneOffset.UTC,
        zonePolicy = ZonePolicy.FLOATING,
        amount = Money(450_000, "ETB"),
        advanceAlerts = listOf(AdvanceAlert(offsetMinutes = 1440), AdvanceAlert(offsetMinutes = 0)),
    )

    @Test fun anArchivedReminderIsNotPendingAndRestoreBringsItBack() = runBlocking {
        val kept = repo.save(rent("Kept"))
        val archived = repo.save(rent("Archived"))

        repo.archive(archived)

        assertEquals(listOf(kept), repo.observeActive().first().map { it.id })
        assertEquals(listOf(archived), repo.observeArchived().first().map { it.id })
        assertTrue(repo.get(archived)!!.isArchived)

        repo.unarchive(archived)

        assertEquals(setOf(kept, archived), repo.observeActive().first().map { it.id }.toSet())
        assertTrue(repo.observeArchived().first().isEmpty())
        assertEquals(2, repo.get(archived)!!.advanceAlerts.size) // alerts were kept while archived
    }

    @Test fun deletingWithKeepHistoryRemovesTheReminderAndItsAlertsButKeepsTheHistoryEntry() = runBlocking {
        val id = repo.save(rent())
        repo.recordCompletion(id, clock.instant(), note = null)

        repo.deleteReminder(id, keepHistory = true)

        assertNull(repo.get(id))
        assertTrue(db.advanceAlertDao().getForReminder(id).isEmpty()) // cascade
        val history = repo.observeHistory().first()
        assertEquals(1, history.size)
        assertEquals("Rent", history.single().title)               // snapshot survives
        assertNull(history.single().reminderId)                     // detached (SET NULL)
    }

    @Test fun deletingWithoutKeepHistoryErasesTheHistoryToo() = runBlocking {
        val id = repo.save(rent())
        repo.recordCompletion(id, clock.instant(), note = null)

        repo.deleteReminder(id, keepHistory = false)

        assertNull(repo.get(id))
        assertTrue(repo.observeHistory().first().isEmpty())
    }

    @Test fun deletingOneReminderLeavesOthersAndTheirAlertsUntouched() = runBlocking {
        val gone = repo.save(rent("Gone"))
        val other = repo.save(rent("Other"))

        repo.deleteReminder(gone, keepHistory = true)

        assertEquals(listOf(other), repo.observeActive().first().map { it.id })
        assertEquals(2, db.advanceAlertDao().getForReminder(other).size)
    }
}
