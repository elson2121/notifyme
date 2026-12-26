package com.notifyme.app.domain

import com.notifyme.app.domain.model.AdvanceAlert
import com.notifyme.app.domain.model.BillKind
import com.notifyme.app.domain.model.LegalDetails
import com.notifyme.app.domain.model.LegalKind
import com.notifyme.app.domain.model.Money
import com.notifyme.app.domain.model.Recurrence
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.domain.model.validate
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderValidationTest {

    private fun bill() = Reminder(
        type = ReminderType.BILL,
        billKind = BillKind.ELECTRICITY,
        title = "Electricity",
        dueLocal = LocalDateTime.of(2026, 11, 1, 9, 0),
        zoneId = ZoneId.of("UTC"),
        advanceAlerts = listOf(
            AdvanceAlert(offsetMinutes = AdvanceAlert.SEVEN_DAYS),
            AdvanceAlert(offsetMinutes = AdvanceAlert.ONE_DAY),
            AdvanceAlert(offsetMinutes = AdvanceAlert.AT_DUE_TIME),
        ),
        amount = Money(12_500, "ETB"),
        recurrence = Recurrence.monthly(),
    )

    private fun fails(reminder: Reminder) {
        assertThrows(IllegalArgumentException::class.java) { reminder.validate() }
    }

    @Test fun validBillPasses() = bill().validate()

    @Test fun blankTitleFails() = fails(bill().copy(title = "   "))

    @Test fun duplicateOffsetsFail() =
        fails(bill().copy(advanceAlerts = listOf(AdvanceAlert(offsetMinutes = 60), AdvanceAlert(offsetMinutes = 60))))

    @Test fun negativeOffsetFails() =
        fails(bill().copy(advanceAlerts = listOf(AdvanceAlert(offsetMinutes = -1))))

    @Test fun badCurrencyFails() = fails(bill().copy(amount = Money(100, "etb")))

    @Test fun recurrenceEndBeforeDueFails() =
        fails(bill().copy(recurrence = Recurrence.monthly().copy(endDate = LocalDate.of(2026, 1, 1))))

    @Test fun legalTypeRequiresLegalDetails() =
        fails(bill().copy(type = ReminderType.LEGAL, billKind = null, legal = null))

    @Test fun legalDetailsOnNonLegalFails() =
        fails(bill().copy(legal = LegalDetails(LegalKind.HEARING)))

    @Test fun validLegalPasses() =
        bill().copy(
            type = ReminderType.LEGAL,
            billKind = null,
            legal = LegalDetails(LegalKind.HEARING, caseReference = "REF"),
        ).validate()
}
