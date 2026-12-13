package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.analytics.DataSourceSummary
import com.example.data.model.AppPreferences
import com.example.services.ImportProgress
import com.example.services.ImportSummary
import com.example.services.SpotifySyncResult
import com.example.ui.components.ConfidencePill
import com.example.ui.components.DataConfidenceCard
import com.example.ui.components.DemoModeBanner
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.theme.CobaltPulse
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.SolarTangerine
import com.example.viewmodel.CloudSyncStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val syncTimestampFmt = DateTimeFormatter.ofPattern("MMM d, yyyy • HH:mm")

@Composable
fun SettingsScreen(
    userDisplayName: String,
    cloudSyncStatus: CloudSyncStatus,
    preferences: AppPreferences,
    realEventsCount: Int,
    activeSourceSummary: DataSourceSummary,
    isSyncing: Boolean,
    lastSyncResult: SpotifySyncResult?,
    importProgress: ImportProgress?,
    lastImportSummary: ImportSummary?,
    onBackupToCloud: () -> Unit,
    onSignOut: () -> Unit,
    onConnectSpotify: (clientId: String, redirectUri: String) -> Unit,
    onSaveSpotifyConfig: (clientId: String, redirectUri: String) -> Unit,
    onSyncSpotify: () -> Unit,
    onDisconnectSpotify: () -> Unit,
    onImportFiles: (List<Uri>) -> Unit,
    onExportJsonUri: (Uri) -> Unit,
    onExportCsvUri: (Uri) -> Unit,
    onToggleDemoMode: (Boolean) -> Unit,
    onThresholdChanged: (Int) -> Unit,
    onRemoveImportedData: () -> Unit,
    onClearAllData: () -> Unit,
    modifier: Modifier = Modifier
) {
    var clientIdInput by rememberSaveable(preferences.spotifyClientId) {
        mutableStateOf(preferences.spotifyClientId)
    }
    var redirectUriInput by rememberSaveable(preferences.spotifyRedirectUri) {
        mutableStateOf(preferences.spotifyRedirectUri)
    }
    var thresholdSeconds by remember(preferences.qualifiedPlayThresholdMs) {
        mutableFloatStateOf((preferences.qualifiedPlayThresholdMs / 1000L).toFloat())
    }
    var showFailedRecords by remember { mutableStateOf(false) }
    var showSetupGuide by remember { mutableStateOf(false) }
    var confirmRemoveImported by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onImportFiles(uris)
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportJsonUri(uri)
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) onExportCsvUri(uri)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("settings_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            EditorialSectionHeader(
                eyebrow = "CLOUD SYNC & DATA CONTROL",
                title = "Settings",
                accentColor = IndigoPrimary
            )
        }

        if (preferences.isDemoMode) {
            item { DemoModeBanner(onSwitchToReal = { onToggleDemoMode(false) }) }
        }

        // 0. Firebase Cloud Account & Sync
        item {
            SettingsCard(title = "Firebase Cloud Account") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudDone,
                            contentDescription = null,
                            tint = if (cloudSyncStatus.isConnected) LiveEmerald else IndigoPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = userDisplayName.ifBlank { "Google Account" },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    ConfidencePill(
                        text = when {
                            cloudSyncStatus.isSyncingToCloud -> "SYNCING"
                            cloudSyncStatus.isConnected -> "LIVE CLOUD"
                            else -> "CONNECTING"
                        },
                        color = if (cloudSyncStatus.isConnected) LiveEmerald else IndigoPrimary
                    )
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Your listening archive, profile settings, and live playback state automatically persist to Firebase Firestore (${cloudSyncStatus.cloudEventsCount} cloud records synced).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                cloudSyncStatus.errorMessage?.let { err ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = ErrorCoral
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onBackupToCloud,
                        enabled = !cloudSyncStatus.isSyncingToCloud,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_backup_firebase_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = IndigoPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (cloudSyncStatus.isSyncingToCloud) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (cloudSyncStatus.isSyncingToCloud) "Backing up..." else "Backup to Firebase")
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("settings_sign_out_button"),
                        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Sign out",
                            tint = ErrorCoral,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Sign Out", color = ErrorCoral)
                    }
                }
            }
        }

        // 1. Spotify OAuth 2.0 PKCE Connection & Sync
        item {
            SettingsCard(title = "Spotify Connection (OAuth 2.0 PKCE)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (preferences.isSpotifyConnected) {
                            "Connected: ${preferences.spotifyDisplayName.ifBlank { preferences.spotifyUserId.ifBlank { "Active" } }}"
                        } else {
                            "Not connected"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = if (preferences.isSpotifyConnected) ElectricMint else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ConfidencePill(
                        text = if (preferences.isSpotifyConnected) "CONNECTED" else "DISCONNECTED",
                        color = if (preferences.isSpotifyConnected) ElectricMint else SolarTangerine
                    )
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Uses Authorization Code with PKCE (S256). No client secret is ever stored. Scopes: profile, recently played, currently playing, and historical top tracks/artists. If already connected, tap Reconnect once to grant live playback & top-history access.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = clientIdInput,
                    onValueChange = { clientIdInput = it },
                    label = { Text("Spotify Client ID") },
                    placeholder = { Text("Paste your Client ID") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_client_id_input")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = redirectUriInput,
                    onValueChange = { redirectUriInput = it },
                    label = { Text("Redirect URI") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_redirect_uri_input")
                )
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onConnectSpotify(clientIdInput, redirectUriInput) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_connect_spotify_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricMint,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (preferences.isSpotifyConnected) "Reconnect" else "Connect Spotify")
                    }
                    OutlinedButton(
                        onClick = { onSaveSpotifyConfig(clientIdInput, redirectUriInput) },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Save")
                    }
                }

                if (preferences.isSpotifyConnected) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onSyncSpotify,
                            enabled = !isSyncing,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_sync_now_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricViolet,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onSecondary)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSyncing) "Syncing..." else "Sync Recently Played")
                        }
                        OutlinedButton(
                            onClick = onDisconnectSpotify,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_disconnect_spotify_button"),
                            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.LinkOff, contentDescription = "Disconnect Spotify", tint = ErrorCoral, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                val lastSyncStr = if (preferences.lastSyncedAtMs > 0L) {
                    Instant.ofEpochMilli(preferences.lastSyncedAtMs)
                        .atZone(ZoneId.systemDefault())
                        .format(syncTimestampFmt)
                } else {
                    "Never synced"
                }
                Text(
                    text = "Last synchronised: $lastSyncStr",
                    style = MaterialTheme.typography.labelMedium,
                    color = CobaltPulse
                )
                lastSyncResult?.let { res ->
                    Spacer(Modifier.height(4.dp))
                    Text(res.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Note: Spotify’s recently-played API returns at most 50 recent items and track length only (no exact ms listened). Import Extended Streaming History below for complete exact archives.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 2. Historical JSON Import
        item {
            SettingsCard(title = "Historical Listening Data Import") {
                Text(
                    text = "Import multiple Spotify Extended Streaming History JSON files (Streaming_History_Audio_*.json) or legacy StreamingHistory_music_*.json exports—no Spotify OAuth required. Deduplicates and upgrades overlapping API plays with exact ms_played.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { importPicker.launch(arrayOf("application/json", "*/*")) },
                    enabled = importProgress == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("settings_import_json_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricMint,
                        contentColor = MaterialTheme.colorScheme.background
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import Spotify JSON Files", style = MaterialTheme.typography.titleMedium)
                }

                if (importProgress != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "(${importProgress.currentFileIndex}/${importProgress.totalFiles}) ${importProgress.currentFileName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricMint
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = ElectricMint)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${importProgress.parsedRecords} tracks parsed • ${importProgress.failedRecords} errors",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (lastImportSummary != null) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Last Import Report", style = MaterialTheme.typography.titleSmall, color = ElectricMint)
                            Text(
                                "Files: ${lastImportSummary.filesProcessed} • Read: ${lastImportSummary.totalRecordsRead}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "Inserted: ${lastImportSummary.insertedCount} • Upgraded API→Exact: ${lastImportSummary.upgradedCount} • Duplicates skipped: ${lastImportSummary.duplicateCount}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (lastImportSummary.skippedNonMusicCount > 0) {
                                Text(
                                    "Skipped non-music (podcast/audiobook): ${lastImportSummary.skippedNonMusicCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (lastImportSummary.failedRecords.isNotEmpty()) {
                                TextButton(onClick = { showFailedRecords = !showFailedRecords }) {
                                    Text(
                                        "${lastImportSummary.failedRecords.size} failed records — ${if (showFailedRecords) "Hide" else "Inspect"}",
                                        color = SolarTangerine
                                    )
                                }
                                if (showFailedRecords) {
                                    lastImportSummary.failedRecords.take(15).forEach { fail ->
                                        Text(
                                            "• ${fail.fileName} #${fail.recordIndex}: ${fail.reason}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ErrorCoral
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Demo Mode & Analytics Rules
        item {
            SettingsCard(title = "Analytics Rules & Demo Mode") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Demo Mode (Sample Data)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Preview 14 months of charts and Wrapped stories. Completely isolated from your $realEventsCount real local records.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = preferences.isDemoMode,
                        onCheckedChange = onToggleDemoMode,
                        colors = SwitchDefaults.colors(checkedThumbColor = SolarTangerine, checkedTrackColor = SolarTangerine.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("settings_demo_mode_switch")
                    )
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Qualified Play Threshold", style = MaterialTheme.typography.titleSmall)
                    Text("${thresholdSeconds.roundToInt()}s", style = MaterialTheme.typography.labelLarge, color = ElectricMint)
                }
                Slider(
                    value = thresholdSeconds,
                    onValueChange = { thresholdSeconds = it },
                    onValueChangeFinished = { onThresholdChanged(thresholdSeconds.roundToInt()) },
                    valueRange = 10f..90f,
                    steps = 15,
                    colors = SliderDefaults.colors(thumbColor = ElectricMint, activeTrackColor = ElectricMint)
                )
                Text(
                    text = "REPLAY’s configurable classification rule (default 30s). May differ from Spotify’s internal stream-counting methodology.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 4. Exports (JSON & CSV)
        item {
            SettingsCard(title = "Export Your Data") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { exportJsonLauncher.launch("replay_listening_history.json") },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_export_json_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = { exportCsvLauncher.launch("replay_analytics_summary.csv") },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_export_csv_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export CSV")
                    }
                }
            }
        }

        // 5. Data Source Info & Setup Guide
        item {
            DataConfidenceCard(summary = activeSourceSummary)
        }

        item {
            SettingsCard(title = "Spotify Setup & Extended History Guide") {
                TextButton(
                    onClick = { showSetupGuide = !showSetupGuide },
                    modifier = Modifier.testTag("settings_toggle_setup_guide")
                ) {
                    Text(
                        if (showSetupGuide) "Hide Step-by-Step Guide" else "Show Step-by-Step Guide",
                        color = CobaltPulse
                    )
                }
                if (showSetupGuide) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("1. Create a Spotify Developer app at developer.spotify.com/dashboard.", style = MaterialTheme.typography.bodySmall)
                        Text("2. Under Redirect URIs, add: replay://callback and save.", style = MaterialTheme.typography.bodySmall)
                        Text("3. Copy the Client ID (never use Client Secret) into the Client ID field above and tap Connect Spotify.", style = MaterialTheme.typography.bodySmall)
                        Text("4. For your complete historical archive, visit spotify.com/account/privacy and request 'Extended streaming history'.", style = MaterialTheme.typography.bodySmall)
                        Text("5. Extract the ZIP and import all Streaming_History_Audio_*.json files using the Import button above.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // 6. Data Management & Danger Zone
        item {
            SettingsCard(title = "Cloud & Local Data Management") {
                Text(
                    text = "Stored real records: $realEventsCount local • ${cloudSyncStatus.cloudEventsCount} in Firebase Firestore. Your personal archive stays encrypted in your private Firebase account and cached locally for instant analytics.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { confirmRemoveImported = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_remove_imported_button"),
                        border = BorderStroke(1.dp, SolarTangerine.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Remove Imported", color = SolarTangerine)
                    }
                    OutlinedButton(
                        onClick = { confirmClearAll = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_clear_all_button"),
                        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, tint = ErrorCoral, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear All Data", color = ErrorCoral)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "REPLAY v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID}) • Firebase Firestore + Room SQLite",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (confirmRemoveImported) {
        AlertDialog(
            onDismissRequest = { confirmRemoveImported = false },
            title = { Text("Remove Imported History?") },
            text = { Text("Deletes all records imported from JSON files from both this device and Firebase Firestore. Spotify API synced plays remain intact.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemoveImported = false
                    onRemoveImportedData()
                }) {
                    Text("Remove", color = SolarTangerine)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveImported = false }) { Text("Cancel") }
            }
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Clear All Application Data?") },
            text = { Text("Permanently deletes all listening records from this device and Firebase Firestore, and disconnects Spotify. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearAll = false
                    onClearAllData()
                }) {
                    Text("Clear Everything", color = ErrorCoral)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
