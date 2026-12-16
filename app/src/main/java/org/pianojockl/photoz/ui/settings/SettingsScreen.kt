@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package org.pianojockl.photoz.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.pianojockl.photoz.BuildConfig
import org.pianojockl.photoz.R
import org.pianojockl.photoz.data.settings.AppAccent
import org.pianojockl.photoz.data.settings.AppThemeMode
import org.pianojockl.photoz.ui.theme.Catppuccin
import org.pianojockl.photoz.ui.theme.SiftTheme

@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    accent: AppAccent,
    onBack: () -> Unit,
    onThemeMode: (AppThemeMode) -> Unit,
    onAccent: (AppAccent) -> Unit,
    onOpenStorage: () -> Unit,
    onOpenArchive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item(key = "appearance") { SectionHeader(stringResource(R.string.settings_appearance)) }
            item(key = "theme") {
                Text(
                    text = stringResource(R.string.settings_theme_mode),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                )
            }
            items(AppThemeMode.entries.size, key = { "mode:${AppThemeMode.entries[it]}" }) { index ->
                val mode = AppThemeMode.entries[index]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onThemeMode(mode) }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = mode == themeMode, onClick = { onThemeMode(mode) })
                    Text(stringResource(mode.labelRes()))
                }
            }
            item(key = "accent") {
                Text(
                    text = stringResource(R.string.settings_accent),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppAccent.entries.forEach { option ->
                        FilterChip(
                            selected = option == accent,
                            onClick = { onAccent(option) },
                            label = { Text(stringResource(option.labelRes())) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Catppuccin.mocha.accent(option)),
                                )
                            },
                        )
                    }
                }
            }

            item(key = "storage") {
                Spacer(Modifier.height(8.dp))
                SectionHeader(stringResource(R.string.storage_title))
                ListItem(
                    leadingContent = {
                        Icon(Icons.Default.Download, contentDescription = null)
                    },
                    supportingContent = {
                        Text(stringResource(R.string.settings_storage_desc))
                    },
                    modifier = Modifier.clickable(onClick = onOpenStorage),
                ) {
                    Text(stringResource(R.string.settings_storage))
                }
                ListItem(
                    leadingContent = {
                        Icon(Icons.Default.Archive, contentDescription = null)
                    },
                    supportingContent = {
                        Text(stringResource(R.string.settings_archived_desc))
                    },
                    modifier = Modifier.clickable(onClick = onOpenArchive),
                ) {
                    Text(stringResource(R.string.settings_archived))
                }
            }

            item(key = "about") {
                Spacer(Modifier.height(8.dp))
                SectionHeader(stringResource(R.string.settings_about))
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.settings_about_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Column {
        HorizontalDivider()
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        )
    }
}

private fun AppThemeMode.labelRes(): Int = when (this) {
    AppThemeMode.SYSTEM -> R.string.theme_system
    AppThemeMode.LATTE -> R.string.theme_latte
    AppThemeMode.MOCHA -> R.string.theme_mocha
    AppThemeMode.MACCHIATO -> R.string.theme_macchiato
    AppThemeMode.FRAPPE -> R.string.theme_frappe
}

private fun AppAccent.labelRes(): Int = when (this) {
    AppAccent.MAUVE -> R.string.accent_mauve
    AppAccent.TEAL -> R.string.accent_teal
    AppAccent.SKY -> R.string.accent_sky
    AppAccent.GREEN -> R.string.accent_green
    AppAccent.PEACH -> R.string.accent_peach
    AppAccent.PINK -> R.string.accent_pink
    AppAccent.LAVENDER -> R.string.accent_lavender
    AppAccent.ROSEWATER -> R.string.accent_rosewater
    AppAccent.FLAMINGO -> R.string.accent_flamingo
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    SiftTheme {
        SettingsScreen(
            themeMode = AppThemeMode.SYSTEM,
            accent = AppAccent.MAUVE,
            onBack = {},
            onThemeMode = {},
            onAccent = {},
            onOpenStorage = {},
            onOpenArchive = {},
        )
    }
}
