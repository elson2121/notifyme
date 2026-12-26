package com.notifyme.app.platform

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.notifyme.app.platform.notification.NotificationChannels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationChannelsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(NotificationManager::class.java)

    @Test fun ensureCreatesBothChannelsWithTheExpectedImportance() {
        NotificationChannels.ensure(context)
        NotificationChannels.ensure(context) // idempotent: calling again must not fail or duplicate
        val advance = manager.getNotificationChannel(NotificationChannels.ADVANCE)
        val due = manager.getNotificationChannel(NotificationChannels.DUE)
        assertNotNull(advance)
        assertNotNull(due)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, advance!!.importance)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, due!!.importance)
        assertEquals(true, due.shouldVibrate())
    }
}
