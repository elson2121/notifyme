package com.notifyme.app.domain.model

/** Maximum length of the local display name. */
const val MAX_DISPLAY_NAME_LENGTH = 40

/** Tone of the reminder greeting. [OFF] omits the greeting even when personalization is on. */
enum class MessageTone {
    FRIENDLY,
    CALM,
    PROFESSIONAL,
    LIGHTLY_PLAYFUL,
    OFF;

    companion object {
        val Default = FRIENDLY

        /** Safely parses a stored value; unknown or missing values fall back to [Default]. */
        fun fromStored(value: String?): MessageTone =
            entries.firstOrNull { it.name == value } ?: Default
    }
}

/** In-app language choice. [tag] is a BCP-47 language tag; empty means "follow the system". */
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    AMHARIC("am"),
}

/** Small local preferences. Local-only profile: not an account, never sent anywhere. */
data class UserSettings(
    val displayName: String = "",
    val personalizedMessages: Boolean = true,
    /** When on, the lock screen shows only a generic message. Default on (privacy by default). */
    val hideDetailsOnLockScreen: Boolean = true,
    val tone: MessageTone = MessageTone.Default,
    /** True once the notification-permission explanation has been shown (never ask twice). */
    val notificationPromptShown: Boolean = false,
)
