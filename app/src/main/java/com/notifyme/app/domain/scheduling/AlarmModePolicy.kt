package com.notifyme.app.domain.scheduling

enum class AlarmMode { EXACT, INEXACT }

/**
 * Exact alarms are justified only for time-sensitive alerts (less than a day before the deadline,
 * including "at due time") and only when Android currently allows them. Everything else, and every
 * alert when exact access is missing or revoked, uses an inexact alarm that may arrive late.
 */
object AlarmModePolicy {
    const val EXACT_BELOW_MINUTES = 24 * 60

    fun choose(offsetMinutes: Int, exactAllowed: Boolean): AlarmMode =
        if (exactAllowed && offsetMinutes < EXACT_BELOW_MINUTES) AlarmMode.EXACT else AlarmMode.INEXACT
}
