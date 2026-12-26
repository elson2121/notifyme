package com.notifyme.app.platform.scheduling

import android.content.Context
import com.notifyme.app.domain.scheduling.AlertKey
import com.notifyme.app.domain.scheduling.ScheduleRegistry

/**
 * Remembers which alarms were scheduled (keys only: reminder id + offset, no titles or personal
 * data). It is a cache for cancelling obsolete alarms. Losing it is harmless: Room remains the
 * source of truth, and a stale alarm is rejected when it fires.
 */
class SharedPrefsScheduleRegistry(context: Context) : ScheduleRegistry {
    private val prefs = context.getSharedPreferences("schedule_registry", Context.MODE_PRIVATE)

    override fun load(): Set<AlertKey> =
        (prefs.getStringSet(KEY, emptySet()) ?: emptySet()).mapNotNull(AlertKey::parse).toSet()

    override fun save(keys: Set<AlertKey>) {
        // commit(): the write-ahead record must be on disk before alarms change. Callers run off the main thread.
        prefs.edit().putStringSet(KEY, keys.map { it.serialize() }.toSet()).commit()
    }

    private companion object {
        const val KEY = "scheduled_alerts"
    }
}
