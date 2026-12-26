package com.notifyme.app.domain.scheduling

import com.notifyme.app.domain.model.Reminder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.ZoneId

data class SyncResult(val scheduled: Int, val cancelled: Int, val failed: Int)

/**
 * Reconciles the OS alarms with what Room says should exist. It is the ONLY place that decides
 * which alarms exist, and it is safe to call at any time and any number of times:
 *
 * 1. read active reminders from Room (the source of truth),
 * 2. plan the future alerts ([AlertPlanner]),
 * 3. record the intent in the registry BEFORE touching AlarmManager (write-ahead), so a crash in
 *    the middle cannot leave alarms the app no longer knows how to cancel,
 * 4. cancel alarms that are no longer planned. Candidates come from the registry AND from Room
 *    (alerts of completed/archived reminders, [loadInactiveKeys]), so a lost registry still
 *    cannot leave an alarm for a completed reminder,
 * 5. (re)schedule every planned alert. The alarm identity is the AlertKey, so repeating this
 *    replaces rather than duplicates, and it repairs alarms the system dropped,
 * 6. save the registry: scheduled keys, plus keys whose cancel/schedule FAILED and might still
 *    exist, so the next reconcile retries them.
 *
 * Called after every reminder change, on app start, after reboot / app update, and on time or
 * time-zone changes. A mutex serialises concurrent callers. One failing alarm never blocks others.
 * Work runs on [dispatcher] (not the caller's thread) because alarm and registry calls do I/O.
 */
class ScheduleSynchronizer(
    private val loadActive: suspend () -> List<Reminder>,
    private val gateway: AlarmGateway,
    private val registry: ScheduleRegistry,
    private val clock: Clock,
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
    /** Android limits an app to 500 concurrent alarms; later alerts are scheduled as earlier ones fire. */
    private val maxAlarms: Int = MAX_ALARMS,
    /** Alert keys stored in Room for reminders that must NOT have alarms (completed/archived). */
    private val loadInactiveKeys: suspend () -> Set<AlertKey> = { emptySet() },
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val mutex = Mutex()

    suspend fun sync(): SyncResult = mutex.withLock { withContext(dispatcher) { reconcile() } }

    private suspend fun reconcile(): SyncResult {
        val planned = AlertPlanner.plan(loadActive(), clock.instant(), zoneProvider()).take(maxAlarms)
        val plannedKeys = planned.map { it.key }.toSet()
        val previous = registry.load()
        val inactive = try {
            loadInactiveKeys()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptySet() // Room-derived candidates are an extra safety net, never a requirement.
        }

        // Write-ahead: remember everything that may exist before changing anything.
        registry.save(previous + plannedKeys)

        val retained = mutableSetOf<AlertKey>()
        var cancelled = 0
        for (key in (previous + inactive) - plannedKeys) {
            try {
                gateway.cancel(key)
                if (key in previous) cancelled++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The alarm may still exist: keep tracking it so the next reconcile retries.
                // (A stale alarm is also rejected when it fires: AlertDelivery.)
                if (key in previous) retained += key
            }
        }

        val scheduledKeys = mutableSetOf<AlertKey>()
        var failed = 0
        for (alert in planned) {
            try {
                gateway.schedule(alert)
                scheduledKeys += alert.key
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed++
                // The alarm may exist anyway: an older one for this key, or one the system accepted
                // before the call failed (partial success). Always keep it tracked so a later
                // reconcile can cancel it if the reminder becomes inactive. Cancelling a
                // non-existent alarm is a harmless no-op.
                retained += alert.key
            }
        }
        registry.save(scheduledKeys + retained)
        return SyncResult(scheduled = scheduledKeys.size, cancelled = cancelled, failed = failed)
    }

    companion object {
        const val MAX_ALARMS = 400
    }
}
