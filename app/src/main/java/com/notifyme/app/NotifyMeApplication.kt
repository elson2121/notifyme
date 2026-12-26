package com.notifyme.app

import android.app.Application
import android.content.Context
import com.notifyme.app.data.local.db.NotifyMeDatabase
import com.notifyme.app.data.local.prefs.settingsDataStore
import com.notifyme.app.data.repository.DataStoreSettingsRepository
import com.notifyme.app.data.repository.ReminderRepository
import com.notifyme.app.data.repository.RoomReminderRepository
import com.notifyme.app.data.repository.SchedulingReminderRepository
import com.notifyme.app.data.repository.SettingsRepository
import com.notifyme.app.domain.scheduling.AlertDelivery
import com.notifyme.app.domain.scheduling.AlertKey
import com.notifyme.app.domain.scheduling.ScheduleSynchronizer
import com.notifyme.app.domain.usecase.ArchiveReminder
import com.notifyme.app.domain.usecase.CompleteReminder
import com.notifyme.app.domain.usecase.DeleteReminder
import com.notifyme.app.domain.usecase.RestoreReminder
import com.notifyme.app.domain.usecase.ReopenReminder
import com.notifyme.app.platform.locale.AppLanguageManager
import com.notifyme.app.platform.notification.NotificationChannels
import com.notifyme.app.platform.notification.ReminderNotificationPoster
import com.notifyme.app.platform.scheduling.AndroidAlarmGateway
import com.notifyme.app.platform.scheduling.SharedPrefsScheduleRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Clock

class NotifyMeApplication : Application() {

    /** Lives as long as the process; used by receivers and start-up work. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensure(this)
        // Reconcile on every process start (also when an alarm or reboot starts the process):
        // re-derives deadlines for the current time zone and repairs any missing alarm.
        applicationScope.launch {
            try {
                container.reminderRepository.refreshDueTimes()
            } catch (e: Exception) {
                // Retried at the next start, edit, or system event. Saved data is unaffected.
            }
        }
    }
}

/** Minimal manual dependency container. */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    val settingsRepository: SettingsRepository =
        DataStoreSettingsRepository(appContext.settingsDataStore)
    val languageManager: AppLanguageManager = AppLanguageManager()

    // Created lazily: the database file is not opened until something first uses reminders.
    val database: NotifyMeDatabase by lazy { NotifyMeDatabase.create(appContext) }

    /** Plain Room repository. Used for READING by scheduling, so it never re-triggers a sync. */
    private val roomReminderRepository: ReminderRepository by lazy { RoomReminderRepository(database) }

    val notificationPoster: ReminderNotificationPoster by lazy { ReminderNotificationPoster(appContext) }

    val scheduleSynchronizer: ScheduleSynchronizer by lazy {
        ScheduleSynchronizer(
            loadActive = { roomReminderRepository.getAllActive() },
            gateway = AndroidAlarmGateway(appContext),
            registry = SharedPrefsScheduleRegistry(appContext),
            clock = Clock.systemUTC(),
            loadInactiveKeys = {
                database.advanceAlertDao().getInactiveAlertKeys().map { AlertKey(it.reminderId, it.offsetMinutes) }.toSet()
            },
        )
    }

    /** The repository the whole app uses: persists to Room, then keeps alarms in step. */
    val reminderRepository: ReminderRepository by lazy {
        SchedulingReminderRepository(roomReminderRepository, scheduleSynchronizer, notificationPoster)
    }

    val alertDelivery: AlertDelivery by lazy {
        AlertDelivery(roomReminderRepository, settingsRepository, notificationPoster, scheduleSynchronizer, Clock.systemUTC())
    }

    val completeReminder: CompleteReminder by lazy { CompleteReminder(reminderRepository, Clock.systemUTC()) }
    val reopenReminder: ReopenReminder by lazy { ReopenReminder(reminderRepository) }
    // Archive/restore/delete go through the scheduling repository, so alarms are reconciled for free.
    val archiveReminder: ArchiveReminder by lazy { ArchiveReminder(reminderRepository) }
    val restoreReminder: RestoreReminder by lazy { RestoreReminder(reminderRepository) }
    val deleteReminder: DeleteReminder by lazy { DeleteReminder(reminderRepository) }
}
