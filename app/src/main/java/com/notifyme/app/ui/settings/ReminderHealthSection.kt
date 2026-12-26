package com.notifyme.app.ui.settings

import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.notifyme.app.R
import com.notifyme.app.platform.notification.NotificationCapabilities
import com.notifyme.app.ui.theme.DeepBurgundy
import com.notifyme.app.ui.theme.WarmSand

/**
 * Shows what Android currently allows for reminders and offers the right system screen to fix it.
 * Re-checked every time the user returns to the app (e.g. from system settings). Uses clean,
 * color-coded text rows (no warning or check icons).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderHealthSection() {
    val context = LocalContext.current
    val capabilities = remember { NotificationCapabilities(context) }
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val notificationsOn = remember(refresh) { capabilities.notificationsEnabled() }
    val exactOn = remember(refresh) { capabilities.exactAlarmsAllowed() }
    val channelBlocked = remember(refresh) { notificationsOn && capabilities.anyChannelBlocked() }

    fun open(intent: Intent?) {
        if (intent != null) runCatching { context.startActivity(intent) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(R.string.health_title)
        StatusRow(
            ok = notificationsOn,
            text = if (notificationsOn) R.string.health_notifications_on else R.string.health_notifications_off,
        )
        if (!notificationsOn) {
            ActionButton(R.string.health_open_notification_settings) { open(capabilities.notificationSettingsIntent()) }
        }
        if (channelBlocked) {
            StatusRow(ok = false, text = R.string.health_channel_blocked)
            ActionButton(R.string.health_open_notification_settings) { open(capabilities.notificationSettingsIntent()) }
        }
        StatusRow(
            ok = exactOn,
            text = if (exactOn) R.string.health_exact_on else R.string.health_exact_off,
        )
        if (!exactOn) {
            ActionButton(R.string.health_open_alarm_settings) { open(capabilities.exactAlarmSettingsIntent()) }
        }
        Text(
            text = stringResource(R.string.health_battery_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
            ActionButton(R.string.health_open_battery_settings) { open(capabilities.batterySettingsIntent()) }
            if (notificationsOn && !channelBlocked) {
                ActionButton(R.string.health_open_notification_settings) { open(capabilities.notificationSettingsIntent()) }
            }
        }
    }
}

@Composable
private fun StatusRow(ok: Boolean, @StringRes text: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
            ),
            color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun ActionButton(@StringRes label: Int, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 44.dp),
        shape = CircleShape,
        border = BorderStroke(1.dp, WarmSand),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = DeepBurgundy),
    ) {
        Text(stringResource(label))
    }
}
