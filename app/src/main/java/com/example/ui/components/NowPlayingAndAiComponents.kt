package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.analytics.TodayListeningStats
import com.example.services.AiInsightMode
import com.example.services.CurrentlyPlayingState
import com.example.services.OpenRouterAiService
import com.example.ui.theme.CobaltPulse
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.SolarTangerine
import com.example.viewmodel.AiInsightUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val todayTimeFmt = DateTimeFormatter.ofPattern("HH:mm")
private val todayDateFmt = DateTimeFormatter.ofPattern("EEE, MMM d")

@Composable
fun NowPlayingAndTodaySection(
    currentlyPlaying: CurrentlyPlayingState?,
    isRefreshingNowPlaying: Boolean,
    isSpotifyConnected: Boolean,
    isDemoMode: Boolean,
    today: TodayListeningStats,
    onRefreshNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onSongClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Now Playing Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("now_playing_card"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (currentlyPlaying?.isPlaying == true) ElectricMint.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outline
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                ElectricMint.copy(alpha = if (currentlyPlaying?.isPlaying == true) 0.14f else 0.05f),
                                ElectricViolet.copy(alpha = 0.08f),
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    )
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = "Now playing",
                                tint = if (currentlyPlaying?.isPlaying == true) ElectricMint else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    currentlyPlaying?.isDemo == true -> "NOW PLAYING • DEMO"
                                    currentlyPlaying?.isPlaying == true -> "NOW PLAYING LIVE"
                                    currentlyPlaying != null -> "PAUSED ON SPOTIFY"
                                    else -> "CURRENTLY PLAYING"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (currentlyPlaying?.isPlaying == true) ElectricMint else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSpotifyConnected && !isDemoMode) {
                            IconButton(
                                onClick = onRefreshNowPlaying,
                                enabled = !isRefreshingNowPlaying,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("refresh_now_playing_button")
                            ) {
                                if (isRefreshingNowPlaying) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = ElectricMint
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Refresh currently playing",
                                        tint = ElectricMint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (currentlyPlaying != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArtThumb(
                                albumArtUrl = currentlyPlaying.albumArtUrl,
                                titleForMonogram = currentlyPlaying.trackName,
                                size = 58.dp,
                                cornerRadius = 14.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentlyPlaying.trackName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = currentlyPlaying.artistName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ElectricMint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (currentlyPlaying.albumName.isNotBlank()) {
                                    Text(
                                        text = currentlyPlaying.albumName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (currentlyPlaying.durationMs > 0L) {
                            val progress = (currentlyPlaying.progressMs.toFloat() / currentlyPlaying.durationMs.toFloat())
                                .coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(CircleShape),
                                    color = ElectricMint,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = formatMsShort(currentlyPlaying.progressMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatMsShort(currentlyPlaying.durationMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else if (isSpotifyConnected) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Headphones,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Nothing playing on Spotify right now. Tap refresh once playback starts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenSettings),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Connect Spotify in Settings to see live Now Playing track status.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            ConfidencePill(text = "CONNECT", color = ElectricMint)
                        }
                    }
                }
            }
        }

        // 2. Today's Listening Section
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("today_listening_card"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Today,
                            contentDescription = "Today listening",
                            tint = CobaltPulse,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "TODAY • ${today.date.format(todayDateFmt).uppercase()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = CobaltPulse
                        )
                    }
                    ConfidencePill(
                        text = if (today.playCount > 0) today.duration.confidenceBadge else "QUIET",
                        color = CobaltPulse
                    )
                }

                if (today.playCount == 0) {
                    Text(
                        text = "No spins logged for today yet. Sync Spotify after listening or explore Demo Mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TodayMiniMetric(
                            label = "PLAYS",
                            value = "${today.playCount}",
                            accent = ElectricMint,
                            modifier = Modifier.weight(1f)
                        )
                        TodayMiniMetric(
                            label = "MINUTES",
                            value = "${today.duration.totalMinutes.roundToInt()}m",
                            accent = CobaltPulse,
                            modifier = Modifier.weight(1f)
                        )
                        TodayMiniMetric(
                            label = "ARTISTS",
                            value = "${today.uniqueArtists}",
                            accent = ElectricViolet,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Horizontal recent spins strip for Today
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        today.recentTodayEvents.take(6).forEach { ev ->
                            val tStr = Instant.ofEpochMilli(ev.playedAtEpochMs)
                                .atZone(ZoneId.systemDefault())
                                .toLocalTime()
                                .format(todayTimeFmt)
                            Surface(
                                modifier = Modifier
                                    .width(166.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSongClick(ev.trackKey) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = tStr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricMint
                                    )
                                    Text(
                                        text = ev.trackName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = ev.artistName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayMiniMetric(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge, color = accent)
    }
}

@Composable
fun OpenRouterAiInsightsCard(
    state: AiInsightUiState,
    onGeneratePreset: (AiInsightMode) -> Unit,
    onAskCustomQuestion: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var questionText by rememberSaveable { mutableStateOf("") }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("openrouter_ai_insights_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            ElectricViolet.copy(alpha = 0.14f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "AI Music Analyst",
                        tint = ElectricViolet,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "AI MUSIC CRITIC",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricViolet
                        )
                        Text(
                            text = "OpenRouter • ${OpenRouterAiService.MODEL_ID}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                ConfidencePill(
                    text = if (state.isConfigured) "READY" else "KEY NEEDED",
                    color = if (state.isConfigured) ElectricMint else SolarTangerine
                )
            }

            // One-tap preset modes
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiInsightMode.entries.forEach { mode ->
                    val selected = state.activeMode == mode && state.response != null
                    FilterChip(
                        selected = selected,
                        onClick = { onGeneratePreset(mode) },
                        enabled = !state.isLoading,
                        label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricViolet,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier.testTag("ai_preset_${mode.name.lowercase()}")
                    )
                }
            }

            // Custom question box
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = questionText,
                    onValueChange = { questionText = it },
                    placeholder = { Text("Ask GPT-5 Nano about your listening habits...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_custom_question_input")
                )
                Button(
                    onClick = {
                        if (questionText.isNotBlank()) {
                            val q = questionText
                            questionText = ""
                            onAskCustomQuestion(q)
                        } else {
                            onGeneratePreset(AiInsightMode.LINER_NOTES)
                        }
                    },
                    enabled = !state.isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricViolet,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("ai_send_button")
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSecondary
                        )
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Generate AI insight", modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (!state.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ErrorCoral.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorCoral,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (state.response != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.response.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = ElectricMint,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = state.response.modelUsed.substringAfterLast("/"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = state.response.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
