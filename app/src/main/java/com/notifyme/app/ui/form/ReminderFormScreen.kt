package com.notifyme.app.ui.form

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.notifyme.app.R
import com.notifyme.app.domain.model.BillKind
import com.notifyme.app.domain.model.LegalKind
import com.notifyme.app.domain.model.MAX_TITLE_LENGTH
import com.notifyme.app.domain.model.Priority
import com.notifyme.app.domain.model.RecurrenceUnit
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.ui.common.alertOffsetText
import com.notifyme.app.ui.common.currentLocale
import com.notifyme.app.ui.common.formatDate
import com.notifyme.app.ui.common.formatTime
import com.notifyme.app.ui.common.labelRes
import com.notifyme.app.ui.settings.LoadingBox
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

typealias FormChange = ((ReminderFormState) -> ReminderFormState) -> Unit

@Composable
fun ReminderFormScreen(
    uiState: ReminderFormUiState,
    onChange: FormChange,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        uiState.isLoading -> LoadingBox(modifier)
        uiState.notFound -> Box(modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
            Text(
                text = stringResource(R.string.details_not_found),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        else -> FormContent(uiState, onChange, onSave, onCancel, modifier)
    }
}

@Composable
private fun FormContent(
    uiState: ReminderFormUiState,
    onChange: FormChange,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier,
) {
    val form = uiState.form
    val errors = uiState.errors
    Column(modifier = modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CategorySection(form, onChange)
            TitleSection(form, errors, onChange)
            DueSection(uiState.originalType, form, errors, onChange)
            PrioritySection(form, onChange)
            OutlinedTextField(
                value = form.location,
                onValueChange = { v -> onChange { it.copy(location = v) } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.form_location)) },
                singleLine = true,
            )
            if (usesAmount(form.type)) MoneySection(form, errors, onChange)
            if (form.type == ReminderType.LEGAL) LegalSection(form, onChange)
            AlertsSection(form, onChange)
            RecurrenceSection(form, errors, onChange)
            ChecklistSection(form, onChange)
        }
        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.action_cancel)) }
            Button(
                onClick = onSave,
                enabled = !uiState.isSaving,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
                if (uiState.isSaving) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.form_save))
                }
            }
        }
    }
}

// ---------------- sections ----------------

@Composable
private fun CategorySection(form: ReminderFormState, onChange: FormChange) {
    Section(R.string.form_section_category) {
        ChoiceChips(
            options = ReminderType.entries,
            selected = form.type,
            label = { stringResource(it.labelRes()) },
            onSelect = { v -> onChange { it.copy(type = v) } },
        )
        if (form.type == ReminderType.BILL) {
            Label(R.string.form_bill_kind)
            ChoiceChips(
                options = BillKind.entries,
                selected = form.billKind,
                label = { stringResource(it.labelRes()) },
                onSelect = { v -> onChange { it.copy(billKind = v) } },
            )
        }
        if (form.type == ReminderType.LEGAL) {
            Label(R.string.form_legal_kind)
            ChoiceChips(
                options = LegalKind.entries,
                selected = form.legalKind,
                label = { stringResource(it.labelRes()) },
                onSelect = { v -> onChange { it.copy(legalKind = v) } },
            )
        }
    }
}

