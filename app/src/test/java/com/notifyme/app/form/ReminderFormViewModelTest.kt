package com.notifyme.app.form

import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.testutil.FakeReminderRepository
import com.notifyme.app.testutil.testReminder
import com.notifyme.app.ui.form.FormError
import com.notifyme.app.ui.form.FormEvent
import com.notifyme.app.ui.form.ReminderFormViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderFormViewModelTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(id: Long?, repo: FakeReminderRepository) =
        ReminderFormViewModel(id, repo) { ZoneOffset.UTC }

    private fun TestScope.collect(vm: ReminderFormViewModel): MutableList<FormEvent> {
        val events = mutableListOf<FormEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        return events
    }

    private val due = LocalDateTime.of(2026, 11, 5, 9, 0)

    // ---------- create ----------

    @Test fun savingAnEmptyFormShowsErrorsAndWritesNothing() = runTest {
        val repo = FakeReminderRepository()
        val vm = vm(null, repo)
        vm.save()
        assertEquals(setOf(FormError.TITLE_REQUIRED, FormError.DATE_REQUIRED), vm.state.value.errors)
        assertEquals(0, repo.saveCalls)
        assertFalse(vm.state.value.isSaving)
    }

    @Test fun errorsStayLiveAfterFirstAttemptAndClearWhenFixed() = runTest {
        val vm = vm(null, FakeReminderRepository())
        vm.save()
        vm.update { it.copy(title = "Rent") }
        assertEquals(setOf(FormError.DATE_REQUIRED), vm.state.value.errors)
        vm.update { it.copy(dueDate = LocalDate.of(2026, 11, 5)) }
        assertTrue(vm.state.value.errors.isEmpty())
    }

    @Test fun validFormCreatesAReminderWithAlertsAndEmitsSaved() = runTest {
        val repo = FakeReminderRepository()
        val vm = vm(null, repo)
        val events = collect(vm)
        vm.update {
            it.copy(
                type = ReminderType.BILL, title = "  Water  ", dueDate = LocalDate.of(2026, 11, 5),
                alertOffsets = setOf(10080, 1440, 0),
            )
        }
        vm.save()
        val saved = repo.reminders.value.single()
        assertEquals("Water", saved.title)
        assertEquals(LocalDateTime.of(2026, 11, 5, 9, 0), saved.dueLocal)
        assertEquals(listOf(10080, 1440, 0), saved.advanceAlerts.map { it.offsetMinutes })
        assertEquals(listOf<FormEvent>(FormEvent.Saved(updated = false, hasAlerts = true)), events)
    }

    @Test fun repositoryRejectingTheSaveShowsFailureAndAllowsRetry() = runTest {
        val repo = FakeReminderRepository().apply { failSave = true }
        val vm = vm(null, repo)
        val events = collect(vm)
        vm.update { it.copy(title = "Rent", dueDate = LocalDate.of(2026, 11, 5)) }
        vm.save()
        assertEquals(listOf<FormEvent>(FormEvent.SaveFailed), events)
        assertFalse(vm.state.value.isSaving)
        assertEquals("Rent", vm.state.value.form.title) // user input is kept

        repo.failSave = false
        vm.save()
        assertEquals(FormEvent.Saved(updated = false, hasAlerts = true), events.last())
        assertEquals(1, repo.reminders.value.size)
    }

    @Test fun doubleTapOnSaveCreatesOnlyOneReminder() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeReminderRepository().apply { saveGate = gate }
        val vm = vm(null, repo)
        val events = collect(vm)
        vm.update { it.copy(title = "Rent", dueDate = LocalDate.of(2026, 11, 5)) }

        vm.save()
        vm.save()
        vm.save()
        assertTrue(vm.state.value.isSaving)
        gate.complete(Unit)

        assertEquals(1, repo.saveCalls)
        assertEquals(1, repo.reminders.value.size)
        assertEquals(1, events.count { it is FormEvent.Saved })
        vm.save() // still ignored after success: the screen is closing
        assertEquals(1, repo.saveCalls)
    }

    // ---------- edit ----------

    @Test fun editLoadsTheStoredReminderIntoTheForm() = runTest {
        val repo = FakeReminderRepository(listOf(testReminder(7, due, title = "Old")))
        val vm = vm(7, repo)
        val s = vm.state.value
        assertTrue(s.isEditing)
        assertFalse(s.isLoading)
        assertEquals("Old", s.form.title)
        assertEquals(LocalDate.of(2026, 11, 5), s.form.dueDate)
    }

    @Test fun editSavesToTheSameIdAndKeepsCompletionHistory() = runTest {
        val repo = FakeReminderRepository(listOf(testReminder(7, due, title = "Old")))
        repo.recordCompletion(7, Instant.parse("2026-10-22T10:00:00Z"), null) // completed + 1 history row
        val vm = vm(7, repo)
        val events = collect(vm)

        vm.update { it.copy(title = "New title", description = "Changed") }
        vm.save()

        val stored = repo.reminders.value.single()
        assertEquals(7L, stored.id)
        assertEquals("New title", stored.title)
        assertTrue(stored.isCompleted)                 // completion state preserved
        assertEquals(1, repo.history.value.size)        // history untouched
        assertEquals(FormEvent.Saved(updated = true), events.single())
    }

    @Test fun cancellingWithoutSavingChangesNothing() = runTest {
        val repo = FakeReminderRepository(listOf(testReminder(7, due, title = "Old")))
        val vm = vm(7, repo)
        vm.update { it.copy(title = "Unsaved edit") }
        // Cancel = leaving the screen; the ViewModel never wrote anything.
        assertEquals(0, repo.saveCalls)
        assertEquals("Old", repo.reminders.value.single().title)
    }

    @Test fun editingAMissingReminderShowsNotFoundAndCannotSave() = runTest {
        val repo = FakeReminderRepository()
        val vm = vm(99, repo)
        assertTrue(vm.state.value.notFound)
        vm.save()
        assertEquals(0, repo.saveCalls)
    }

    @Test fun editingPreservesOriginalTypeAndDisabledAlertsAcrossSave() = runTest {
        val disabled = com.notifyme.app.domain.model.AdvanceAlert(id = 21L, offsetMinutes = 1440, enabled = false)
        val enabled = com.notifyme.app.domain.model.AdvanceAlert(id = 22L, offsetMinutes = 0, enabled = true)
        val repo = FakeReminderRepository(
            listOf(
                testReminder(7, due, title = "Old", advanceAlerts = listOf(disabled, enabled)),
            ),
        )
        val vm = vm(7, repo)
        assertEquals(ReminderType.PERSONAL_EVENT, vm.state.value.originalType)
        assertEquals(listOf(disabled), vm.state.value.form.disabledAlerts)
        assertEquals(setOf(0), vm.state.value.form.alertOffsets)

        vm.update { it.copy(title = "Renamed") }
        vm.save()

        assertEquals(listOf(disabled, enabled), repo.reminders.value.single().advanceAlerts)
    }
}
