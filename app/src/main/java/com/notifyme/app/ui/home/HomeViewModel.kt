package com.notifyme.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.notifyme.app.NotifyMeApplication
import com.notifyme.app.data.repository.ReminderRepository
import com.notifyme.app.data.repository.SettingsRepository
import com.notifyme.app.domain.model.ReminderFilter
import com.notifyme.app.domain.usecase.CompleteReminder
import com.notifyme.app.domain.usecase.RestoreReminder
import com.notifyme.app.ui.common.ReminderActionMessage
import com.notifyme.app.ui.common.toMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * Home screen state. Room (via the repository) is the single source of truth: pending reminders
 * and history are observed as Flows and combined with a once-a-minute clock tick so that
 * Overdue/Today status stays correct while the screen is open.
 */
class HomeViewModel(
    private val repository: ReminderRepository,
    private val settingsRepository: SettingsRepository,
    private val completeReminderUseCase: CompleteReminder,
    private val clock: Clock = Clock.systemUTC(),
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val tickMillis: Long = 60_000L,
    private val restoreReminderUseCase: RestoreReminder = RestoreReminder(repository),
) : ViewModel() {

    private val filter = MutableStateFlow(ReminderFilter.ALL)
    private val reloadToken = MutableStateFlow(0)
    private val completing = MutableStateFlow(false)

    private fun ticker(): Flow<Instant> = flow {
        while (true) {
            emit(clock.instant())
            delay(tickMillis)
        }
    }

    val uiState: StateFlow<HomeUiState> = reloadToken
        .flatMapLatest {
            combine(
                repository.observeActive(),
                combine(repository.observeHistory(), repository.observeArchived()) { history, archived -> history to archived },
                settingsRepository.settings,
                filter,
                ticker(),
            ) { active, (history, archived), settings, currentFilter, now ->
                buildHomeState(active, history, settings, currentFilter, now, zoneProvider(), archived)
            }.catch {
                // No data is logged; the UI shows a generic error with a retry action.
                emit(HomeUiState(isLoading = false, hasError = true, filter = filter.value))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private val messageChannel = Channel<ReminderActionMessage>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    fun setFilter(newFilter: ReminderFilter) {
        filter.value = newFilter
    }

    /** Re-subscribes to the database after an error. */
    fun retry() {
        reloadToken.value += 1
    }

    /** Ignores repeated taps while a completion is running (prevents duplicate history rows). */
    fun completeReminder(reminderId: Long) {
        if (!completing.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                messageChannel.send(completeReminderUseCase(reminderId).toMessage())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                messageChannel.send(ReminderActionMessage.FAILED)
            } finally {
                completing.value = false
            }
        }
    }

    /** Restores an archived reminder; its alerts are rescheduled by the scheduling repository. */
    fun restoreReminder(reminderId: Long) {
        if (!completing.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                messageChannel.send(restoreReminderUseCase(reminderId).toMessage(ReminderActionMessage.RESTORED))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                messageChannel.send(ReminderActionMessage.FAILED)
            } finally {
                completing.value = false
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as NotifyMeApplication
                val container = app.container
                HomeViewModel(
                    repository = container.reminderRepository,
                    settingsRepository = container.settingsRepository,
                    completeReminderUseCase = container.completeReminder,
                    restoreReminderUseCase = container.restoreReminder,
                )
            }
        }
    }
}