@Composable
private fun TitleSection(form: ReminderFormState, errors: Set<FormError>, onChange: FormChange) {
    val titleError = errors.firstOrNull { it == FormError.TITLE_REQUIRED || it == FormError.TITLE_TOO_LONG }
    OutlinedTextField(
        value = form.title,
        onValueChange = { v -> onChange { it.copy(title = v) } },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.form_title_label)) },
        isError = titleError != null,
        supportingText = if (titleError != null) {
            { Text(stringResource(titleError.messageRes(), MAX_TITLE_LENGTH)) }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
    OutlinedTextField(
        value = form.description,
        onValueChange = { v -> onChange { it.copy(description = v) } },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.form_description_label)) },
        minLines = 2,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DueSection(
    originalType: ReminderType?,
    form: ReminderFormState,
    errors: Set<FormError>,
    onChange: FormChange,
) {
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showTime by rememberSaveable { mutableStateOf(false) }
    val locale = currentLocale()
    val dateError = FormError.DATE_REQUIRED in errors

    Section(R.string.form_section_when) {
        OutlinedButton(
            onClick = { showDate = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(
                form.dueDate?.let { formatDate(it, locale) }
                    ?: stringResource(R.string.form_select_date),
            )
        }
        if (dateError) ErrorText(R.string.error_date_required)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = form.timeEnabled,
                    role = Role.Switch,
                    onValueChange = { v -> onChange { it.copy(timeEnabled = v) } },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.form_use_time),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
            )
            Switch(checked = form.timeEnabled, onCheckedChange = null)
        }
        if (form.timeEnabled) {
            OutlinedButton(
                onClick = { showTime = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(formatTime(form.dueTime, locale)) }
        }
        val deviceZone = ZoneId.systemDefault()
        val (effectivePolicy, effectiveZone) = resolveZoneForSave(
            targetType = form.type,
            originalType = originalType,
            originalZonePolicy = form.zonePolicy,
            originalZoneId = form.zoneId,
            deviceZone = deviceZone,
        )
        if (form.dueIsInPast(Instant.now(), deviceZone, effectivePolicy, effectiveZone)) {
            Text(
                text = stringResource(R.string.form_past_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showDate) {
        DateDialog(
            initial = form.dueDate,
            onDismiss = { showDate = false },
            onConfirm = { date ->
                showDate = false
                onChange { it.copy(dueDate = date) }
            },
        )
    }
    if (showTime) {
        TimeDialog(
            initial = form.dueTime,
            onDismiss = { showTime = false },
            onConfirm = { time ->
                showTime = false
                onChange { it.copy(dueTime = time) }
            },
        )
    }
}

@Composable
private fun PrioritySection(form: ReminderFormState, onChange: FormChange) {
    Section(R.string.form_priority) {
        ChoiceChips(
            options = Priority.entries,
            selected = form.priority,
            label = {
                stringResource(
                    when (it) {
                        Priority.LOW -> R.string.priority_low
                        Priority.NORMAL -> R.string.priority_normal
                        Priority.HIGH -> R.string.priority_chip_high
                    },
                )
            },
            onSelect = { v -> onChange { it.copy(priority = v) } },
        )
    }
}

@Composable
private fun MoneySection(form: ReminderFormState, errors: Set<FormError>, onChange: FormChange) {
    val amountError = FormError.AMOUNT_INVALID in errors
    val currencyError = FormError.CURRENCY_INVALID in errors
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        OutlinedTextField(
            value = form.amountText,
            onValueChange = { v -> onChange { it.copy(amountText = v) } },
            modifier = Modifier.weight(2f),
            label = { Text(stringResource(R.string.form_amount)) },
            isError = amountError,
            supportingText = if (amountError) {
                { Text(stringResource(R.string.error_amount_invalid)) }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        OutlinedTextField(
            value = form.currency,
            onValueChange = { v -> onChange { it.copy(currency = v.take(3).uppercase()) } },
            modifier = Modifier.weight(1f),
            label = { Text(stringResource(R.string.form_currency)) },
            isError = currencyError,
            supportingText = if (currencyError) {
                { Text(stringResource(R.string.error_currency_invalid)) }
            } else {
                null
            },
            singleLine = true,
        )
    }
}

@Composable
private fun LegalSection(form: ReminderFormState, onChange: FormChange) {
    Section(R.string.details_legal) {
        Text(
            text = stringResource(R.string.form_legal_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = form.courtName,
            onValueChange = { v -> onChange { it.copy(courtName = v) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.form_court)) },
            singleLine = true,
        )
        OutlinedTextField(
            value = form.caseReference,
            onValueChange = { v -> onChange { it.copy(caseReference = v) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.form_case_reference)) },
            singleLine = true,
        )
        OutlinedTextField(
            value = form.clientName,
            onValueChange = { v -> onChange { it.copy(clientName = v) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.form_client)) },
            singleLine = true,
        )
        OutlinedTextField(
            value = form.legalNotes,
            onValueChange = { v -> onChange { it.copy(legalNotes = v) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.form_legal_notes)) },
            minLines = 2,
        )
    }
}

