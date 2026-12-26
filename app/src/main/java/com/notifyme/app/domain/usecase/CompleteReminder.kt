package com.notifyme.app.domain.usecase

import com.notifyme.app.data.repository.ReminderRepository
import com.notifyme.app.domain.model.Reminder
import java.time.Clock

enum class CompletionOutcome { COMPLETED, ALREADY_COMPLETED, NOT_FOUND }

/**
 * Whether the UI may offer "mark completed". A repeating reminder is completable: the repository
 * records the occurrence in history and moves the reminder to its next date.
 */
fun Reminder.canBeCompletedNow(): Boolean = !isCompleted && !isArchived

/** Marks a reminder completed through the existing repository rules (history + completed flag). */
class CompleteReminder(
    private val repository: ReminderRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(reminderId: Long): CompletionOutcome {
        val reminder = repository.get(reminderId)
        if (reminder == null || reminder.isArchived) return CompletionOutcome.NOT_FOUND
        return when {
            reminder.isCompleted -> CompletionOutcome.ALREADY_COMPLETED
            else -> {
                repository.recordCompletion(reminderId, clock.instant(), note = null)
                CompletionOutcome.COMPLETED
            }
        }
    }
}
