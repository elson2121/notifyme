package com.notifyme.app.testutil

import com.notifyme.app.data.repository.ReminderRepository
import com.notifyme.app.data.repository.SettingsRepository
import com.notifyme.app.domain.model.CompletionRecord
import com.notifyme.app.domain.model.MessageTone
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.domain.model.UserSettings
import com.notifyme.app.domain.model.validate
import com.notifyme.app.domain.scheduling.AlarmGateway
import com.notifyme.app.domain.scheduling.AlertKey
import com.notifyme.app.domain.scheduling.NotificationDismisser
import com.notifyme.app.domain.scheduling.PlannedAlert
import com.notifyme.app.domain.scheduling.RecurrenceCalculator
import com.notifyme.app.domain.scheduling.ReminderAlertNotifier
import com.notifyme.app.domain.scheduling.ScheduleRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Builds a valid reminder; override only what a test cares about. */
fun testReminder(
    id: Long,
    due: LocalDateTime,
    title: String = "Reminder $id",
    allDay: Boolean = false,
    type: ReminderType = ReminderType.PERSONAL_EVENT,
    recurrence: com.notifyme.app.domain.model.Recurrence? = null,
    isCompleted: Boolean = false,
    snoozedUntil: Instant? = null,
    advanceAlerts: List<com.notifyme.app.domain.model.AdvanceAlert> = emptyList(),
    zoneId: ZoneId = ZoneId.of("UTC"),
    zonePolicy: com.notifyme.app.domain.model.ZonePolicy = com.notifyme.app.domain.model.ZonePolicy.FLOATING,
    isArchived: Boolean = false,
) = Reminder(
    id = id,
    type = type,
    title = title,
    dueLocal = due,
    zoneId = zoneId,
    zonePolicy = zonePolicy,
    advanceAlerts = advanceAlerts,
    isArchived = isArchived,
    allDay = allDay,
    recurrence = recurrence,
    isCompleted = isCompleted,
    snoozedUntil = snoozedUntil,
)

/**
 * In-memory stand-in for the Room repository. recordCompletion mirrors the real rule: it always
 * writes a history entry, and marks the reminder completed only if it does not repeat.
 * (The real Room behaviour still needs an instrumented test on a device/emulator.)
 */
class FakeReminderRepository(initial: List<Reminder> = emptyList()) : ReminderRepository {
    val reminders = MutableStateFlow(initial)
    val history = MutableStateFlow<List<CompletionRecord>>(emptyList())
    var failObserve = false
    val completionCalls = mutableListOf<Long>()

    // Controls for save() tests.
    var saveCalls = 0
    var failSave = false
    var saveGate: CompletableDeferred<Unit>? = null
    private var nextRecordId = 1L

    override fun observeActive(): Flow<List<Reminder>> =
        if (failObserve) flow { throw IllegalStateException("simulated failure") }
        else reminders.map { list -> list.filter { !it.isCompleted && !it.isArchived } }

    override fun observeHistory(): Flow<List<CompletionRecord>> = history
    override fun observe(id: Long): Flow<Reminder?> = reminders.map { list -> list.firstOrNull { it.id == id } }
    override fun observeHistoryForReminder(reminderId: Long): Flow<List<CompletionRecord>> =
        history.map { list -> list.filter { it.reminderId == reminderId } }

    override suspend fun get(id: Long): Reminder? = reminders.value.firstOrNull { it.id == id }

    override suspend fun recordCompletion(reminderId: Long, completedAt: Instant, note: String?): Long {
        completionCalls += reminderId
        val reminder = get(reminderId) ?: throw IllegalArgumentException("Reminder not found.")
        val recordId = nextRecordId++
        history.value = listOf(
            CompletionRecord(
                id = recordId,
                reminderId = reminderId,
                title = reminder.title,
                type = reminder.type,
                occurrenceDueAt = completedAt,
                completedAt = completedAt,
                note = note,
                amount = reminder.amount,
            ),
        ) + history.value
        val rule = reminder.recurrence
        val next = rule?.let {
            RecurrenceCalculator.nextAfter(reminder.dueLocal, it, completedAt.atZone(reminder.zoneId).toLocalDateTime())
        }
        reminders.value = reminders.value.map {
            when {
                it.id != reminderId -> it
                next != null -> it.copy(dueLocal = next)
                else -> it.copy(isCompleted = true, completedAt = completedAt)
            }
        }
        return recordId
    }

