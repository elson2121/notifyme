package com.notifyme.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.notifyme.app.R

/**
 * Shows developer details. The values come from res/values/developer_info.xml, which currently
 * holds clearly marked placeholders. Edit that single file to fill them in.
 */
@Composable
fun AboutDeveloperScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Shown only while developer_info.xml still contains placeholder values.
        val values = listOf(
            R.string.dev_name,
            R.string.dev_bio,
            R.string.dev_services,
            R.string.dev_phone,
            R.string.dev_email,
            R.string.dev_website,
        ).map { stringResource(it) }
        if (values.any { it.trim().startsWith("[") }) {
            Text(
                text = stringResource(R.string.about_developer_placeholder_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DeveloperField(R.string.dev_label_name, R.string.dev_name)
        DeveloperField(R.string.dev_label_bio, R.string.dev_bio)
        DeveloperField(R.string.dev_label_services, R.string.dev_services)
        DeveloperField(R.string.dev_label_phone, R.string.dev_phone)
        DeveloperField(R.string.dev_label_email, R.string.dev_email)
        DeveloperField(R.string.dev_label_website, R.string.dev_website)
    }
}

@Composable
private fun DeveloperField(@StringRes labelRes: Int, @StringRes valueRes: Int) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(valueRes),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
