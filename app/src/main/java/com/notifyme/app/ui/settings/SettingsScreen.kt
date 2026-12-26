package com.notifyme.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.notifyme.app.R
import com.notifyme.app.domain.model.AppLanguage
import com.notifyme.app.domain.model.MessageTone
import com.notifyme.app.ui.theme.DeepBurgundy
import com.notifyme.app.ui.theme.MutedWarmTaupe
import com.notifyme.app.ui.theme.SoftBlushBurgundy
import com.notifyme.app.ui.theme.SoftPaperWhite
import com.notifyme.app.ui.theme.WarmCharcoal
import com.notifyme.app.ui.theme.WarmIvory
import com.notifyme.app.ui.theme.WarmLinen
import com.notifyme.app.ui.theme.WarmSand

private val EditorialCardShape = RoundedCornerShape(18.dp)

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onEditProfile: () -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onPersonalizedChanged: (Boolean) -> Unit,
    onToneSelected: (MessageTone) -> Unit,
    onHideDetailsChanged: (Boolean) -> Unit,
    onAboutDeveloper: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uiState.isLoading) {
        LoadingBox(modifier)
        return
    }
    val settings = uiState.settings
    val displayName = settings.displayName.trim()
    val initial = displayName.firstOrNull()?.uppercase() ?: "N"

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.nav_settings),
            style = MaterialTheme.typography.headlineLarge,
            color = DeepBurgundy,
            modifier = Modifier
                .padding(bottom = 4.dp)
                .semantics { heading() },
        )

        // Profile card
        EditorialCard {
            SectionTitle(R.string.settings_section_profile)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(SoftBlushBurgundy),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = DeepBurgundy,
                    )
                }
                Text(
                    text = displayName.ifBlank { stringResource(R.string.settings_profile_no_name) },
                    style = MaterialTheme.typography.titleMedium,
                    color = WarmCharcoal,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = onEditProfile,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, WarmSand),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DeepBurgundy),
                ) {
                    Text(stringResource(R.string.settings_edit_profile))
                }
            }
        }

        // Language card
        EditorialCard {
            SectionTitle(R.string.settings_section_language)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            ) {
                AppLanguage.entries.forEachIndexed { index, option ->
                    if (index > 0) EditorialDivider()
                    RadioRow(
                        label = stringResource(option.labelRes()),
                        selected = uiState.language == option,
                        onClick = { onLanguageSelected(option) },
                    )
                }
            }
        }

        // Messages card
        EditorialCard {
            SectionTitle(R.string.settings_section_messages)
            SwitchRow(
                title = stringResource(R.string.settings_personalized_title),
                description = stringResource(R.string.settings_personalized_desc),
                checked = settings.personalizedMessages,
                onCheckedChange = onPersonalizedChanged,
            )
            EditorialDivider()
            Text(
                text = stringResource(R.string.settings_tone_title),
                style = MaterialTheme.typography.titleSmall,
                color = MutedWarmTaupe,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
            MessageTone.entries.forEachIndexed { index, option ->
                if (index > 0) EditorialDivider()
                RadioRow(
                    label = stringResource(option.labelRes()),
                    selected = settings.tone == option,
                    onClick = { onToneSelected(option) },
                )
            }
        }

        // Privacy card
        EditorialCard {
            SectionTitle(R.string.settings_section_privacy)
            SwitchRow(
                title = stringResource(R.string.settings_hide_details_title),
                description = stringResource(R.string.settings_hide_details_desc),
                checked = settings.hideDetailsOnLockScreen,
                onCheckedChange = onHideDetailsChanged,
            )
        }

        // Notification health card
        EditorialCard {
            ReminderHealthSection()
        }

        // About card
        EditorialCard {
            SectionTitle(R.string.settings_section_about)
            Text(
                text = stringResource(R.string.about_app_body),
                style = MaterialTheme.typography.bodyMedium,
                color = WarmCharcoal,
                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
            )
            OutlinedButton(
                onClick = onAboutDeveloper,
                shape = CircleShape,
                border = BorderStroke(1.dp, WarmSand),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DeepBurgundy),
            ) {
                Text(stringResource(R.string.about_developer_button))
            }
        }
    }
}

@Composable
private fun EditorialCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = EditorialCardShape,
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
                .padding(16.dp),
            content = content,
        )
    }
}

@Composable
private fun EditorialDivider() {
    HorizontalDivider(thickness = 1.dp, color = WarmSand)
}

@Composable
internal fun LoadingBox(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.loading)
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.semantics { contentDescription = description },
            color = DeepBurgundy,
        )
    }
}

@Composable
internal fun SectionTitle(@StringRes textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.titleLarge,
        color = DeepBurgundy,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = WarmCharcoal)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = WarmIvory,
                checkedTrackColor = DeepBurgundy,
                uncheckedThumbColor = MutedWarmTaupe,
                uncheckedTrackColor = WarmLinen,
                uncheckedBorderColor = WarmSand,
            ),
        )
    }
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = DeepBurgundy,
                unselectedColor = MutedWarmTaupe,
            ),
        )
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = WarmCharcoal)
    }
}

@StringRes
private fun AppLanguage.labelRes(): Int = when (this) {
    AppLanguage.SYSTEM -> R.string.language_system
    AppLanguage.ENGLISH -> R.string.language_english
    AppLanguage.AMHARIC -> R.string.language_amharic
}

@StringRes
private fun MessageTone.labelRes(): Int = when (this) {
    MessageTone.FRIENDLY -> R.string.tone_friendly
    MessageTone.CALM -> R.string.tone_calm
    MessageTone.PROFESSIONAL -> R.string.tone_professional
    MessageTone.LIGHTLY_PLAYFUL -> R.string.tone_lightly_playful
    MessageTone.OFF -> R.string.tone_off
}