    // Not needed by Stage 5 tests.
    override fun observeActiveByType(type: ReminderType): Flow<List<Reminder>> = emptyFlow()
    override fun observeOverdue(now: Instant): Flow<List<Reminder>> = emptyFlow()
    override fun observeDueBetween(from: Instant, toExclusive: Instant): Flow<List<Reminder>> = emptyFlow()
    override fun observeUpcoming(from: Instant): Flow<List<Reminder>> = emptyFlow()
    override fun observeArchived(): Flow<List<Reminder>> = reminders.map { list -> list.filter { it.isArchived } }
    override fun observeHistoryByType(type: ReminderType): Flow<List<CompletionRecord>> = emptyFlow()
    override suspend fun getAllActive(): List<Reminder> = reminders.value.filter { !it.isCompleted && !it.isArchived }
    override suspend fun refreshDueTimes(): Int = 0
    /** Mirrors the real save(): validates, assigns ids, keeps completion/archive state on update. */
    override suspend fun save(reminder: Reminder): Long {
        saveCalls++
        saveGate?.await()
        if (failSave) throw IllegalStateException("simulated failure")
        reminder.validate()
        val existing = reminders.value.firstOrNull { it.id == reminder.id }
        if (reminder.id != 0L && existing == null) throw IllegalArgumentException("Reminder not found.")
        val id = if (reminder.id == 0L) (reminders.value.maxOfOrNull { it.id } ?: 0L) + 1L else reminder.id
        val stored = reminder.copy(
            id = id,
            isCompleted = existing?.isCompleted ?: false,
            completedAt = existing?.completedAt,
            isArchived = existing?.isArchived ?: false,
            archivedAt = existing?.archivedAt,
        )
        reminders.value = reminders.value.filter { it.id != id } + stored
        return id
    }

    override suspend fun reopen(id: Long) {
        reminders.value = reminders.value.map {
            if (it.id == id) it.copy(isCompleted = false, completedAt = null) else it
        }
    }
    override suspend fun archive(id: Long) {
        reminders.value = reminders.value.map { if (it.id == id) it.copy(isArchived = true) else it }
    }
    override suspend fun unarchive(id: Long) {
        reminders.value = reminders.value.map { if (it.id == id) it.copy(isArchived = false) else it }
    }
    override suspend fun deleteReminder(id: Long, keepHistory: Boolean) {
        reminders.value = reminders.value.filter { it.id != id }
        if (!keepHistory) history.value = history.value.filter { it.reminderId != id }
    }
    override suspend fun deleteHistoryRecord(recordId: Long) { throw UnsupportedOperationException() }
}

class FakeSettingsRepository(initial: UserSettings = UserSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<UserSettings> = state
    override suspend fun setDisplayName(name: String) { state.value = state.value.copy(displayName = name) }
    override suspend fun setPersonalizedMessages(enabled: Boolean) { state.value = state.value.copy(personalizedMessages = enabled) }
    override suspend fun setHideDetailsOnLockScreen(enabled: Boolean) { state.value = state.value.copy(hideDetailsOnLockScreen = enabled) }
    override suspend fun setTone(tone: MessageTone) { state.value = state.value.copy(tone = tone) }
    override suspend fun setNotificationPromptShown(shown: Boolean) { state.value = state.value.copy(notificationPromptShown = shown) }
}

/** Stands in for AlarmManager: one alarm per AlertKey, exactly like PendingIntent identity. */
class FakeAlarmGateway : AlarmGateway {
    val alarms = mutableMapOf<AlertKey, PlannedAlert>()
    val failFor = mutableSetOf<AlertKey>()
    val failCancelFor = mutableSetOf<AlertKey>()
    /** schedule() registers the alarm and THEN throws: a partially successful operation. */
    val partialFailFor = mutableSetOf<AlertKey>()
    var scheduleCalls = 0
    val cancelled = mutableListOf<AlertKey>()

    override fun schedule(alert: PlannedAlert) {
        scheduleCalls++
        if (alert.key in failFor) throw IllegalStateException("simulated alarm failure")
        alarms[alert.key] = alert
        if (alert.key in partialFailFor) throw IllegalStateException("simulated failure after the alarm was set")
    }

    override fun cancel(key: AlertKey) {
        if (key in failCancelFor) throw IllegalStateException("simulated cancel failure")
        cancelled += key
        alarms.remove(key)
    }
}

class FakeScheduleRegistry : ScheduleRegistry {
    var keys: Set<AlertKey> = emptySet()
    val saves = mutableListOf<Set<AlertKey>>()
    override fun load(): Set<AlertKey> = keys
    override fun save(keys: Set<AlertKey>) { this.keys = keys; saves += keys }
}

class FakeNotifier : ReminderAlertNotifier {
    val posted = mutableListOf<Pair<Long, Int>>()
    val lastSettings = mutableListOf<UserSettings>()
    var enabled = true
    var throwOnNotify = false
    override fun notify(reminder: Reminder, offsetMinutes: Int, settings: UserSettings): Boolean {
        if (throwOnNotify) throw IllegalStateException("simulated notifier failure")
        if (!enabled) return false
        posted += reminder.id to offsetMinutes
        lastSettings += settings
        return true
    }
}

class FakeDismisser : NotificationDismisser {
    val dismissed = mutableListOf<Long>()
    override fun dismiss(reminderId: Long) { dismissed += reminderId }
}
