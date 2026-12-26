package com.notifyme.app.domain.model

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Time-zone strategy (documented decision):
 * - Wall-clock [LocalDateTime] + zone id + [ZonePolicy] are the source of truth.
 * - The UTC instant is derived and cached in the database for sorting/querying; it must be
 *   recomputed when the device time zone changes (handled in the recovery stage).
 * - FLOATING reminders resolve in the device's zone; FIXED reminders in their stored zone.
 * - DST: a non-existent local time (spring-forward gap) shifts forward by the gap; an ambiguous
 *   time (fall-back overlap) resolves to the earlier offset (java.time defaults).
 * - All-day reminders: the deadline is the LAST millisecond of the local day, so they stay
 *   "due today" until the day ends. Alert times for all-day reminders are decided in the
 *   scheduling stage.
 */
object DueTimeResolver {

    fun effectiveZone(policy: ZonePolicy, storedZone: ZoneId, deviceZone: ZoneId): ZoneId =
        if (policy == ZonePolicy.FLOATING) deviceZone else storedZone

    fun resolve(
        dueLocal: LocalDateTime,
        allDay: Boolean,
        policy: ZonePolicy,
        storedZone: ZoneId,
        deviceZone: ZoneId,
    ): Instant {
        val zone = effectiveZone(policy, storedZone, deviceZone)
        return if (allDay) {
            dueLocal.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().minusMillis(1)
        } else {
            dueLocal.atZone(zone).toInstant()
        }
    }
}
