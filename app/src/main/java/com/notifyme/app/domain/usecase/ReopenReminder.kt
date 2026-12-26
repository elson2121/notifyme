package com.notifyme.app.domain.usecase

import com.notifyme.app.data.repository.ReminderRepository
import com.notifyme.app.domain.model.Reminder

enum class ReopenOutcome { REOPENED, NOT_COMPLETED, NOT_FOUND }

/** UI rule: only a completed, non-archived reminder can be reopened. */
fun Reminder.canBeReopened(): Boolean = isCompleted && !isArchived

/**
 * Reverts a completed reminder to active. Its completion history is intentionally kept: those
 * entries record that it WAS completed at that time. Completing it again adds a new entry.
 */
class ReopenReminder(private val repository: ReminderRepository) {
    suspend operator fun invoke(reminderId: Long): ReopenOutcome {
        val reminder = repository.get(reminderId)
        if (reminder == null || reminder.isArchived) return ReopenOutcome.NOT_FOUND
        if (!reminder.isCompleted) return ReopenOutcome.NOT_COMPLETED
        repository.reopen(reminderId)
        return ReopenOutcome.REOPENED
    }
}
