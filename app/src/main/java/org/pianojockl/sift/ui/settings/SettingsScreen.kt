@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package org.pianojockl.sift.ui.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.pianojockl.sift.BuildConfig
import org.pianojockl.sift.R
import org.pianojockl.sift.data.settings.AppAccent
import org.pianojockl.sift.data.settings.AppThemeMode
import org.pianojockl.sift.data.vpn.RethinkAction
import org.pianojockl.sift.data.vpn.RethinkVpn
import org.pianojockl.sift.data.vpn.messageRes
import org.pianojockl.sift.ui.formatDate
import org.pianojockl.sift.ui.theme.Catppuccin
import org.pianojockl.sift.ui.theme.SiftTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    accent: AppAccent,
    onBack: () -> Unit,
    onThemeMode: (AppThemeMode) -> Unit,
    onAccent: (AppAccent) -> Unit,
    onOpenStorage: () -> Unit,
    onOpenArchive: () -> Unit,
    rethinkEnabled: Boolean,
    rethinkWgIds: String,
    rethinkActive: Boolean,
    onRethinkEnabled: (Boolean) -> Unit,
    onRethinkWgIds: (String) -> Unit,
    onRethinkActiveChange: (Boolean) -> Unit,
    onExportBackup: (Uri, String?) -> Unit,
    onPreviewImport: (Uri) -> Unit,
    importPreview: ImportPreview?,
    onConfirmImport: (String?) -> Unit,
    onDismissImport: () -> Unit,
    backupMessage: Int?,
    onBackupMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val sendRethink: (String, RethinkAction) -> Unit = { action, success ->
        val result = RethinkVpn.sendAction(context, action, rethinkWgIds, success)
        Toast.makeText(context, result.messageRes(), Toast.LENGTH_SHORT).show()
        if (result == success) {
            onRethinkActiveChange(
                success == RethinkAction.STARTED || success == RethinkAction.RESUMED,
            )
        }
    }
    var exportDialog by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf("") }
    var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }
    var importPassphrase by remember(importPreview?.uri) { mutableStateOf("") }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) onExportBackup(uri, pendingExportPassphrase)
        pendingExportPassphrase = null
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onPreviewImport(uri) }
    LaunchedEffect(backupMessage) {
        backupMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            onBackupMessageShown()
        }
    }

    if (exportDialog) {
        AlertDialog(
            onDismissRequest = { exportDialog = false },
            title = { Text(stringResource(R.string.backup_export_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.backup_export_dialog_text))
                    OutlinedTextField(
                        value = exportPassphrase,
                        onValueChange = { exportPassphrase = it },
                        label = { Text(stringResource(R.string.backup_passphrase_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(R.string.backup_passphrase_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val passphrase = exportPassphrase.trim().ifEmpty { null }
                        pendingExportPassphrase = passphrase
                        exportDialog = false
                        exportPassphrase = ""
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        exportLauncher.launch("sift-backup-$stamp.json")
                    },
                ) {
                    Text(stringResource(R.string.backup_export_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { exportDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    importPreview?.let { preview ->
        val info = preview.info
        AlertDialog(
            onDismissRequest = onDismissImport,
            title = { Text(stringResource(R.string.settings_backup_restore_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            R.string.backup_restore_summary,
                            info.version,
                            formatDate(info.exportedAt).ifBlank { "—" },
                            info.profiles,
                            info.ratings,
                            info.covers,
                        ),
                    )
                    Text(
                        text = stringResource(R.string.settings_backup_restore_text),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (info.hasEncryptedPasswords) {
                        Text(stringResource(R.string.backup_passphrase_required))
                        OutlinedTextField(
                            value = importPassphrase,
                            onValueChange = { importPassphrase = it },
                            label = { Text(stringResource(R.string.backup_passphrase_input_label)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onConfirmImport(importPassphrase.ifBlank { null })
                        importPassphrase = ""
                    },
                    enabled = !info.hasEncryptedPasswords || importPassphrase.isNotEmpty(),
                ) {
                    Text(stringResource(R.string.action_restore))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissImport) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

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
                        Icon(Icons.Default.Storage, contentDescription = null)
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

            item(key = "rethink") {
                Spacer(Modifier.height(8.dp))
                SectionHeader(stringResource(R.string.rethink_section))
                ListItem(
                    leadingContent = { Icon(Icons.Default.Lock, contentDescription = null) },
                    supportingContent = { Text(stringResource(R.string.rethink_enabled_desc)) },
                    trailingContent = {
                        Switch(
                            checked = rethinkEnabled,
                            onCheckedChange = onRethinkEnabled,
                        )
                    },
                    modifier = Modifier.clickable { onRethinkEnabled(!rethinkEnabled) },
                ) {
                    Text(stringResource(R.string.rethink_enabled))
                }
                OutlinedTextField(
                    value = rethinkWgIds,
                    onValueChange = onRethinkWgIds,
                    label = { Text(stringResource(R.string.rethink_ids)) },
                    placeholder = { Text(stringResource(R.string.rethink_ids_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
                Text(
                    text = stringResource(R.string.rethink_instructions),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                Text(
                    text = stringResource(
                        R.string.rethink_state,
                        stringResource(
                            if (rethinkActive) R.string.rethink_state_active else R.string.rethink_state_inactive,
                        ),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp),
                ) {
                    TextButton(
                        onClick = { sendRethink(RethinkVpn.ACTION_WG_START, RethinkAction.STARTED) },
                    ) {
                        Text(stringResource(R.string.rethink_start))
                    }
                    TextButton(
                        onClick = { sendRethink(RethinkVpn.ACTION_WG_STOP, RethinkAction.STOPPED) },
                    ) {
                        Text(stringResource(R.string.rethink_stop))
                    }
                    TextButton(
                        onClick = { sendRethink(RethinkVpn.ACTION_WG_PAUSE, RethinkAction.PAUSED) },
                    ) {
                        Text(stringResource(R.string.rethink_pause))
                    }
                    TextButton(
                        onClick = { sendRethink(RethinkVpn.ACTION_WG_RESUME, RethinkAction.RESUMED) },
                    ) {
                        Text(stringResource(R.string.rethink_resume))
                    }
                }
                OutlinedButton(
                    onClick = {
                        if (!RethinkVpn.open(context)) {
                            Toast.makeText(
                                context,
                                R.string.rethink_not_installed,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Text(stringResource(R.string.rethink_open))
                }
            }

            item(key = "backup") {
                Spacer(Modifier.height(8.dp))
                SectionHeader(stringResource(R.string.settings_backup))
                ListItem(
                    leadingContent = { Icon(Icons.Default.Upload, contentDescription = null) },
                    supportingContent = { Text(stringResource(R.string.settings_backup_export_desc)) },
                    modifier = Modifier.clickable {
                        exportPassphrase = ""
                        exportDialog = true
                    },
                ) {
                    Text(stringResource(R.string.settings_backup_export))
                }
                ListItem(
                    leadingContent = { Icon(Icons.Default.Download, contentDescription = null) },
                    supportingContent = { Text(stringResource(R.string.settings_backup_import_desc)) },
                    modifier = Modifier.clickable {
                        importLauncher.launch(arrayOf("application/json", "*/*"))
                    },
                ) {
                    Text(stringResource(R.string.settings_backup_import))
                }
                Text(
                    text = stringResource(R.string.settings_backup_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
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
            rethinkEnabled = false,
            rethinkWgIds = "",
            rethinkActive = false,
            onRethinkEnabled = {},
            onRethinkWgIds = {},
            onRethinkActiveChange = {},
            onExportBackup = { _, _ -> },
            onPreviewImport = {},
            importPreview = null,
            onConfirmImport = {},
            onDismissImport = {},
            backupMessage = null,
            onBackupMessageShown = {},
        )
    }
}
