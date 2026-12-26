package com.notifyme.app.domain

import com.notifyme.app.domain.model.DueTimeResolver
import com.notifyme.app.domain.model.ZonePolicy
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class DueTimeResolverTest {
    private val utc = ZoneId.of("UTC")
    private val addis = ZoneId.of("Africa/Addis_Ababa") // UTC+3, no DST
    private val due = LocalDateTime.of(2026, 10, 21, 9, 0)

    @Test
    fun fixedPolicyUsesStoredZone() {
        val result = DueTimeResolver.resolve(due, false, ZonePolicy.FIXED, addis, utc)
        assertEquals(Instant.parse("2026-10-21T06:00:00Z"), result)
    }

    @Test
    fun floatingPolicyUsesDeviceZone() {
        val result = DueTimeResolver.resolve(due, false, ZonePolicy.FLOATING, addis, utc)
        assertEquals(Instant.parse("2026-10-21T09:00:00Z"), result)
    }

    @Test
    fun allDayDeadlineIsLastMillisecondOfLocalDay() {
        val result = DueTimeResolver.resolve(
            LocalDateTime.of(2026, 10, 21, 0, 0), true, ZonePolicy.FIXED, utc, utc,
        )
        assertEquals(Instant.parse("2026-10-21T23:59:59.999Z"), result)
    }
}
