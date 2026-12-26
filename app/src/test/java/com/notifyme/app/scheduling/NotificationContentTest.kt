package com.notifyme.app.scheduling

import com.notifyme.app.domain.model.LegalDetails
import com.notifyme.app.domain.model.LegalKind
import com.notifyme.app.domain.model.MessageTone
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.domain.model.UserSettings
import com.notifyme.app.domain.scheduling.NotificationTitleKind
import com.notifyme.app.domain.scheduling.greetingTone
import com.notifyme.app.domain.scheduling.notificationTitleKind
import com.notifyme.app.testutil.testReminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class NotificationContentTest {
    private val due = LocalDateTime.of(2026, 11, 10, 9, 0)

    @Test fun everyReminderTypeAndLegalKindHasASoonAndANowTitle() {
        val kinds = mutableSetOf<NotificationTitleKind>()
        for (type in ReminderType.entries.filter { it != ReminderType.LEGAL }) {
            val r = testReminder(1, due, type = type)
            kinds += notificationTitleKind(r, 1440)
            kinds += notificationTitleKind(r, 0)
        }
        for (kind in LegalKind.entries) {
            val r = testReminder(1, due, type = ReminderType.LEGAL).copy(legal = LegalDetails(kind))
            kinds += notificationTitleKind(r, 1440)
            kinds += notificationTitleKind(r, 0)
        }
        assertEquals(NotificationTitleKind.entries.toSet(), kinds) // all 20 used, none shared
    }

    @Test fun advanceAlertsAreSoonAndTheDueTimeAlertIsNow() {
        val bill = testReminder(1, due, type = ReminderType.BILL)
        assertEquals(NotificationTitleKind.BILL_SOON, notificationTitleKind(bill, 10080))
        assertEquals(NotificationTitleKind.BILL_NOW, notificationTitleKind(bill, 0))
        val hearing = testReminder(1, due, type = ReminderType.LEGAL).copy(legal = LegalDetails(LegalKind.HEARING))
        assertEquals(NotificationTitleKind.HEARING_SOON, notificationTitleKind(hearing, 1440))
    }

    @Test fun greetingUsesTheNameOnlyWhenPersonalizationIsOnAndANameExists() {
        assertEquals(MessageTone.CALM, greetingTone(UserSettings(displayName = "Elson", tone = MessageTone.CALM)))
        assertNull(greetingTone(UserSettings(displayName = "Elson", personalizedMessages = false)))
        assertNull(greetingTone(UserSettings(displayName = "   ")))
        assertNull(greetingTone(UserSettings()))
        assertTrue(
            MessageTone.entries.filter { it != MessageTone.OFF }
                .all { greetingTone(UserSettings(displayName = "E", tone = it)) == it },
        )
        assertNull(greetingTone(UserSettings(displayName = "E", tone = MessageTone.OFF)))
    }
}
