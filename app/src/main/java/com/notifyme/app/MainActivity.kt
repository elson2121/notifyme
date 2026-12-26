package com.notifyme.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifyme.app.platform.notification.NotificationChannels
import com.notifyme.app.platform.scheduling.NotifyMeIntents
import com.notifyme.app.ui.NotifyMeApp
import com.notifyme.app.ui.theme.NotifyMeTheme
import com.notifyme.app.ui.theme.WarmIvory
import kotlinx.coroutines.flow.MutableStateFlow

// AppCompatActivity (a ComponentActivity subclass) is required for in-app language switching
// on all supported Android versions. launchMode=singleTop (manifest) lets a notification tap
// reach an already-open app through onNewIntent.
class MainActivity : AppCompatActivity() {

    /** Reminder a notification asked us to open; consumed by the navigation once handled. */
    private val pendingReminderId = MutableStateFlow<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val warmIvory = WarmIvory.toArgb()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(warmIvory, warmIvory),
            navigationBarStyle = SystemBarStyle.light(warmIvory, warmIvory),
        )
        NotificationChannels.ensure(this) // refreshes localized channel names after a language change
        if (savedInstanceState == null) handleIntent(intent) // not again after rotation
        setContent {
            NotifyMeTheme {
                val requested by pendingReminderId.collectAsStateWithLifecycle()
                NotifyMeApp(
                    openReminderRequest = requested,
                    onOpenReminderHandled = { pendingReminderId.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val id = intent?.getLongExtra(NotifyMeIntents.EXTRA_REMINDER_ID, -1L) ?: -1L
        if (id > 0L) pendingReminderId.value = id
    }
}
