package com.notifyme.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.notifyme.app.R
import com.notifyme.app.domain.model.ReminderFilter
import com.notifyme.app.domain.model.ReminderStatus
import com.notifyme.app.ui.common.labelRes
import com.notifyme.app.ui.components.ConfirmCompleteDialog
import com.notifyme.app.ui.settings.LoadingBox
import com.notifyme.app.ui.theme.CounterTextStyle
import com.notifyme.app.ui.theme.DeepBurgundy
import com.notifyme.app.ui.theme.MutedWarmTaupe
import com.notifyme.app.ui.theme.SoftPaperWhite
import com.notifyme.app.ui.theme.WarmCharcoal
import com.notifyme.app.ui.theme.WarmIvory
import com.notifyme.app.ui.theme.WarmSand

private val SummaryCardShape = RoundedCornerShape(18.dp)

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onFilterSelected: (ReminderFilter) -> Unit,
    onOpenReminder: (Long) -> Unit,
    onCompleteReminder: (Long) -> Unit,
    onAddReminder: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onRestoreReminder: (Long) -> Unit = {},
) {
    var pendingCompleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    pendingCompleteId?.let { id ->
        ConfirmCompleteDialog(
            onConfirm = {
                onCompleteReminder(id)
                pendingCompleteId = null
            },
            onDismiss = { pendingCompleteId = null },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        // Extra bottom space so the Add reminder button never covers the last card.
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "header") { HomeHeader(uiState.greetingName) }
        when {
            uiState.isLoading -> item(key = "loading") {
                LoadingBox(Modifier.fillMaxWidth().height(200.dp))
            }
            uiState.hasError -> item(key = "error") { ErrorState(onRetry) }
            else -> {
                item(key = "summary") { SummaryGrid(uiState, onFilterSelected) }
                item(key = "filters") { FilterRow(uiState.filter, onFilterSelected) }
                if (uiState.filter == ReminderFilter.COMPLETED) {
                    if (uiState.completed.isEmpty()) {
                        item(key = "empty") {
                            EmptyState(
                                R.string.home_empty_completed,
                                null,
                                showAdd = false,
                                onAddReminder = onAddReminder,
                                modifier = Modifier.fillParentMaxHeight(0.45f),
                            )
                        }
                    } else {
                        items(uiState.completed, key = { "completed-${it.id}" }) { record ->
                            CompletedCard(record, onOpen = onOpenReminder)
                        }
                    }
                } else if (uiState.filter == ReminderFilter.ARCHIVED) {
                    if (uiState.archived.isEmpty()) {
                        item(key = "empty") {
                            EmptyState(
                                R.string.home_empty_archived,
                                null,
                                showAdd = false,
                                onAddReminder = onAddReminder,
                                modifier = Modifier.fillParentMaxHeight(0.45f),
                            )
                        }
                    } else {
                        items(uiState.archived, key = { "archived-${it.id}" }) { reminder ->
                            ArchivedCard(
                                reminder = reminder,
                                onOpen = { onOpenReminder(reminder.id) },
                                onRestore = { onRestoreReminder(reminder.id) },
                            )
                        }
                    }
                } else if (uiState.items.isEmpty()) {
                    item(key = "empty") {
                        if (uiState.pendingTotal == 0) {
                            EmptyState(
                                R.string.home_empty_all_title,
                                R.string.home_empty_all_body,
                                showAdd = true,
                                onAddReminder = onAddReminder,
                                modifier = Modifier.fillParentMaxHeight(0.45f),
                            )
                        } else {
                            EmptyState(
                                R.string.home_empty_filter,
                                null,
                                showAdd = false,
                                onAddReminder = onAddReminder,
                                modifier = Modifier.fillParentMaxHeight(0.45f),
                            )
                        }
                    }
                } else {
                    items(uiState.items, key = { "reminder-${it.reminder.id}" }) { item ->
                        ReminderCard(
                            item = item,
                            onOpen = { onOpenReminder(item.reminder.id) },
                            onComplete = { pendingCompleteId = item.reminder.id },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(greetingName: String) {
    Column(
        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge,
            color = DeepBurgundy,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = if (greetingName.isBlank()) {
                stringResource(R.string.home_greeting_generic)
            } else {
                stringResource(R.string.home_greeting, greetingName)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MutedWarmTaupe,
        )
    }
}

@Composable
private fun SummaryGrid(uiState: HomeUiState, onSelect: (ReminderFilter) -> Unit) {
    val counts = uiState.counts
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryCard(ReminderStatus.OVERDUE, counts.overdue, { onSelect(ReminderFilter.OVERDUE) }, Modifier.weight(1f))
            SummaryCard(ReminderStatus.DUE_TODAY, counts.today, { onSelect(ReminderFilter.TODAY) }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryCard(ReminderStatus.UPCOMING, counts.upcoming, { onSelect(ReminderFilter.UPCOMING) }, Modifier.weight(1f))
            SummaryCard(ReminderStatus.COMPLETED, counts.completed, { onSelect(ReminderFilter.COMPLETED) }, Modifier.weight(1f))
        }
    }
}

/** Clean typography-only editorial card (no icons): label at top-left, tabular count below. */
@Composable
private fun SummaryCard(
    status: ReminderStatus,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val countColor = when {
        count > 0 && status == ReminderStatus.OVERDUE -> MaterialTheme.colorScheme.error
        count > 0 -> DeepBurgundy
        else -> WarmCharcoal
    }
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = SummaryCardShape,
        border = BorderStroke(1.dp, WarmSand),
        colors = CardDefaults.cardColors(
            containerColor = SoftPaperWhite,
            contentColor = WarmCharcoal,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = stringResource(status.labelRes()),
                style = MaterialTheme.typography.labelLarge,
                color = MutedWarmTaupe,
            )
            Text(
                text = count.toString(),
                style = CounterTextStyle.copy(fontWeight = FontWeight.Bold),
                color = countColor,
            )
        }
    }
}

@Composable
private fun FilterRow(selected: ReminderFilter, onSelect: (ReminderFilter) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReminderFilter.entries.forEach { filter ->
            val isSelected = filter == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(filter) },
                shape = CircleShape,
                label = {
                    Text(
                        text = stringResource(filter.labelRes()),
                        maxLines = 1,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = SoftPaperWhite,
                    labelColor = DeepBurgundy,
                    selectedContainerColor = DeepBurgundy,
                    selectedLabelColor = WarmIvory,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = WarmSand,
                    selectedBorderColor = DeepBurgundy,
                    borderWidth = 1.dp,
                    selectedBorderWidth = 1.dp,
                ),
            )
        }
    }
}

@Composable
private fun EmptyState(
    titleRes: Int,
    bodyRes: Int?,
    showAdd: Boolean,
    onAddReminder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleMedium,
                color = WarmCharcoal,
                textAlign = TextAlign.Center,
            )
            if (bodyRes != null) {
                Text(
                    text = stringResource(bodyRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedWarmTaupe,
                    textAlign = TextAlign.Center,
                )
            }
            if (showAdd) {
                OutlinedButton(
                    onClick = onAddReminder,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .heightIn(min = 48.dp),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, DeepBurgundy),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DeepBurgundy),
                ) {
                    Text(stringResource(R.string.add_reminder))
                }
            }
        }
    }
}

@Composable
private fun ErrorState(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.home_error),
            style = MaterialTheme.typography.bodyLarge,
            color = WarmCharcoal,
            textAlign = TextAlign.Center,
        )
        OutlinedButton(
            onClick = onRetry,
            shape = CircleShape,
            border = BorderStroke(1.dp, DeepBurgundy),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = DeepBurgundy),
        ) {
            Text(stringResource(R.string.action_retry))
        }
    }
}
