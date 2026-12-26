package com.notifyme.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notifyme.app.R
import com.notifyme.app.domain.model.CompletionRecord
import com.notifyme.app.domain.model.Priority
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ReminderStatus
import com.notifyme.app.domain.usecase.canBeCompletedNow
import com.notifyme.app.ui.common.dueText
import com.notifyme.app.ui.common.formatMoney
import com.notifyme.app.ui.common.currentLocale
import com.notifyme.app.ui.common.instantText
import com.notifyme.app.ui.common.quantityString
import com.notifyme.app.ui.common.recurrenceText
import com.notifyme.app.ui.common.reminderTypeLine
import com.notifyme.app.ui.common.labelRes
import com.notifyme.app.ui.components.StatusChip
import java.time.ZoneId

/**
 * Pending reminder card. Shows only non-sensitive summary data: legal reminders display their
 * kind (e.g. court hearing) but never case reference, client or court name here.
 */
@Composable
fun ReminderCard(
    item: ReminderListItem,
    onOpen: () -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reminder = item.reminder
    Card(onClick = onOpen, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip(item.status)
                if (reminder.priority == Priority.HIGH) {
                    MetaLine(Icons.Filled.Star, stringResource(R.string.priority_high))
                }
            }
            Text(
                text = reminder.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = reminderTypeLine(reminder),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.due_label, dueText(reminder)),
                style = MaterialTheme.typography.bodyMedium,
                color = if (item.status == ReminderStatus.OVERDUE) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            reminder.recurrence?.let { MetaLine(Icons.Filled.Refresh, recurrenceText(it)) }
            val enabledAlerts = reminder.advanceAlerts.count { it.enabled }
            if (enabledAlerts > 0) {
                MetaLine(Icons.Filled.Notifications, quantityString(R.plurals.alerts_count, enabledAlerts))
            }
            if (reminder.checklist.isNotEmpty()) {
                MetaLine(
                    Icons.Filled.Done,
                    stringResource(
                        R.string.checklist_progress,
                        reminder.checklist.count { it.isDone },
                        reminder.checklist.size,
                    ),
                )
            }
            if (reminder.canBeCompletedNow()) {
                TextButton(onClick = onComplete, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_mark_done))
                }
            }
        }
    }
}

/**
 * Archived reminder: plain card (no urgency colour, no alerts are active) with a Restore action.
 * Like the pending card it shows only non-sensitive summary data.
 */
@Composable
fun ArchivedCard(
    reminder: Reminder,
    onOpen: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(onClick = onOpen, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MetaLine(Icons.Filled.Info, stringResource(R.string.status_archived))
            Text(
                text = reminder.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = reminderTypeLine(reminder),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.due_label, dueText(reminder)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onRestore, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.action_restore))
            }
        }
    }
}

/** History entry shown under the Completed filter. Opens details when the reminder still exists. */
@Composable
fun CompletedCard(
    record: CompletionRecord,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val content: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip(ReminderStatus.COMPLETED)
            Text(
                text = record.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(record.type.labelRes()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    R.string.completed_on,
                    instantText(record.completedAt, ZoneId.systemDefault()),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            record.amount?.let {
                Text(
                    text = formatMoney(it.minorUnits, it.currencyCode, currentLocale()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            record.note?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    val reminderId = record.reminderId
    if (reminderId != null) {
        Card(onClick = { onOpen(reminderId) }, modifier = modifier.fillMaxWidth(), content = content)
    } else {
        Card(modifier = modifier.fillMaxWidth(), content = content)
    }
}

@Composable
internal fun MetaLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
