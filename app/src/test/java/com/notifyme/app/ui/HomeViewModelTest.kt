package com.notifyme.app.ui

import com.notifyme.app.domain.model.Recurrence
import com.notifyme.app.domain.model.ReminderFilter
import com.notifyme.app.domain.model.UserSettings
import com.notifyme.app.domain.usecase.CompleteReminder
import com.notifyme.app.testutil.FakeReminderRepository
import com.notifyme.app.testutil.FakeSettingsRepository
import com.notifyme.app.testutil.testReminder
import com.notifyme.app.ui.common.ReminderActionMessage
import com.notifyme.app.ui.home.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-22T10:00:00Z"), ZoneOffset.UTC)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        repo: FakeReminderRepository,
        settings: FakeSettingsRepository = FakeSettingsRepository(),
    ) = HomeViewModel(
        repository = repo,
        settingsRepository = settings,
        completeReminderUseCase = CompleteReminder(repo, clock),
        clock = clock,
        zoneProvider = { ZoneOffset.UTC },
        tickMillis = Long.MAX_VALUE,
    )

    private val overdue = testReminder(1, LocalDateTime.of(2026, 10, 21, 9, 0))
    private val today = testReminder(2, LocalDateTime.of(2026, 10, 22, 18, 0))
    private val monthly = testReminder(3, LocalDateTime.of(2026, 10, 30, 9, 0), recurrence = Recurrence.monthly())

    @Test fun emptyDatabaseLeavesLoadingAndShowsEmptyState() = runTest {
        val vm = viewModel(FakeReminderRepository())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.hasError)
        assertEquals(0, state.pendingTotal)
        assertTrue(state.items.isEmpty())
    }

    @Test fun stateFollowsDatabaseChangesReactively() = runTest {
        val repo = FakeReminderRepository(listOf(overdue))
        val vm = viewModel(repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        assertEquals(1, vm.uiState.value.counts.overdue)
        repo.reminders.value = listOf(overdue, today)
        assertEquals(1, vm.uiState.value.counts.today)
        assertEquals(2, vm.uiState.value.pendingTotal)
    }

    @Test fun selectingAFilterNarrowsTheList() = runTest {
        val vm = viewModel(FakeReminderRepository(listOf(overdue, today)))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        vm.setFilter(ReminderFilter.OVERDUE)
        assertEquals(listOf(1L), vm.uiState.value.items.map { it.reminder.id })
    }

    @Test fun repositoryFailureShowsErrorAndRetryRecovers() = runTest {
        val repo = FakeReminderRepository(listOf(today)).apply { failObserve = true }
        val vm = viewModel(repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        assertTrue(vm.uiState.value.hasError)
        repo.failObserve = false
        vm.retry()
        assertFalse(vm.uiState.value.hasError)
        assertEquals(1, vm.uiState.value.pendingTotal)
    }

    @Test fun completingMovesReminderToHistoryAndReportsSuccess() = runTest {
        val repo = FakeReminderRepository(listOf(overdue, today))
        val vm = viewModel(repo)
        val messages = mutableListOf<ReminderActionMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.messages.collect { messages += it } }

        vm.completeReminder(1)

        assertEquals(listOf(ReminderActionMessage.COMPLETED), messages)
        assertEquals(1, vm.uiState.value.pendingTotal)
        assertEquals(1, vm.uiState.value.counts.completed)
        assertEquals(1, repo.history.value.size)
    }

    @Test fun completingTwiceKeepsASingleHistoryEntry() = runTest {
        val repo = FakeReminderRepository(listOf(overdue))
        val vm = viewModel(repo)
        val messages = mutableListOf<ReminderActionMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.messages.collect { messages += it } }

        vm.completeReminder(1)
        vm.completeReminder(1)

        assertEquals(1, repo.history.value.size)
        assertEquals(
            listOf(ReminderActionMessage.COMPLETED, ReminderActionMessage.ALREADY_COMPLETED),
            messages,
        )
    }

    @Test fun completingARepeatingReminderMovesItToItsNextDateAndKeepsItPending() = runTest {
        val repo = FakeReminderRepository(listOf(monthly))
        val vm = viewModel(repo)
        val messages = mutableListOf<ReminderActionMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.messages.collect { messages += it } }

        vm.completeReminder(3)

        assertEquals(listOf(ReminderActionMessage.COMPLETED), messages)
        assertEquals(1, repo.history.value.size)
        assertEquals(1, vm.uiState.value.pendingTotal)
        assertEquals(LocalDateTime.of(2026, 11, 30, 9, 0), vm.uiState.value.items.single().reminder.dueLocal)
    }

    @Test fun greetingRespectsPersonalizationSetting() = runTest {
        val settings = FakeSettingsRepository(UserSettings(displayName = "Elson"))
        val vm = viewModel(FakeReminderRepository(), settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        assertEquals("Elson", vm.uiState.value.greetingName)
        settings.setPersonalizedMessages(false)
        assertEquals("", vm.uiState.value.greetingName)
    }

    @Test fun archivedFilterShowsArchivedRemindersAndRestoreReturnsThemToThePendingList() = runTest {
        val archived = testReminder(7, LocalDateTime.of(2026, 10, 30, 9, 0), isArchived = true)
        val repo = FakeReminderRepository(listOf(today, archived))
        val vm = viewModel(repo)
        val messages = mutableListOf<ReminderActionMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.messages.collect { messages += it } }

        assertEquals(1, vm.uiState.value.pendingTotal)            // archived is not pending
        vm.setFilter(ReminderFilter.ARCHIVED)
        assertEquals(listOf(7L), vm.uiState.value.archived.map { it.id })

        vm.restoreReminder(7)

        assertEquals(listOf(ReminderActionMessage.RESTORED), messages)
        assertTrue(vm.uiState.value.archived.isEmpty())
        assertEquals(2, vm.uiState.value.pendingTotal)
    }
}
