package com.notifyme.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.notifyme.app.R
import com.notifyme.app.domain.model.MAX_DISPLAY_NAME_LENGTH

@Composable
fun ProfileScreen(
    uiState: SettingsUiState,
    onSave: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uiState.isLoading) {
        LoadingBox(modifier)
        return
    }

    val savedName = uiState.settings.displayName
    // Re-initialised whenever the saved name changes (e.g. after saving, which trims it).
    var draft by rememberSaveable(savedName) { mutableStateOf(savedName) }
    val focusManager = LocalFocusManager.current
    val trimmed = draft.trim()
    val canSave = trimmed != savedName

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.profile_local_note),
            style = MaterialTheme.typography.bodyMedium,
        )

        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it.take(MAX_DISPLAY_NAME_LENGTH) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.profile_name_label)) },
            supportingText = { Text(stringResource(R.string.profile_name_supporting)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { if (canSave) save(onSave, draft, focusManager) },
            ),
        )

        Button(
            onClick = { save(onSave, draft, focusManager) },
            enabled = canSave,
        ) {
            Text(stringResource(R.string.profile_save))
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.profile_preview_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (trimmed.isEmpty()) {
                        stringResource(R.string.profile_preview_empty)
                    } else {
                        stringResource(R.string.profile_preview_greeting, trimmed)
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
                if (!uiState.settings.personalizedMessages) {
                    Text(
                        text = stringResource(R.string.profile_personalization_off_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun save(onSave: (String) -> Unit, draft: String, focusManager: FocusManager) {
    onSave(draft)
    focusManager.clearFocus()
}
