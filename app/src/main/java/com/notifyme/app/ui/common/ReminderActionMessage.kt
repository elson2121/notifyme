package com.notifyme.app.ui.common

import androidx.annotation.StringRes
import com.notifyme.app.R
import com.notifyme.app.domain.usecase.CompletionOutcome
import com.notifyme.app.domain.usecase.ManageOutcome
import com.notifyme.app.domain.usecase.ReopenOutcome

/** One-shot feedback after a reminder action, shown as a snackbar. */
enum class ReminderActionMessage { COMPLETED, REOPENED, ALREADY_COMPLETED, NOT_AVAILABLE, FAILED, ARCHIVED, RESTORED, DELETED }

@StringRes
fun ReminderActionMessage.labelRes(): Int = when (this) {
    ReminderActionMessage.COMPLETED -> R.string.message_completed
    ReminderActionMessage.REOPENED -> R.string.message_reopened
    ReminderActionMessage.ALREADY_COMPLETED -> R.string.message_already_completed
    ReminderActionMessage.NOT_AVAILABLE -> R.string.message_not_available
    ReminderActionMessage.FAILED -> R.string.message_action_failed
    ReminderActionMessage.ARCHIVED -> R.string.message_archived
    ReminderActionMessage.RESTORED -> R.string.message_restored
    ReminderActionMessage.DELETED -> R.string.message_deleted
}

fun CompletionOutcome.toMessage(): ReminderActionMessage = when (this) {
    CompletionOutcome.COMPLETED -> ReminderActionMessage.COMPLETED
    CompletionOutcome.ALREADY_COMPLETED -> ReminderActionMessage.ALREADY_COMPLETED
    CompletionOutcome.NOT_FOUND -> ReminderActionMessage.NOT_AVAILABLE
}

fun ReopenOutcome.toMessage(): ReminderActionMessage = when (this) {
    ReopenOutcome.REOPENED -> ReminderActionMessage.REOPENED
    ReopenOutcome.NOT_COMPLETED -> ReminderActionMessage.FAILED
    ReopenOutcome.NOT_FOUND -> ReminderActionMessage.NOT_AVAILABLE
}

/** [done] is the message for success; a missing/inapplicable reminder is reported generically. */
fun ManageOutcome.toMessage(done: ReminderActionMessage): ReminderActionMessage = when (this) {
    ManageOutcome.DONE -> done
    ManageOutcome.NOT_FOUND, ManageOutcome.NOT_APPLICABLE -> ReminderActionMessage.NOT_AVAILABLE
}