@Composable
private fun AlertsSection(form: ReminderFormState, onChange: FormChange) {
    // Offsets already on the reminder (enabled or disabled) are always shown, never silently dropped.
    val disabledOffsets = form.disabledAlerts.map { it.offsetMinutes }.toSet()
    val options = (ALERT_PRESETS + form.alertOffsets + disabledOffsets).distinct().sorted()
    Section(R.string.form_alerts) {
        Text(
            text = stringResource(R.string.form_alerts_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ToggleChips(
            options = options,
            selected = form.alertOffsets,
            label = { offset ->
                val base = alertOffsetText(offset)
                if (offset in disabledOffsets && offset !in form.alertOffsets) {
                    "$base (${stringResource(R.string.alert_off)})"
                } else {
                    base
                }
            },
            onToggle = { offset ->
                onChange {
                    val enabling = offset !in it.alertOffsets
                    it.copy(
                        alertOffsets = if (enabling) it.alertOffsets + offset else it.alertOffsets - offset,
                        disabledAlerts = it.disabledAlerts.filterNot { d -> d.offsetMinutes == offset },
                    )
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurrenceSection(form: ReminderFormState, errors: Set<FormError>, onChange: FormChange) {
    var showEndDate by rememberSaveable { mutableStateOf(false) }
    val locale = currentLocale()
    Section(R.string.form_recurrence) {
        ChoiceChips(
            options = RecurrenceChoice.entries,
            selected = form.recurrenceChoice,
            label = {
                stringResource(
                    when (it) {
                        RecurrenceChoice.NONE -> R.string.recurrence_none
                        RecurrenceChoice.WEEKLY -> R.string.recurrence_weekly
                        RecurrenceChoice.MONTHLY -> R.string.recurrence_monthly
                        RecurrenceChoice.QUARTERLY -> R.string.recurrence_quarterly
                        RecurrenceChoice.YEARLY -> R.string.recurrence_yearly
                        RecurrenceChoice.CUSTOM -> R.string.recurrence_custom
                    },
                )
            },
            onSelect = { v -> onChange { it.copy(recurrenceChoice = v) } },
        )
        if (form.recurrenceChoice == RecurrenceChoice.CUSTOM) {
            val intervalError = FormError.INTERVAL_INVALID in errors
            OutlinedTextField(
                value = form.customInterval,
                onValueChange = { v -> onChange { it.copy(customInterval = v.filter(Char::isDigit).take(3)) } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.form_custom_every)) },
                isError = intervalError,
                supportingText = if (intervalError) {
                    { Text(stringResource(R.string.error_interval_invalid)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            ChoiceChips(
                options = RecurrenceUnit.entries,
                selected = form.customUnit,
                label = {
                    stringResource(
                        when (it) {
                            RecurrenceUnit.DAY -> R.string.unit_days
                            RecurrenceUnit.WEEK -> R.string.unit_weeks
                            RecurrenceUnit.MONTH -> R.string.unit_months
                            RecurrenceUnit.YEAR -> R.string.unit_years
                        },
                    )
                },
                onSelect = { v -> onChange { it.copy(customUnit = v) } },
            )
        }
        if (form.recurrenceChoice != RecurrenceChoice.NONE) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showEndDate = true },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text(
                        form.recurrenceEnd?.let { stringResource(R.string.recurrence_until, formatDate(it, locale)) }
                            ?: stringResource(R.string.form_ends_on),
                    )
                }
                if (form.recurrenceEnd != null) {
                    TextButton(onClick = { onChange { it.copy(recurrenceEnd = null) } }) {
                        Text(stringResource(R.string.form_clear))
                    }
                }
            }
            if (FormError.RECURRENCE_END_INVALID in errors) ErrorText(R.string.error_recurrence_end)
            Text(
                text = stringResource(R.string.form_recurrence_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (showEndDate) {
        DateDialog(
            initial = form.recurrenceEnd ?: form.dueDate,
            onDismiss = { showEndDate = false },
            onConfirm = { date ->
                showEndDate = false
                onChange { it.copy(recurrenceEnd = date) }
            },
        )
    }
}

@Composable
private fun ChecklistSection(form: ReminderFormState, onChange: FormChange) {
    Section(R.string.form_checklist) {
        form.checklist.forEach { item ->
            androidx.compose.runtime.key(item.key) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Checkbox(
                        checked = item.done,
                        onCheckedChange = { v ->
                            onChange { s -> s.copy(checklist = s.checklist.map { if (it.key == item.key) it.copy(done = v) else it }) }
                        },
                    )
                    OutlinedTextField(
                        value = item.text,
                        onValueChange = { v ->
                            onChange { s -> s.copy(checklist = s.checklist.map { if (it.key == item.key) it.copy(text = v) else it }) }
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.form_checklist_item)) },
                        singleLine = true,
                    )
                    IconButton(onClick = {
                        onChange { s -> s.copy(checklist = s.checklist.filterNot { it.key == item.key }) }
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.form_remove_item))
                    }
                }
            }
        }
        OutlinedButton(
            onClick = {
                onChange { s ->
                    val nextKey = (s.checklist.maxOfOrNull { it.key } ?: 0L) + 1L
                    s.copy(checklist = s.checklist + ChecklistDraft(nextKey, ""))
                }
            },
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.form_add_item)) }
    }
}

// ---------------- building blocks ----------------

@Composable
private fun Section(titleRes: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
private fun Label(textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ErrorText(textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceChips(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option)) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ToggleChips(
    options: List<T>,
    selected: Set<T>,
    label: @Composable (T) -> String,
    onToggle: (T) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = option in selected,
                onClick = { onToggle(option) },
                label = { Text(label(option)) },
            )
        }
    }
}

private fun FormError.messageRes(): Int = when (this) {
    FormError.TITLE_REQUIRED -> R.string.error_title_required
    FormError.TITLE_TOO_LONG -> R.string.error_title_too_long
    FormError.DATE_REQUIRED -> R.string.error_date_required
    FormError.AMOUNT_INVALID -> R.string.error_amount_invalid
    FormError.CURRENCY_INVALID -> R.string.error_currency_invalid
    FormError.INTERVAL_INVALID -> R.string.error_interval_invalid
    FormError.RECURRENCE_END_INVALID -> R.string.error_recurrence_end
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(initial: LocalDate?, onDismiss: () -> Unit, onConfirm: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial?.let(::localDateToPickerMillis))
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onConfirm(pickerMillisToLocalDate(it)) } },
                enabled = state.selectedDateMillis != null,
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) {
        DatePicker(state = state)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onConfirm: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = DateFormat.is24HourFormat(LocalContext.current),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        text = { TimePicker(state = state) },
    )
}
