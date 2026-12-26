package com.notifyme.app.ui

import com.notifyme.app.domain.usecase.CompleteReminder
import com.notifyme.app.domain.usecase.ReopenReminder
import com.notifyme.app.testutil.FakeReminderRepository
import com.notifyme.app.testutil.testReminder
import com.notifyme.app.ui.common.ReminderActionMessage
import com.notifyme.app.ui.details.ReminderDetailsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/** JVM unit tests with a fake repository (not a device). */
@OptIn(ExperimentalCoroutinesApi::class)
class ReminderDetailsViewModelTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-22T10:00:00Z"), ZoneOffset.UTC)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(repo: FakeReminderRepository) = ReminderDetailsViewModel(
        reminderId = 1,
        repository = repo,
        completeReminderUseCase = CompleteReminder(repo, clock),
        reopenReminderUseCase = ReopenReminder(repo),
        clock = clock,
        zoneProvider = { ZoneOffset.UTC },
        tickMillis = Long.MAX_VALUE,
    )

    private val reminder = testReminder(1, LocalDateTime.of(2026, 11, 10, 9, 0))

    @Test fun archiveThenRestoreUpdatesTheLoadedReminder() = runTest {
        val repo = FakeReminderRepository(listOf(reminder))
        val vm = viewModel(repo)
        val messages = mutableListOf<ReminderActionMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.messages.collect { messages += it } }

        vm.archive()
        assertTrue(vm.uiState.value.reminder!!.isArchived)
        vm.restore()
        assertEquals(false, vm.uiState.value.reminder!!.isArchived)
        assertEquals(listOf(ReminderActionMessage.ARCHIVED, ReminderActionMessage.RESTORED), messages)
    }

    @Test fun deleteRemovesTheReminderAndReportsDeleted() = runTest {
        val repo = FakeReminderRepository(listOf(reminder))
        val vm = viewModel(repo)
        val messages = mutableListOf<ReminderActionMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.messages.collect { messages += it } }

        vm.delete()

        assertNull(repo.get(1))
        assertEquals(listOf(ReminderActionMessage.DELETED), messages)
    }

    @Test fun deletingAMissingReminderIsReportedAsNotAvailable() = runTest {
        val vm = viewModel(FakeReminderRepository())
        val messages = mutableListOf<ReminderActionMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.messages.collect { messages += it } }
        vm.delete()
        assertEquals(listOf(ReminderActionMessage.NOT_AVAILABLE), messages)
    }
}
