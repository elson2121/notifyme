package com.notifyme.app.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.notifyme.app.domain.model.ReminderStatus
import com.notifyme.app.ui.common.icon
import com.notifyme.app.ui.common.labelRes

/** Container color per status, taken from the existing Material theme (no new palette). */
@Composable
fun ReminderStatus.containerColor(): Color = when (this) {
    ReminderStatus.OVERDUE -> MaterialTheme.colorScheme.errorContainer
    ReminderStatus.DUE_TODAY -> MaterialTheme.colorScheme.tertiaryContainer
    ReminderStatus.UPCOMING -> MaterialTheme.colorScheme.secondaryContainer
    ReminderStatus.SNOOZED, ReminderStatus.COMPLETED -> MaterialTheme.colorScheme.surfaceVariant
}

@Composable
fun ReminderStatus.contentColor(): Color = when (this) {
    ReminderStatus.OVERDUE -> MaterialTheme.colorScheme.onErrorContainer
    ReminderStatus.DUE_TODAY -> MaterialTheme.colorScheme.onTertiaryContainer
    ReminderStatus.UPCOMING -> MaterialTheme.colorScheme.onSecondaryContainer
    ReminderStatus.SNOOZED, ReminderStatus.COMPLETED -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** Icon + text label + color. */
@Composable
fun StatusChip(status: ReminderStatus, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = status.containerColor(),
        contentColor = status.contentColor(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(status.icon(), contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text = stringResource(status.labelRes()), style = MaterialTheme.typography.labelMedium)
        }
    }
}
