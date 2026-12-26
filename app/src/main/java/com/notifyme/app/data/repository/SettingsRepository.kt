package com.notifyme.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.notifyme.app.domain.model.MessageTone
import com.notifyme.app.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

interface SettingsRepository {
    /** Emits current settings; falls back to defaults if the file cannot be read. */
    val settings: Flow<UserSettings>

    /** Write functions throw [IOException] if persisting fails; callers handle it. */
    suspend fun setDisplayName(name: String)
    suspend fun setPersonalizedMessages(enabled: Boolean)
    suspend fun setHideDetailsOnLockScreen(enabled: Boolean)
    suspend fun setTone(tone: MessageTone)
    suspend fun setNotificationPromptShown(shown: Boolean)
}

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<UserSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            UserSettings(
                displayName = prefs[Keys.DISPLAY_NAME].orEmpty(),
                personalizedMessages = prefs[Keys.PERSONALIZED_MESSAGES] ?: true,
                hideDetailsOnLockScreen = prefs[Keys.HIDE_DETAILS_ON_LOCK_SCREEN] ?: true,
                tone = MessageTone.fromStored(prefs[Keys.TONE]),
                notificationPromptShown = prefs[Keys.NOTIFICATION_PROMPT_SHOWN] ?: false,
            )
        }

    override suspend fun setDisplayName(name: String) {
        dataStore.edit { it[Keys.DISPLAY_NAME] = name }
    }

    override suspend fun setPersonalizedMessages(enabled: Boolean) {
        dataStore.edit { it[Keys.PERSONALIZED_MESSAGES] = enabled }
    }

    override suspend fun setHideDetailsOnLockScreen(enabled: Boolean) {
        dataStore.edit { it[Keys.HIDE_DETAILS_ON_LOCK_SCREEN] = enabled }
    }

    override suspend fun setTone(tone: MessageTone) {
        dataStore.edit { it[Keys.TONE] = tone.name }
    }

    override suspend fun setNotificationPromptShown(shown: Boolean) {
        dataStore.edit { it[Keys.NOTIFICATION_PROMPT_SHOWN] = shown }
    }

    private object Keys {
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val PERSONALIZED_MESSAGES = booleanPreferencesKey("personalized_messages")
        val HIDE_DETAILS_ON_LOCK_SCREEN = booleanPreferencesKey("hide_details_on_lock_screen")
        val TONE = stringPreferencesKey("message_tone")
        val NOTIFICATION_PROMPT_SHOWN = booleanPreferencesKey("notification_prompt_shown")
    }
}
