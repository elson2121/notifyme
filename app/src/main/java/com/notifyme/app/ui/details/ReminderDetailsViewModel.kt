package com.notifyme.app.ui.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.notifyme.app.NotifyMeApplication
import com.notifyme.app.data.repository.ReminderRepository
import com.notifyme.app.domain.model.CompletionRecord
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderStatus
import com.notifyme.app.domain.model.ReminderStatusClassifier
import com.notifyme.app.domain.usecase.ArchiveReminder
import com.notifyme.app.domain.usecase.CompleteReminder
import com.notifyme.app.domain.usecase.DeleteReminder
import com.notifyme.app.domain.usecase.RestoreReminder
import com.notifyme.app.domain.usecase.ReopenReminder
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
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

data class ReminderDetailsUiState(
    val isLoading: Boolean = true,
    val hasError: Boolean = false,
    /** Null after loading means the reminder does not exist (any more). */
    val reminder: Reminder? = null,
    val status: ReminderStatus? = null,
    val history: List<CompletionRecord> = emptyList(),
)

class ReminderDetailsViewModel(
    private val reminderId: Long,
    private val repository: ReminderRepository,
    private val completeReminderUseCase: CompleteReminder,
    private val reopenReminderUseCase: ReopenReminder,
    private val clock: Clock = Clock.systemUTC(),
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val tickMillis: Long = 60_000L,
    private val archiveReminderUseCase: ArchiveReminder = ArchiveReminder(repository),
    private val restoreReminderUseCase: RestoreReminder = RestoreReminder(repository),
    private val deleteReminderUseCase: DeleteReminder = DeleteReminder(repository),
) : ViewModel() {

    private val completing = MutableStateFlow(false)

    private fun ticker(): Flow<Instant> = flow {
        while (true) {
            emit(clock.instant())
            delay(tickMillis)
        }
    }

    val uiState: StateFlow<ReminderDetailsUiState> = combine(
        repository.observe(reminderId),
        repository.observeHistoryForReminder(reminderId),
        ticker(),
    ) { reminder, history, now ->
        ReminderDetailsUiState(
            isLoading = false,
            reminder = reminder,
            status = reminder?.let { ReminderStatusClassifier.classify(it, now, zoneProvider()) },
            history = history,
        )
    }
        .catch { emit(ReminderDetailsUiState(isLoading = false, hasError = true)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReminderDetailsUiState())

    private val messageChannel = Channel<ReminderActionMessage>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    fun complete() = runExclusive { completeReminderUseCase(reminderId).toMessage() }

    fun reopen() = runExclusive { reopenReminderUseCase(reminderId).toMessage() }

    fun archive() = runExclusive { archiveReminderUseCase(reminderId).toMessage(ReminderActionMessage.ARCHIVED) }

    fun restore() = runExclusive { restoreReminderUseCase(reminderId).toMessage(ReminderActionMessage.RESTORED) }

    /** Only called after the screen's confirmation dialog. */
    fun delete() = runExclusive { deleteReminderUseCase(reminderId).toMessage(ReminderActionMessage.DELETED) }

    /** One action at a time: repeated taps while one is running are ignored (no duplicate history). */
    private fun runExclusive(action: suspend () -> ReminderActionMessage) {
        if (!completing.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                messageChannel.send(action())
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
        fun factory(reminderId: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as NotifyMeApplication
                val container = app.container
                ReminderDetailsViewModel(
                    reminderId = reminderId,
                    repository = container.reminderRepository,
                    completeReminderUseCase = container.completeReminder,
                    reopenReminderUseCase = container.reopenReminder,
                    archiveReminderUseCase = container.archiveReminder,
                    restoreReminderUseCase = container.restoreReminder,
                    deleteReminderUseCase = container.deleteReminder,
                )
            }
        }
    }
}
