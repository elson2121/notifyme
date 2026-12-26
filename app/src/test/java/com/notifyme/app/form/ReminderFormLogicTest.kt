package com.notifyme.app.form

import com.notifyme.app.domain.model.AdvanceAlert
import com.notifyme.app.domain.model.BillKind
import com.notifyme.app.domain.model.ChecklistItem
import com.notifyme.app.domain.model.LegalDetails
import com.notifyme.app.domain.model.LegalKind
import com.notifyme.app.domain.model.Money
import com.notifyme.app.domain.model.Priority
import com.notifyme.app.domain.model.Recurrence
import com.notifyme.app.domain.model.RecurrenceUnit
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.domain.model.ZonePolicy
import com.notifyme.app.domain.model.validate
import com.notifyme.app.ui.form.ALERT_PRESETS
import com.notifyme.app.ui.form.ChecklistDraft
import com.notifyme.app.ui.form.FormError
import com.notifyme.app.ui.form.RecurrenceChoice
import com.notifyme.app.ui.form.ReminderFormState
import com.notifyme.app.ui.form.buildReminder
import com.notifyme.app.ui.form.dueIsInPast
import com.notifyme.app.ui.form.formatAmountForEdit
import com.notifyme.app.ui.form.localDateToPickerMillis
import com.notifyme.app.ui.form.parseAmountToMinor
import com.notifyme.app.ui.form.pickerMillisToLocalDate
import com.notifyme.app.ui.form.toFormState
import com.notifyme.app.ui.form.validateForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class ReminderFormLogicTest {
    private val utc = ZoneId.of("UTC")
    private val addis = ZoneId.of("Africa/Addis_Ababa")
    private val date = LocalDate.of(2026, 11, 5)

    private fun valid() = ReminderFormState(title = "Electricity", dueDate = date)

    // ---------- required fields ----------

    @Test fun emptyFormReportsTitleAndDateRequired() {
        assertEquals(setOf(FormError.TITLE_REQUIRED, FormError.DATE_REQUIRED), validateForm(ReminderFormState()))
    }

    @Test fun whitespaceTitleIsRejected() {
        assertTrue(FormError.TITLE_REQUIRED in validateForm(valid().copy(title = "   ")))
    }

    @Test fun overlongTitleIsRejected() {
        assertTrue(FormError.TITLE_TOO_LONG in validateForm(valid().copy(title = "x".repeat(121))))
        assertTrue(validateForm(valid().copy(title = "x".repeat(120))).isEmpty())
    }

    @Test fun minimalFormIsValid() = assertTrue(validateForm(valid()).isEmpty())

    // ---------- amounts ----------

    @Test fun amountParsingAcceptsPlainAndGroupedDecimalsAndRejectsAmbiguousInput() {
        assertEquals(12_550L, parseAmountToMinor("125.50", "ETB"))
        assertEquals(125_050L, parseAmountToMinor("1,250.50", "ETB"))
        assertEquals(125_050L, parseAmountToMinor("1250.50", "ETB"))
        assertEquals(125_000L, parseAmountToMinor("1,250", "ETB"))
        assertEquals(100_000_025L, parseAmountToMinor("1,000,000.25", "ETB"))
        assertEquals(150_000L, parseAmountToMinor("1,500.00", "ETB"))
        assertEquals(0L, parseAmountToMinor("0", "ETB"))
        assertEquals(50L, parseAmountToMinor("0.50", "ETB"))
        assertEquals(500L, parseAmountToMinor("500", "JPY"))
        assertEquals(1_500L, parseAmountToMinor("1,500", "JPY"))
        assertNull(parseAmountToMinor("500.5", "JPY"))
        assertNull(parseAmountToMinor("10.555", "ETB"))
        assertNull(parseAmountToMinor("-5", "ETB"))
        assertNull(parseAmountToMinor("1,25", "ETB"))
        assertNull(parseAmountToMinor("125,5", "ETB"))
        assertNull(parseAmountToMinor("12,34.50", "ETB"))
        assertNull(parseAmountToMinor("1,2345", "ETB"))
        assertNull(parseAmountToMinor("0,500", "ETB"))
        assertNull(parseAmountToMinor("1.234,50", "ETB"))
        assertNull(parseAmountToMinor(",500", "ETB"))
        assertNull(parseAmountToMinor("500,", "ETB"))
        assertNull(parseAmountToMinor("1,250.", "ETB"))
        assertNull(parseAmountToMinor(".50", "ETB"))
        assertNull(parseAmountToMinor("abc", "ETB"))
        assertNull(parseAmountToMinor("", "ETB"))
    }

    @Test fun amountRoundTripsThroughEditText() {
        assertEquals("125.50", formatAmountForEdit(12_550, "ETB"))
        assertEquals("500", formatAmountForEdit(500, "JPY"))
        assertEquals(12_550L, parseAmountToMinor(formatAmountForEdit(12_550, "ETB"), "ETB"))
    }

    @Test fun invalidAmountAndCurrencyAreReportedOnlyForBillsAndSubscriptions() {
        val bill = valid().copy(type = ReminderType.BILL)
        assertTrue(FormError.AMOUNT_INVALID in validateForm(bill.copy(amountText = "12x")))
        assertTrue(FormError.CURRENCY_INVALID in validateForm(bill.copy(amountText = "10", currency = "ET")))
        assertTrue(validateForm(bill.copy(amountText = "10", currency = "etb")).isEmpty())
        assertTrue(validateForm(bill.copy(amountText = "")).isEmpty())
        // Hidden for other types: stale text must not block saving.
        assertTrue(validateForm(valid().copy(type = ReminderType.DUTY, amountText = "oops")).isEmpty())
    }

    // ---------- recurrence ----------

    @Test fun customIntervalMustBeBetween1And999() {
        val custom = valid().copy(recurrenceChoice = RecurrenceChoice.CUSTOM)
        for (bad in listOf("", "0", "1000", "abc")) {
            assertTrue("interval '$bad'", FormError.INTERVAL_INVALID in validateForm(custom.copy(customInterval = bad)))
        }
        assertTrue(validateForm(custom.copy(customInterval = "12")).isEmpty())
    }

    @Test fun recurrenceEndBeforeDueDateIsRejected() {
        val f = valid().copy(recurrenceChoice = RecurrenceChoice.MONTHLY, recurrenceEnd = date.minusDays(1))
        assertTrue(FormError.RECURRENCE_END_INVALID in validateForm(f))
        assertTrue(validateForm(f.copy(recurrenceEnd = date)).isEmpty())
        // Without a repeat rule the end date is ignored.
        assertTrue(validateForm(f.copy(recurrenceChoice = RecurrenceChoice.NONE)).isEmpty())
    }

    @Test fun presetRecurrenceChoicesMapToExactRules() {
        fun rule(c: RecurrenceChoice) = buildReminder(valid().copy(recurrenceChoice = c), null, utc).recurrence
        assertNull(rule(RecurrenceChoice.NONE))
        assertEquals(Recurrence(RecurrenceUnit.WEEK, 1), rule(RecurrenceChoice.WEEKLY))
        // Month-based rules remember the chosen day (Nov 5 -> day 5) so short months do not drift it.
        assertEquals(Recurrence(RecurrenceUnit.MONTH, 1, anchorDay = 5), rule(RecurrenceChoice.MONTHLY))
        assertEquals(Recurrence(RecurrenceUnit.MONTH, 3, anchorDay = 5), rule(RecurrenceChoice.QUARTERLY))
        assertEquals(Recurrence(RecurrenceUnit.YEAR, 1, anchorDay = 5), rule(RecurrenceChoice.YEARLY))
    }

    // ---------- building the reminder ----------

    @Test fun timedReminderKeepsEnteredWallClockTime() {
        val r = buildReminder(valid().copy(dueTime = LocalTime.of(14, 30)), null, addis)
        assertEquals(LocalDateTime.of(2026, 11, 5, 14, 30), r.dueLocal)
        assertFalse(r.allDay)
        assertEquals(addis, r.zoneId)
    }

    @Test fun allDayReminderUsesMidnightAndFlag() {
        val r = buildReminder(valid().copy(timeEnabled = false, dueTime = LocalTime.of(14, 30)), null, utc)
        assertEquals(LocalDateTime.of(2026, 11, 5, 0, 0), r.dueLocal)
        assertTrue(r.allDay)
    }

    @Test fun blankOptionalFieldsBecomeNullAndTextIsTrimmed() {
        val r = buildReminder(valid().copy(title = "  Pay  ", description = "  ", location = ""), null, utc)
        assertEquals("Pay", r.title)
        assertNull(r.description)
        assertNull(r.location)
    }

    @Test fun amountOnlyAppliesToBillsAndSubscriptions() {
        val bill = valid().copy(type = ReminderType.BILL, amountText = "125.50", currency = "etb")
        assertEquals(Money(12_550, "ETB"), buildReminder(bill, null, utc).amount)
        assertNull(buildReminder(bill.copy(type = ReminderType.DUTY), null, utc).amount)
    }

    @Test fun legalDetailsOnlyForLegalTypeAndBillKindOnlyForBills() {
        val legal = valid().copy(
            type = ReminderType.LEGAL, legalKind = LegalKind.CLIENT_APPOINTMENT,
            courtName = "High Court", caseReference = "REF-1", clientName = "", legalNotes = "n",
        )
        val built = buildReminder(legal, null, utc)
        assertEquals(LegalDetails(LegalKind.CLIENT_APPOINTMENT, "REF-1", "High Court", null, "n"), built.legal)
        assertNull(built.billKind)
        built.validate()
        assertNull(buildReminder(legal.copy(type = ReminderType.DUTY), null, utc).legal)
        assertEquals(BillKind.WATER, buildReminder(valid().copy(type = ReminderType.BILL, billKind = BillKind.WATER), null, utc).billKind)
    }

    @Test fun newReminderZonePolicyDependsOnType() {
        assertEquals(ZonePolicy.FLOATING, buildReminder(valid().copy(type = ReminderType.BILL), null, utc).zonePolicy)
        assertEquals(
            ZonePolicy.FIXED,
            buildReminder(valid().copy(type = ReminderType.LEGAL, legalKind = LegalKind.HEARING), null, utc).zonePolicy,
        )
    }

    // ---------- advance alerts ----------

    @Test fun alertOffsetsAreStoredAsMinutesBeforeDueSortedLargestFirst() {
        val r = buildReminder(valid().copy(alertOffsets = setOf(0, 1440, 10080, 4320)), null, utc)
        assertEquals(listOf(10080, 4320, 1440, 0), r.advanceAlerts.map { it.offsetMinutes })
        assertTrue(r.advanceAlerts.all { it.enabled })
        assertEquals(listOf(0, 1440, 4320, 10080), ALERT_PRESETS)
    }

    @Test fun newRemindersAlertAtTheDueTimeByDefault() =
        assertEquals(setOf(0), ReminderFormState().alertOffsets)

    @Test fun anchorDayIsKeptWhenTheDateIsUntouchedAndResetWhenItChanges() {
        // An advanced occurrence sits on Feb 28 while the intended day is the 31st.
        val advanced = fullReminder().copy(
            dueLocal = LocalDateTime.of(2027, 2, 28, 9, 0),
            recurrence = Recurrence(RecurrenceUnit.MONTH, 1, anchorDay = 31),
        )
        val untouched = buildReminder(advanced.toFormState(), advanced, utc)
        assertEquals(31, untouched.recurrence?.anchorDay)
        val moved = buildReminder(advanced.toFormState().copy(dueDate = LocalDate.of(2027, 3, 15)), advanced, utc)
        assertEquals(15, moved.recurrence?.anchorDay)
    }

    // ---------- loading for edit: nothing lost ----------

    private fun fullReminder() = Reminder(
        id = 7,
        type = ReminderType.BILL,
        billKind = BillKind.RENT,
        title = "Rent",
        description = "Monthly",
        dueLocal = LocalDateTime.of(2026, 12, 1, 8, 15),
        zoneId = addis,
        zonePolicy = ZonePolicy.FLOATING,
        priority = Priority.HIGH,
        location = "Office",
        amount = Money(450_000, "ETB"),
        recurrence = Recurrence(RecurrenceUnit.MONTH, 3, anchorDay = 1),
        snoozedUntil = Instant.parse("2026-11-30T00:00:00Z"),
        advanceAlerts = listOf(AdvanceAlert(1, 10080), AdvanceAlert(2, 1440), AdvanceAlert(3, 0)),
        checklist = listOf(ChecklistItem(1, "A", true), ChecklistItem(2, "B", false)),
    )

    @Test fun editRoundTripPreservesEveryEditableValue() {
        val original = fullReminder()
        val rebuilt = buildReminder(original.toFormState(), original, utc)
        assertEquals(original.id, rebuilt.id)
        assertEquals(original.dueLocal, rebuilt.dueLocal)
        assertEquals(original.zoneId, rebuilt.zoneId)
        assertEquals(original.zonePolicy, rebuilt.zonePolicy)
        assertEquals(original.snoozedUntil, rebuilt.snoozedUntil)
        assertEquals(original.amount, rebuilt.amount)
        assertEquals(original.recurrence, rebuilt.recurrence)
        assertEquals(original.priority, rebuilt.priority)
        assertEquals(original.billKind, rebuilt.billKind)
        assertEquals(original.advanceAlerts.map { it.offsetMinutes }, rebuilt.advanceAlerts.map { it.offsetMinutes })
        assertEquals(listOf("A" to true, "B" to false), rebuilt.checklist.map { it.text to it.isDone })
    }

    @Test fun editKeepsOriginalZoneEvenWhenDeviceZoneDiffers() {
        val original = fullReminder().copy(zonePolicy = ZonePolicy.FIXED)
        val rebuilt = buildReminder(original.toFormState(), original, ZoneId.of("America/New_York"))
        assertEquals(addis, rebuilt.zoneId)
        assertEquals(ZonePolicy.FIXED, rebuilt.zonePolicy)
        assertEquals(original.dueLocal, rebuilt.dueLocal) // wall-clock untouched: no conversion
    }

    @Test fun allDayReminderLoadsAsNoTimeAndKeepsItsDate() {
        val original = fullReminder().copy(allDay = true, dueLocal = LocalDateTime.of(2026, 12, 1, 0, 0))
        val form = original.toFormState()
        assertFalse(form.timeEnabled)
        assertEquals(LocalDate.of(2026, 12, 1), form.dueDate)
        assertEquals(original.dueLocal, buildReminder(form, original, utc).dueLocal)
    }

    @Test fun customRecurrenceAndNonPresetAlertsAreNotDiscarded() {
        val end = LocalDate.of(2027, 6, 1)
        val original = fullReminder().copy(
            recurrence = Recurrence(RecurrenceUnit.WEEK, 2, end),
            advanceAlerts = listOf(AdvanceAlert(1, 120)),
        )
        val form = original.toFormState()
        assertEquals(RecurrenceChoice.CUSTOM, form.recurrenceChoice)
        assertTrue(120 in form.alertOffsets)
        val rebuilt = buildReminder(form, original, utc)
        assertEquals(Recurrence(RecurrenceUnit.WEEK, 2, end), rebuilt.recurrence)
        assertEquals(listOf(120), rebuilt.advanceAlerts.map { it.offsetMinutes })
    }

    @Test fun legalDetailsRoundTrip() {
        val original = Reminder(
            id = 3, type = ReminderType.LEGAL, title = "Hearing",
            dueLocal = LocalDateTime.of(2026, 12, 3, 9, 0), zoneId = addis, zonePolicy = ZonePolicy.FIXED,
            legal = LegalDetails(LegalKind.HEARING, "C-1", "Court", "Client", "Note"),
        )
        assertEquals(original.legal, buildReminder(original.toFormState(), original, utc).legal)
    }

    @Test fun blankChecklistRowsAreDropped() {
        val f = valid().copy(checklist = listOf(ChecklistDraft(1, "  "), ChecklistDraft(2, "Docs", true)))
        assertEquals(listOf("Docs"), buildReminder(f, null, utc).checklist.map { it.text })
    }

    // ---------- dates ----------

    @Test fun pastDatesAreAllowedButFlagged() {
        val now = Instant.parse("2026-10-22T10:00:00Z")
        assertTrue(valid().copy(dueDate = LocalDate.of(2026, 10, 21)).dueIsInPast(now, utc))
        assertFalse(valid().copy(dueDate = LocalDate.of(2026, 10, 22), dueTime = LocalTime.of(18, 0)).dueIsInPast(now, utc))
        assertTrue(valid().copy(dueDate = LocalDate.of(2026, 10, 22), dueTime = LocalTime.of(8, 0)).dueIsInPast(now, utc))
        assertFalse(valid().copy(dueDate = LocalDate.of(2026, 10, 22), timeEnabled = false).dueIsInPast(now, utc))
        assertTrue(validateForm(valid().copy(dueDate = LocalDate.of(2020, 1, 1))).isEmpty()) // not an error
        assertFalse(ReminderFormState().dueIsInPast(now, utc))
    }

    @Test fun datePickerBridgeNeverShiftsTheDay() {
        for (d in listOf(LocalDate.of(2026, 10, 22), LocalDate.of(2027, 2, 28), LocalDate.of(2028, 2, 29), LocalDate.of(2026, 1, 1))) {
            assertEquals(d, pickerMillisToLocalDate(localDateToPickerMillis(d)))
        }
        assertEquals(Instant.parse("2026-10-22T00:00:00Z").toEpochMilli(), localDateToPickerMillis(LocalDate.of(2026, 10, 22)))
    }

    // ---------- D-02: zone policy & zoneId recomputed on reminder type change ----------

    @Test fun changingBillToLegalSwitchesToFixedAndCapturesCurrentDeviceZone() {
        val ny = ZoneId.of("America/New_York")
        val original = fullReminder().copy(type = ReminderType.BILL, zonePolicy = ZonePolicy.FLOATING, zoneId = addis)
        val rebuilt = buildReminder(original.toFormState().copy(type = ReminderType.LEGAL), original, ny)
        assertEquals(ZonePolicy.FIXED, rebuilt.zonePolicy)
        assertEquals(ny, rebuilt.zoneId)
    }

    @Test fun changingLegalToBillSwitchesToFloatingAndUsesCurrentDeviceZone() {
        val ny = ZoneId.of("America/New_York")
        val original = Reminder(
            id = 4, type = ReminderType.LEGAL, title = "Hearing",
            dueLocal = LocalDateTime.of(2026, 12, 3, 9, 0),
            zoneId = addis, zonePolicy = ZonePolicy.FIXED,
            legal = LegalDetails(LegalKind.HEARING),
        )
        val rebuilt = buildReminder(original.toFormState().copy(type = ReminderType.BILL), original, ny)
        assertEquals(ZonePolicy.FLOATING, rebuilt.zonePolicy)
        assertEquals(ny, rebuilt.zoneId)
    }

    @Test fun changingBetweenTwoFixedTypesPreservesExplicitStoredZone() {
        val ny = ZoneId.of("America/New_York")
        val original = Reminder(
            id = 5, type = ReminderType.LEGAL, title = "Hearing",
            dueLocal = LocalDateTime.of(2026, 12, 3, 9, 0),
            zoneId = addis, zonePolicy = ZonePolicy.FIXED,
            legal = LegalDetails(LegalKind.HEARING),
        )
        val rebuilt = buildReminder(original.toFormState().copy(type = ReminderType.APPOINTMENT), original, ny)
        assertEquals(ZonePolicy.FIXED, rebuilt.zonePolicy)
        assertEquals(addis, rebuilt.zoneId)
    }

    // ---------- D-03: past-date check honors FIXED zone ----------

    @Test fun dueIsInPastUsesFixedStoredZoneInsteadOfDeviceZone() {
        val tokyo = ZoneId.of("Asia/Tokyo") // UTC+9
        val ny = ZoneId.of("America/New_York") // UTC-4 in Oct
        // 2026-10-22T05:00Z = 14:00 Tokyo (so 09:00 Tokyo is past), 01:00 NY (so 09:00 NY is future)
        val now = Instant.parse("2026-10-22T05:00:00Z")

        val tokyoHearing = Reminder(
            id = 6, type = ReminderType.LEGAL, title = "Tokyo hearing",
            dueLocal = LocalDateTime.of(2026, 10, 22, 9, 0),
            zoneId = tokyo, zonePolicy = ZonePolicy.FIXED,
            legal = LegalDetails(LegalKind.HEARING),
        )
        assertTrue(tokyoHearing.toFormState().dueIsInPast(now, utc))

        val nyHearing = tokyoHearing.copy(zoneId = ny)
        val nyNow = Instant.parse("2026-10-22T10:00:00Z") // 06:00 NY, 10:00 UTC
        assertFalse(nyHearing.toFormState().dueIsInPast(nyNow, utc))
    }

    // ---------- D-04: disabled advance alerts preserved ----------

    @Test fun editingWithoutTouchingAlertsPreservesDisabledAlertsAndIds() {
        val original = fullReminder().copy(
            advanceAlerts = listOf(
                AdvanceAlert(id = 10, offsetMinutes = 10080, enabled = true),
                AdvanceAlert(id = 11, offsetMinutes = 1440, enabled = false),
                AdvanceAlert(id = 12, offsetMinutes = 0, enabled = true),
            ),
        )
        val rebuilt = buildReminder(original.toFormState().copy(title = "Rent renamed"), original, utc)
        assertEquals(
            listOf(
                AdvanceAlert(id = 10, offsetMinutes = 10080, enabled = true),
                AdvanceAlert(id = 11, offsetMinutes = 1440, enabled = false),
                AdvanceAlert(id = 12, offsetMinutes = 0, enabled = true),
            ),
            rebuilt.advanceAlerts,
        )
    }

    @Test fun reEnablingADisabledAlertPreservesItsIdAndAvoidsDuplicates() {
        val original = fullReminder().copy(
            advanceAlerts = listOf(
                AdvanceAlert(id = 11, offsetMinutes = 1440, enabled = false),
                AdvanceAlert(id = 12, offsetMinutes = 0, enabled = true),
            ),
        )
        val form = original.toFormState()
        val rebuilt = buildReminder(form.copy(alertOffsets = form.alertOffsets + 1440), original, utc)
        assertEquals(
            listOf(
                AdvanceAlert(id = 11, offsetMinutes = 1440, enabled = true),
                AdvanceAlert(id = 12, offsetMinutes = 0, enabled = true),
            ),
            rebuilt.advanceAlerts,
        )
    }
}
