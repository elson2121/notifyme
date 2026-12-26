package com.notifyme.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationNavigationTest {

    @Test fun sameReminderDetailsAlreadyOnTopSkipsDuplicateNavigation() {
        assertFalse(
            shouldNavigateToReminderDetails(
                currentRoute = "reminder/{reminderId}",
                currentReminderId = 5L,
                requestedReminderId = 5L,
            ),
        )
    }

    @Test fun differentReminderOrOtherScreenNavigatesNormally() {
        assertTrue(
            shouldNavigateToReminderDetails(
                currentRoute = "reminder/{reminderId}",
                currentReminderId = 5L,
                requestedReminderId = 7L,
            ),
        )
        assertTrue(
            shouldNavigateToReminderDetails(
                currentRoute = "home",
                currentReminderId = null,
                requestedReminderId = 5L,
            ),
        )
        assertTrue(
            shouldNavigateToReminderDetails(
                currentRoute = null,
                currentReminderId = null,
                requestedReminderId = 5L,
            ),
        )
    }
}
