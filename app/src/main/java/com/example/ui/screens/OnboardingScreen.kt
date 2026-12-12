package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppPreferences
import com.example.services.ImportProgress
import com.example.services.ImportSummary
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.SolarTangerine

@Composable
fun OnboardingScreen(
    preferences: AppPreferences,
    importProgress: ImportProgress?,
    importSummary: ImportSummary?,
    onConnectSpotify: (clientId: String, redirectUri: String) -> Unit,
    onImportFiles: (List<Uri>) -> Unit,
    onFinish: (enableDemoMode: Boolean) -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var clientId by rememberSaveable { mutableStateOf(preferences.spotifyClientId) }
    var redirectUri by rememberSaveable { mutableStateOf(preferences.spotifyRedirectUri) }

    val jsonPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onImportFiles(uris)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Step progress indicators
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(4) { idx ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(
                            if (idx <= step) ElectricMint else MaterialTheme.colorScheme.surfaceVariant
                        )
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "REPLAY  •  STEP ${step + 1}/4",
                style = MaterialTheme.typography.labelLarge,
                color = ElectricMint
            )
            if (step < 3) {
                TextButton(
                    onClick = { step = 3 },
                    modifier = Modifier.testTag("onboarding_skip_all")
                ) {
                    Text("Skip", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        AnimatedContent(
            targetState = step,
            modifier = Modifier.weight(1f),
            label = "onboarding_step"
        ) { currentStep ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (currentStep) {
                    0 -> WelcomeStep()
                    1 -> SpotifyConnectStep(
                        clientId = clientId,
                        onClientIdChange = { clientId = it },
                        redirectUri = redirectUri,
                        onRedirectUriChange = { redirectUri = it },
                        isConnected = preferences.isSpotifyConnected,
                        connectedName = preferences.spotifyDisplayName,
                        onConnect = { onConnectSpotify(clientId, redirectUri) }
                    )
                    2 -> ImportHistoryStep(
                        importProgress = importProgress,
                        importSummary = importSummary,
                        onPickFiles = { jsonPicker.launch(arrayOf("application/json", "*/*")) }
                    )
                    else -> ReadyStep(
                        isConnected = preferences.isSpotifyConnected,
                        importedCount = importSummary?.insertedCount ?: 0
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        when (step) {
            0 -> {
                Button(
                    onClick = { step = 1 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("onboarding_get_started"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricMint,
                        contentColor = MaterialTheme.colorScheme.background
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Get Started", style = MaterialTheme.typography.titleMedium)
                }
            }
            1 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { step = 2 },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("onboarding_skip_spotify"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Skip for Now")
                    }
                    Button(
                        onClick = { step = 2 },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("onboarding_continue_step2"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricMint,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Next Step")
                    }
                }
            }
            2 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { step = 3 },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("onboarding_skip_import"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Skip Import")
                    }
                    Button(
                        onClick = { step = 3 },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("onboarding_continue_step3"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricMint,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Continue")
                    }
                }
            }
            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onFinish(false) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("onboarding_enter_dashboard"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricMint,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Enter My Dashboard", style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedButton(
                        onClick = { onFinish(true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("onboarding_explore_demo"),
                        border = BorderStroke(1.dp, SolarTangerine.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Demo Mode",
                            tint = SolarTangerine,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Explore with Demo Data",
                            style = MaterialTheme.typography.titleMedium,
                            color = SolarTangerine
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(24.dp))
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_onboarding_hero_1797086522261),
            contentDescription = "REPLAY vinyl editorial hero artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, MaterialTheme.colorScheme.background.copy(alpha = 0.86f))
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp)
        ) {
            Text(
                text = "PERSONAL MUSIC JOURNAL",
                style = MaterialTheme.typography.labelLarge,
                color = ElectricMint
            )
            Text(
                text = "REPLAY",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
    }

    Text(
        text = "Your entire Spotify listening life—mapped with editorial precision.",
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground
    )
    Text(
        text = "Track monthly streaks, discover comeback tracks, audit exact vs. estimated durations, and generate shareable Monthly & Yearly Wrapped stories anytime.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "Private local storage",
                tint = ElectricMint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text("100% Private & Local-First", style = MaterialTheme.typography.titleMedium)
                Text(
                    "All listening history is stored solely in SQLite on this device. No external servers, no cloud tracking.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SpotifyConnectStep(
    clientId: String,
    onClientIdChange: (String) -> Unit,
    redirectUri: String,
    onRedirectUriChange: (String) -> Unit,
    isConnected: Boolean,
    connectedName: String,
    onConnect: () -> Unit
) {
    Text("Connect Spotify (Optional)", style = MaterialTheme.typography.displaySmall)
    Text(
        "REPLAY uses secure OAuth 2.0 PKCE without a client secret. Only profile and recently-played permissions are requested.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    if (isConnected) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ElectricMint.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, ElectricMint.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = "Connected", tint = ElectricMint)
                Spacer(Modifier.width(12.dp))
                Text("Connected as $connectedName", style = MaterialTheme.typography.titleMedium, color = ElectricMint)
            }
        }
    }

    OutlinedTextField(
        value = clientId,
        onValueChange = onClientIdChange,
        label = { Text("Spotify Client ID") },
        placeholder = { Text("Paste Client ID from Spotify Developer Dashboard") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_client_id_input")
    )

    OutlinedTextField(
        value = redirectUri,
        onValueChange = onRedirectUriChange,
        label = { Text("Redirect URI") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_redirect_uri_input")
    )

    Button(
        onClick = onConnect,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("onboarding_connect_spotify_button"),
        colors = ButtonDefaults.buttonColors(
            containerColor = ElectricViolet,
            contentColor = MaterialTheme.colorScheme.onSecondary
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Authorize with Spotify PKCE", style = MaterialTheme.typography.titleMedium)
    }

    Text(
        "Note: Spotify’s Recently Played endpoint caps at 50 recent tracks. You can skip this and import full Extended Streaming History JSON next.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun ImportHistoryStep(
    importProgress: ImportProgress?,
    importSummary: ImportSummary?,
    onPickFiles: () -> Unit
) {
    Text("Import Listening History", style = MaterialTheme.typography.displaySmall)
    Text(
        "Select one or multiple Spotify Extended Streaming History JSON files (e.g., Streaming_History_Audio_*.json) or legacy StreamingHistory_music_*.json exports. No Spotify login required.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Button(
        onClick = onPickFiles,
        enabled = importProgress == null,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("onboarding_import_json_button"),
        colors = ButtonDefaults.buttonColors(
            containerColor = ElectricMint,
            contentColor = MaterialTheme.colorScheme.background
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Select Spotify JSON Files", style = MaterialTheme.typography.titleMedium)
    }

    if (importProgress != null) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Importing (${importProgress.currentFileIndex}/${importProgress.totalFiles}): ${importProgress.currentFileName}",
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = ElectricMint
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "${importProgress.parsedRecords} tracks parsed • ${importProgress.failedRecords} skipped/errors",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (importSummary != null) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ElectricMint.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, ElectricMint.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Import Complete", style = MaterialTheme.typography.titleMedium, color = ElectricMint)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${importSummary.insertedCount} new plays stored • ${importSummary.duplicateCount} duplicates prevented • ${importSummary.failedRecords.size} failed records.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun ReadyStep(
    isConnected: Boolean,
    importedCount: Int
) {
    Text("You’re Ready to Spin", style = MaterialTheme.typography.displaySmall)
    Text(
        "Jump into your private dashboard now, or switch on Demo Mode to preview 14 months of charts, rankings, listening intelligence, and 12 Wrapped story slides before importing your own files.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("SETUP CHECKLIST", style = MaterialTheme.typography.labelLarge, color = ElectricMint)
            Text(
                text = if (isConnected) "✓ Spotify PKCE connected" else "• Spotify PKCE: You can connect anytime in Settings",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = if (importedCount > 0) "✓ $importedCount historical plays imported" else "• Historical JSON: Import anytime in Settings",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "• Demo Data: Strictly isolated and clearly badged when active",
                style = MaterialTheme.typography.bodyMedium,
                color = SolarTangerine
            )
        }
    }
}
