package com.notifyme.app.ui.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.notifyme.app.R
import com.notifyme.app.domain.model.Priority
import com.notifyme.app.domain.model.Reminder
import com.notifyme.app.domain.model.ZonePolicy
import com.notifyme.app.domain.usecase.canBeCompletedNow
import com.notifyme.app.domain.usecase.canBeReopened
import com.notifyme.app.ui.common.alertOffsetText
import com.notifyme.app.ui.common.currentLocale
import com.notifyme.app.ui.common.dueText
import com.notifyme.app.ui.common.formatDate
import com.notifyme.app.ui.common.formatMoney
import com.notifyme.app.ui.common.instantText
import com.notifyme.app.ui.common.recurrenceText
import com.notifyme.app.ui.common.reminderTypeLine
import com.notifyme.app.ui.components.ConfirmCompleteDialog
import com.notifyme.app.ui.components.ConfirmDeleteDialog
import com.notifyme.app.ui.components.ConfirmReopenDialog
import com.notifyme.app.ui.components.StatusChip
import com.notifyme.app.ui.home.MetaLine
import com.notifyme.app.ui.settings.LoadingBox
import java.time.ZoneId

/**
 * Read-only details. Editing arrives with the reminder form in a later stage. Legal fields are
 * shown here (inside the app) but are intentionally absent from the Home list.
 */
@Composable
fun ReminderDetailsScreen(
    uiState: ReminderDetailsUiState,
    onComplete: () -> Unit,
    onReopen: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    onArchive: () -> Unit = {},
    onRestore: () -> Unit = {},
    onDelete: () -> Unit = {},
) {
    val reminder = uiState.reminder
    when {
        uiState.isLoading -> LoadingBox(modifier)
        uiState.hasError || reminder == null -> Box(modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
            Text(
                text = stringResource(if (uiState.hasError) R.string.home_error else R.string.details_not_found),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        else -> DetailsContent(uiState, reminder, onComplete, onReopen, onEdit, onArchive, onRestore, onDelete, modifier)
    }
}

@Composable
private fun DetailsContent(
    uiState: ReminderDetailsUiState,
    reminder: Reminder,
    onComplete: () -> Unit,
    onReopen: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    if (confirming) {
        ConfirmCompleteDialog(
            onConfirm = {
                confirming = false
                onComplete()
            },
            onDismiss = { confirming = false },
        )
    }
    var reopening by rememberSaveable { mutableStateOf(false) }
    if (reopening) {
        ConfirmReopenDialog(
            onConfirm = {
                reopening = false
                onReopen()
            },
            onDismiss = { reopening = false },
        )
    }
    var deleting by rememberSaveable { mutableStateOf(false) }
    if (deleting) {
        ConfirmDeleteDialog(
            onConfirm = {
                deleting = false
                onDelete()
            },
            onDismiss = { deleting = false },
        )
    }
    val locale = currentLocale()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Archived reminders are inactive, so no overdue/today status is shown for them.
            if (!reminder.isArchived) uiState.status?.let { StatusChip(it) }
            if (reminder.isArchived) MetaLine(Icons.Filled.Info, stringResource(R.string.status_archived))
            if (reminder.priority == Priority.HIGH) {
                MetaLine(Icons.Filled.Star, stringResource(R.string.priority_high))
            }
        }
        Text(
            text = reminder.title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = reminderTypeLine(reminder),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        reminder.description?.let { Text(text = it, style = MaterialTheme.typography.bodyLarge) }

        Section(R.string.details_section_when) {
            Text(text = dueText(reminder), style = MaterialTheme.typography.bodyLarge)
            if (reminder.zonePolicy == ZonePolicy.FIXED) {
                Field(R.string.details_time_zone, reminder.zoneId.id)
            }
            reminder.recurrence?.let { recurrence ->
                MetaLine(Icons.Filled.Refresh, recurrenceText(recurrence))
                recurrence.endDate?.let {
                    Text(
                        text = stringResource(R.string.recurrence_until, formatDate(it, locale)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        reminder.amount?.let { Field(R.string.details_amount, formatMoney(it.minorUnits, it.currencyCode, locale)) }
        reminder.location?.let { Field(R.string.details_location, it) }

        if (reminder.advanceAlerts.isNotEmpty()) {
            Section(R.string.details_alerts) {
                reminder.advanceAlerts.forEach { alert ->
                    val text = alertOffsetText(alert.offsetMinutes)
                    MetaLine(
                        Icons.Filled.Notifications,
                        if (alert.enabled) text else "$text (${stringResource(R.string.alert_off)})",
                    )
                }
            }
        }

        if (reminder.checklist.isNotEmpty()) {
            Section(R.string.details_checklist) {
                reminder.checklist.forEach { item ->
                    val state = stringResource(if (item.isDone) R.string.checklist_item_done else R.string.checklist_item_open)
                    MetaLine(
                        Icons.Filled.CheckCircle,
                        stringResource(R.string.checklist_item_line, item.text, state),
                    )
                }
            }
        }

        reminder.legal?.let { legal ->
            Section(R.string.details_legal) {
                legal.courtName?.let { Field(R.string.details_court, it) }
                legal.caseReference?.let { Field(R.string.details_case_reference, it) }
                legal.clientName?.let { Field(R.string.details_client, it) }
                legal.notes?.let { Field(R.string.details_legal_notes, it) }
            }
        }

        Section(R.string.details_history) {
            if (uiState.history.isEmpty()) {
                Text(text = stringResource(R.string.details_no_history), style = MaterialTheme.typography.bodyMedium)
            } else {
                uiState.history.forEach { record ->
                    Text(
                        text = stringResource(R.string.completed_on, instantText(record.completedAt, ZoneId.systemDefault())),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    record.note?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }

        if (reminder.canBeCompletedNow()) {
            Button(
                onClick = { confirming = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.action_mark_done)) }
        }

        if (reminder.canBeReopened()) {
            OutlinedButton(
                onClick = { reopening = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.action_reopen)) }
        }
        if (!reminder.isArchived) {
            OutlinedButton(
                onClick = onEdit,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.action_edit)) }
            OutlinedButton(
                onClick = onArchive,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.action_archive)) }
        } else {
            Button(
                onClick = onRestore,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.action_restore)) }
        }
        OutlinedButton(
            onClick = { deleting = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(text = stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun Section(titleRes: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(Modifier.padding(bottom = 4.dp))
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable
private fun Field(labelRes: Int, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = MaterialTheme.typography.bodyLarge)
    }
}
