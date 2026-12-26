package com.notifyme.app.ui.home

import com.notifyme.app.domain.model.CompletionRecord
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderFilter
import com.notifyme.app.domain.model.ReminderStatus
import com.notifyme.app.domain.model.ReminderStatusClassifier
import com.notifyme.app.domain.model.UserSettings
import com.notifyme.app.domain.model.includes
import java.time.Instant
import java.time.ZoneId

/** A pending reminder with its computed status. [dueAt] is the deadline in the device zone. */
data class ReminderListItem(val reminder: Reminder, val status: ReminderStatus, val dueAt: Instant)

data class HomeCounts(
    val overdue: Int = 0,
    val today: Int = 0,
    val upcoming: Int = 0,
    /** Number of completion-history entries. */
    val completed: Int = 0,
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val hasError: Boolean = false,
    /** Empty when personalization is off or no name is saved. */
    val greetingName: String = "",
    val counts: HomeCounts = HomeCounts(),
    val filter: ReminderFilter = ReminderFilter.ALL,
    /** Pending reminders matching [filter]; empty for the Completed filter. */
    val items: List<ReminderListItem> = emptyList(),
    /** History entries; filled only for the Completed filter. */
    val completed: List<CompletionRecord> = emptyList(),
    /** All pending reminders regardless of filter (distinguishes "no data" from "empty filter"). */
    val pendingTotal: Int = 0,
    /** Archived reminders; filled only for the Archived filter (never counted as pending). */
    val archived: List<Reminder> = emptyList(),
)

/**
 * Pure function: derives the whole Home state from persisted data. The database stays the source
 * of truth; nothing here is stored or cached.
 */
fun buildHomeState(
    active: List<Reminder>,
    history: List<CompletionRecord>,
    settings: UserSettings,
    filter: ReminderFilter,
    now: Instant,
    zone: ZoneId,
    archived: List<Reminder> = emptyList(),
): HomeUiState {
    val items = active
        .map {
            ReminderListItem(
                reminder = it,
                status = ReminderStatusClassifier.classify(it, now, zone),
                dueAt = ReminderStatusClassifier.effectiveDueAt(it, zone),
            )
        }
        .sortedWith(compareBy({ it.dueAt }, { it.reminder.id }))

    val counts = HomeCounts(
        overdue = items.count { it.status == ReminderStatus.OVERDUE },
        today = items.count { it.status == ReminderStatus.DUE_TODAY },
        upcoming = items.count {
            it.status == ReminderStatus.UPCOMING || it.status == ReminderStatus.SNOOZED
        },
        completed = history.size,
    )
    val showingCompleted = filter == ReminderFilter.COMPLETED
    val showingArchived = filter == ReminderFilter.ARCHIVED
    return HomeUiState(
        isLoading = false,
        hasError = false,
        greetingName = if (settings.personalizedMessages) settings.displayName.trim() else "",
        counts = counts,
        filter = filter,
        items = if (showingCompleted || showingArchived) emptyList() else items.filter { filter.includes(it.status) },
        completed = if (showingCompleted) history else emptyList(),
        pendingTotal = items.size,
        archived = if (showingArchived) archived.sortedByDescending { it.archivedAt } else emptyList(),
    )
}
