package com.notifyme.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.notifyme.app.NotifyMeApplication
import com.notifyme.app.data.repository.SettingsRepository
import com.notifyme.app.domain.model.AppLanguage
import com.notifyme.app.domain.model.MAX_DISPLAY_NAME_LENGTH
import com.notifyme.app.domain.model.MessageTone
import com.notifyme.app.domain.model.UserSettings
import com.notifyme.app.platform.locale.AppLanguageManager
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

data class SettingsUiState(
    val isLoading: Boolean = true,
    val settings: UserSettings = UserSettings(),
    val language: AppLanguage = AppLanguage.SYSTEM,
)

/** One-shot feedback shown as a snackbar. */
enum class SettingsMessage { SAVED, SAVE_FAILED }

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val languageManager: AppLanguageManager,
) : ViewModel() {

    private val language = MutableStateFlow(languageManager.current())

    val uiState: StateFlow<SettingsUiState> =
        combine(repository.settings, language) { settings, lang ->
            SettingsUiState(isLoading = false, settings = settings, language = lang)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SettingsUiState(),
        )

    private val messageChannel = Channel<SettingsMessage>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    fun saveDisplayName(raw: String) {
        persist(SettingsMessage.SAVED) {
            repository.setDisplayName(raw.trim().take(MAX_DISPLAY_NAME_LENGTH))
        }
    }

    fun setPersonalizedMessages(enabled: Boolean) = persist { repository.setPersonalizedMessages(enabled) }

    fun setHideDetailsOnLockScreen(enabled: Boolean) = persist { repository.setHideDetailsOnLockScreen(enabled) }

    fun setTone(tone: MessageTone) = persist { repository.setTone(tone) }

    /** Remember that the notification explanation was shown, so the user is never asked twice. */
    fun markNotificationPromptShown() = persist { repository.setNotificationPromptShown(true) }

    /** Applies the language; the activity is recreated by AppCompat, this ViewModel survives. */
    fun setLanguage(newLanguage: AppLanguage) {
        if (newLanguage == language.value) return
        language.value = newLanguage
        languageManager.apply(newLanguage)
    }

    private fun persist(successMessage: SettingsMessage? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                successMessage?.let { messageChannel.send(it) }
            } catch (e: IOException) {
                // Deliberately no logging of values; just tell the user.
                messageChannel.send(SettingsMessage.SAVE_FAILED)
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as NotifyMeApplication
                SettingsViewModel(app.container.settingsRepository, app.container.languageManager)
            }
        }
    }
}
