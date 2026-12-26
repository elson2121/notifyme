package com.notifyme.app.domain.scheduling

import com.notifyme.app.data.repository.ReminderRepository
import com.notifyme.app.data.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

enum class DeliveryOutcome {
    DELIVERED,
    REMINDER_MISSING,
    REMINDER_INACTIVE,
    ALERT_REMOVED,
    SCHEDULE_CHANGED,
    TOO_LATE,
    NOTIFICATIONS_DISABLED,
    FAILED,
}

/**
 * Runs when an alarm fires. The alarm itself carries almost no information; everything is
 * re-checked against Room so an obsolete alarm (reminder deleted, completed, archived, edited,
 * alert removed, alarm delayed for hours) is ignored safely.
 */
class AlertDelivery(
    private val repository: ReminderRepository,
    private val settingsRepository: SettingsRepository,
    private val notifier: ReminderAlertNotifier,
    private val synchronizer: ScheduleSynchronizer,
    private val clock: Clock,
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
) {
    suspend fun deliver(key: AlertKey, firedTriggerAt: Instant): DeliveryOutcome {
        val outcome = try {
            evaluateAndNotify(key, firedTriggerAt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // E.g. the database or the notification system failed. Never crash from an alarm;
            // the reconcile below still runs so the remaining alerts stay scheduled.
            DeliveryOutcome.FAILED
        }
        try {
            // Drop the alarm that just fired and schedule whatever comes next.
            synchronizer.sync()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The next reconcile (app start, reboot, any edit) repairs this.
        }
        return outcome
    }

    private suspend fun evaluateAndNotify(key: AlertKey, firedTriggerAt: Instant): DeliveryOutcome {
        val reminder = repository.get(key.reminderId) ?: return DeliveryOutcome.REMINDER_MISSING
        if (!AlertPlanner.isSchedulable(reminder)) return DeliveryOutcome.REMINDER_INACTIVE
        val alert = reminder.advanceAlerts.firstOrNull { it.offsetMinutes == key.offsetMinutes && it.enabled }
            ?: return DeliveryOutcome.ALERT_REMOVED

        val expected = AlertPlanner.triggerAt(reminder, alert.offsetMinutes, zoneProvider())
        if (abs(Duration.between(expected, firedTriggerAt).seconds) > TOLERANCE_SECONDS) {
            return DeliveryOutcome.SCHEDULE_CHANGED
        }
        if (clock.instant().isAfter(expected.plus(MAX_LATE))) return DeliveryOutcome.TOO_LATE

        val settings = settingsRepository.settings.first()
        return if (notifier.notify(reminder, alert.offsetMinutes, settings)) {
            DeliveryOutcome.DELIVERED
        } else {
            DeliveryOutcome.NOTIFICATIONS_DISABLED
        }
    }

    companion object {
        const val TOLERANCE_SECONDS = 60L
        val MAX_LATE: Duration = Duration.ofHours(12)
    }
}
