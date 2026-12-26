package com.notifyme.app.domain.usecase

import com.notifyme.app.data.repository.ReminderRepository

enum class ManageOutcome { DONE, NOT_FOUND, NOT_APPLICABLE }

/**
 * Archive, restore and delete rules. They run on the scheduling repository, so alarms are
 * reconciled (and shown notifications dismissed) by the existing Stage 7/8 architecture; there is
 * no scheduling code here.
 */
class ArchiveReminder(private val repository: ReminderRepository) {
    suspend operator fun invoke(reminderId: Long): ManageOutcome {
        val reminder = repository.get(reminderId) ?: return ManageOutcome.NOT_FOUND
        if (reminder.isArchived) return ManageOutcome.NOT_APPLICABLE
        repository.archive(reminderId)
        return ManageOutcome.DONE
    }
}

class RestoreReminder(private val repository: ReminderRepository) {
    suspend operator fun invoke(reminderId: Long): ManageOutcome {
        val reminder = repository.get(reminderId) ?: return ManageOutcome.NOT_FOUND
        if (!reminder.isArchived) return ManageOutcome.NOT_APPLICABLE
        repository.unarchive(reminderId)
        return ManageOutcome.DONE
    }
}

/**
 * Permanently removes the reminder (after the UI's confirmation). Completion history is KEPT by
 * default (detached from the deleted reminder), consistent with the Stage 4 history rules.
 */
class DeleteReminder(
    private val repository: ReminderRepository,
    private val keepHistory: Boolean = true,
) {
    suspend operator fun invoke(reminderId: Long): ManageOutcome {
        repository.get(reminderId) ?: return ManageOutcome.NOT_FOUND
        repository.deleteReminder(reminderId, keepHistory)
        return ManageOutcome.DONE
    }
}
