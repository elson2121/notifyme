package com.notifyme.app.data

import com.notifyme.app.data.local.db.Converters
import com.notifyme.app.domain.model.Priority
import com.notifyme.app.domain.model.RecurrenceUnit
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.domain.model.ZonePolicy
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ConvertersTest {
    private val c = Converters()

    @Test fun localDateTimeRoundTripsAsIsoText() {
        val value = LocalDateTime.of(2026, 10, 21, 9, 30)
        assertEquals("2026-10-21T09:30:00", c.fromLocalDateTime(value))
        assertEquals(value, c.toLocalDateTime(c.fromLocalDateTime(value)))
    }

    @Test fun localDateRoundTripsAsIsoText() {
        val value = LocalDate.of(2027, 2, 28)
        assertEquals("2027-02-28", c.fromLocalDate(value))
        assertEquals(value, c.toLocalDate("2027-02-28"))
    }

    @Test fun enumsRoundTripByName() {
        assertEquals("LEGAL", c.fromReminderType(ReminderType.LEGAL))
        assertEquals(ReminderType.LEGAL, c.toReminderType("LEGAL"))
        assertEquals(RecurrenceUnit.YEAR, c.toRecurrenceUnit("YEAR"))
    }

    @Test fun unknownEnumValuesFallBackSafely() {
        assertEquals(ReminderType.PERSONAL_EVENT, c.toReminderType("FUTURE_TYPE"))
        assertEquals(Priority.NORMAL, c.toPriority("FUTURE"))
        assertEquals(ZonePolicy.FIXED, c.toZonePolicy("FUTURE"))
    }
}
