package com.notifyme.app.ui.form

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.notifyme.app.NotifyMeApplication
import com.notifyme.app.data.repository.ReminderRepository
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

data class ReminderFormUiState(
    val isLoading: Boolean = false,
    val notFound: Boolean = false,
    val isEditing: Boolean = false,
    val originalType: ReminderType? = null,
    val form: ReminderFormState = ReminderFormState(),
    /** Shown only after the first Save attempt, then kept live while the user fixes fields. */
    val errors: Set<FormError> = emptySet(),
    val isSaving: Boolean = false,
)

sealed interface FormEvent {
    /** [hasAlerts] lets the UI ask for notification permission at a sensible moment. */
    data class Saved(val updated: Boolean, val hasAlerts: Boolean = false) : FormEvent
    data object SaveFailed : FormEvent
}

/**
 * Create (reminderId == null) or edit. Nothing is written until Save succeeds validation, so
 * Cancel/back can never change stored data. While a save is running, further Save taps are ignored.
 */
class ReminderFormViewModel(
    private val reminderId: Long?,
    private val repository: ReminderRepository,
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
) : ViewModel() {

    private val _state = MutableStateFlow(
        ReminderFormUiState(isLoading = reminderId != null, isEditing = reminderId != null),
    )
    val state: StateFlow<ReminderFormUiState> = _state.asStateFlow()

    private val eventChannel = Channel<FormEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    private var original: Reminder? = null
    private var submitAttempted = false

    init {
        if (reminderId != null) load(reminderId)
    }

    private fun load(id: Long) {
        viewModelScope.launch {
            try {
                val reminder = repository.get(id)
                if (reminder == null || reminder.isArchived) {
                    _state.update { it.copy(isLoading = false, notFound = true) }
                } else {
                    original = reminder
                    _state.update {
                        it.copy(
                            isLoading = false,
                            originalType = reminder.type,
                            form = reminder.toFormState(),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, notFound = true) }
            }
        }
    }

    fun update(transform: (ReminderFormState) -> ReminderFormState) {
        _state.update { current ->
            val form = transform(current.form)
            current.copy(form = form, errors = if (submitAttempted) validateForm(form) else emptySet())
        }
    }

    fun save() {
        val current = _state.value
        if (current.isLoading || current.notFound || current.isSaving) return
        submitAttempted = true
        val errors = validateForm(current.form)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors) }
            return
        }
        // Atomic guard against a double tap: only one caller can flip isSaving to true.
        if (!_state.compareAndSet(current, current.copy(isSaving = true, errors = emptySet()))) return

        viewModelScope.launch {
            try {
                repository.save(buildReminder(current.form, original, zoneProvider()))
                // Stay in the "saving" state: the screen closes, and this prevents a second create.
                eventChannel.send(FormEvent.Saved(updated = reminderId != null, hasAlerts = current.form.alertOffsets.isNotEmpty()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Nothing user-entered is logged. The user can fix and retry.
                _state.update { it.copy(isSaving = false) }
                eventChannel.send(FormEvent.SaveFailed)
            }
        }
    }

    companion object {
        fun factory(reminderId: Long?): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as NotifyMeApplication
                ReminderFormViewModel(reminderId, app.container.reminderRepository)
            }
        }
    }
}
