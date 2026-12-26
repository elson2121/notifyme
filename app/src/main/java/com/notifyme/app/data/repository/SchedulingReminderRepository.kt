package com.notifyme.app.data.repository

import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.scheduling.NotificationDismisser
import com.notifyme.app.domain.scheduling.ScheduleSynchronizer
import kotlinx.coroutines.CancellationException
import java.time.Instant

/**
 * Wraps the Room repository so that EVERY change keeps the alarms in step, without any screen or
 * ViewModel knowing about scheduling. The order is always: persist first, then synchronise.
 * If synchronising fails the saved data is untouched; the next reconcile (app start, reboot,
 * any later edit) repairs the alarms.
 */
class SchedulingReminderRepository(
    private val delegate: ReminderRepository,
    private val synchronizer: ScheduleSynchronizer,
    private val dismisser: NotificationDismisser,
) : ReminderRepository by delegate {

    private suspend fun syncQuietly() {
        try {
            synchronizer.sync()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Persisted data is safe; scheduling is repaired by the next reconcile.
        }
    }

    override suspend fun save(reminder: Reminder): Long {
        val id = delegate.save(reminder)
        syncQuietly()
        return id
    }

    override suspend fun recordCompletion(reminderId: Long, completedAt: Instant, note: String?): Long {
        val recordId = delegate.recordCompletion(reminderId, completedAt, note)
        dismisser.dismiss(reminderId)
        syncQuietly()
        return recordId
    }

    override suspend fun reopen(id: Long) {
        delegate.reopen(id)
        syncQuietly()
    }

    override suspend fun archive(id: Long) {
        delegate.archive(id)
        dismisser.dismiss(id)
        syncQuietly()
    }

    override suspend fun unarchive(id: Long) {
        delegate.unarchive(id)
        syncQuietly()
    }

    override suspend fun deleteReminder(id: Long, keepHistory: Boolean) {
        delegate.deleteReminder(id, keepHistory)
        dismisser.dismiss(id)
        syncQuietly()
    }

    override suspend fun refreshDueTimes(): Int {
        val changed = delegate.refreshDueTimes()
        syncQuietly()
        return changed
    }
}
