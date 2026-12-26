package com.notifyme.app.platform

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.notifyme.app.domain.scheduling.AlertKey
import com.notifyme.app.domain.scheduling.PlannedAlert
import com.notifyme.app.platform.scheduling.AndroidAlarmGateway
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/**
 * Real AlarmManager/PendingIntent identity on a device or emulator. Proves that scheduling the
 * same alert repeatedly yields ONE alarm, and that cancelling removes exactly that alarm. It works
 * whether or not exact alarms are allowed (the gateway falls back to an inexact alarm).
 * It does NOT prove that a notification is shown when the alarm fires: see the manual checklist.
 */
@RunWith(AndroidJUnit4::class)
class AndroidAlarmGatewayTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val gateway = AndroidAlarmGateway(context)
    private val atDue = AlertKey(987_001L, 0)
    private val dayBefore = AlertKey(987_001L, 1440)

    private fun alert(key: AlertKey): PlannedAlert {
        val when_ = Instant.now().plusSeconds(3_600)
        return PlannedAlert(key, when_, when_)
    }

    @After fun cleanUp() {
        gateway.cancel(atDue)
        gateway.cancel(dayBefore)
    }

    @Test fun schedulingCreatesAnAlarmAndCancellingRemovesIt() {
        assertFalse(gateway.isScheduled(atDue))
        gateway.schedule(alert(atDue))
        assertTrue(gateway.isScheduled(atDue))
        gateway.cancel(atDue)
        assertFalse(gateway.isScheduled(atDue))
    }

    @Test fun schedulingTheSameAlertTwiceDoesNotCreateASecondAlarm() {
        gateway.schedule(alert(atDue))
        gateway.schedule(alert(atDue))
        gateway.cancel(atDue) // a single cancel must be enough
        assertFalse(gateway.isScheduled(atDue))
    }

    @Test fun differentOffsetsOfOneReminderAreIndependent() {
        gateway.schedule(alert(atDue))
        gateway.schedule(alert(dayBefore))
        gateway.cancel(dayBefore)
        assertTrue(gateway.isScheduled(atDue))
        assertFalse(gateway.isScheduled(dayBefore))
    }

    @Test fun cancellingAnUnknownAlertIsHarmless() {
        gateway.cancel(AlertKey(987_999L, 5))
        assertFalse(gateway.isScheduled(AlertKey(987_999L, 5)))
    }
}
