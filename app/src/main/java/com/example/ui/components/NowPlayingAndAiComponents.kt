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
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.analytics.TodayListeningStats
import com.example.services.CurrentlyPlayingState
import com.example.ui.screens.ReplayAuraOrb
import com.example.ui.theme.CharcoalInk
import com.example.ui.theme.CobaltPulse
import com.example.ui.theme.CobaltPulseDim
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.LavenderTint
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.LiveEmeraldTint
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.PeachDeep
import com.example.ui.theme.PeachTint
import com.example.ui.theme.PureSurface
import com.example.ui.theme.SoftHairline
import com.example.viewmodel.CloudSyncStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val todayTimeFmt = DateTimeFormatter.ofPattern("HH:mm")
private val todayDateFmt = DateTimeFormatter.ofPattern("EEE, MMM d")

/**
 * Reference-inspired Floating Hero Card (Iridescent Aura Orb + Live Track Status + Pill CTA)
 * paired with soft white rounded Quick-Tile Bento cards for Today's Live Listening.
 */
@Composable
fun NowPlayingAndTodaySection(
    currentlyPlaying: CurrentlyPlayingState?,
    isRefreshingNowPlaying: Boolean,
    isSpotifyConnected: Boolean,
    isDemoMode: Boolean,
    cloudSyncStatus: CloudSyncStatus,
    today: TodayListeningStats,
    onRefreshNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onSongClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Featured Hero Live Card (inspired by reference orb promo card)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("now_playing_card"),
            shape = RoundedCornerShape(28.dp),
            color = PureSurface,
            shadowElevation = 2.dp,
            border = BorderStroke(1.dp, SoftHairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Left visual: Iridescent Aura Orb or Album Art framed over Aura Glow
                    Box(contentAlignment = Alignment.Center) {
                        ReplayAuraOrb(
                            size = 86.dp,
                            showEyes = currentlyPlaying == null || currentlyPlaying.albumArtUrl.isNullOrBlank()
                        )
                        if (currentlyPlaying != null && !currentlyPlaying.albumArtUrl.isNullOrBlank()) {
                            AlbumArtThumb(
                                albumArtUrl = currentlyPlaying.albumArtUrl,
                                titleForMonogram = currentlyPlaying.trackName,
                                size = 66.dp,
                                cornerRadius = 20.dp
                            )
                        }
                    }

                    // Right details: Lavender pill badge, crisp Poppins title, outline pill CTA
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Top status pill
                        val isLive = currentlyPlaying?.isPlaying == true
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isLive) LiveEmeraldTint else LavenderTint
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (isLive) LiveEmerald else IndigoPrimary)
                                )
                                Text(
                                    text = when {
                                        currentlyPlaying?.isDemo == true -> "Live Preview • Demo"
                                        isLive -> "Playing Live"
                                        currentlyPlaying != null -> "Paused • Synced"
                                        isSpotifyConnected -> "Live Polling Active"
                                        else -> "Ready for Live Data"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isLive) LiveEmerald else IndigoPrimary
                                )
                            }
                        }

                        if (currentlyPlaying != null) {
                            Text(
                                text = currentlyPlaying.trackName,
                                style = MaterialTheme.typography.titleLarge,
                                color = CharcoalInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(currentlyPlaying.artistName)
                                    if (currentlyPlaying.albumName.isNotBlank()) {
                                        append(" • ")
                                        append(currentlyPlaying.albumName)
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = if (isSpotifyConnected) "Listening for Spotify" else "Connect Spotify Live",
                                style = MaterialTheme.typography.titleLarge,
                                color = CharcoalInk
                            )
                            Text(
                                text = if (isSpotifyConnected) {
                                    "Auto-refreshes every 15s and saves to Firebase."
                                } else {
                                    "Stream live Now Playing & save every play in Firebase."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate,
                                maxLines = 2
                            )
                        }

                        // Compact pill action button (reference outline pill style)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (isSpotifyConnected && !isDemoMode) onRefreshNowPlaying()
                                    else onOpenSettings()
                                },
                                enabled = !isRefreshingNowPlaying,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.55f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = IndigoPrimary),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    horizontal = 14.dp,
                                    vertical = 0.dp
                                ),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("refresh_now_playing_button")
                            ) {
                                if (isRefreshingNowPlaying) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = IndigoPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isSpotifyConnected) Icons.Default.Refresh else Icons.Default.GraphicEq,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (isSpotifyConnected && !isDemoMode) "Refresh Live" else "Connect",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }

                            if (cloudSyncStatus.isConnected) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CloudDone,
                                        contentDescription = "Firebase synced",
                                        tint = IndigoPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${cloudSyncStatus.cloudEventsCount} in cloud",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedSlate
                                    )
                                }
                            }
                        }
                    }
                }

                // Live 1-second advancing progress bar
                if (currentlyPlaying != null && currentlyPlaying.durationMs > 0L) {
                    val progress = (currentlyPlaying.progressMs.toFloat() / currentlyPlaying.durationMs.toFloat())
                        .coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = IndigoPrimary,
                            trackColor = LavenderTint
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatMsShort(currentlyPlaying.progressMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = IndigoPrimary
                            )
                            Text(
                                text = formatMsShort(currentlyPlaying.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSlate
                            )
                        }
                    }
                }
            }
        }

        // 2. Reference-style Quick Bento Tiles for Today's Live Listening
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Today • ${today.date.format(todayDateFmt)}",
                style = MaterialTheme.typography.titleMedium,
                color = CharcoalInk
            )
            ConfidencePill(
                text = if (today.playCount > 0) today.duration.confidenceBadge else "QUIET",
                color = IndigoPrimary
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("today_listening_card"),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ReferenceQuickTile(
                icon = Icons.Default.PlayArrow,
                iconBg = LavenderTint,
                iconTint = IndigoPrimary,
                value = "${today.playCount}",
                label = "Today Plays",
                modifier = Modifier.weight(1f)
            )
            ReferenceQuickTile(
                icon = Icons.Default.Schedule,
                iconBg = PeachTint,
                iconTint = PeachDeep,
                value = "${today.duration.totalMinutes.roundToInt()}m",
                label = "Minutes",
                modifier = Modifier.weight(1f)
            )
            ReferenceQuickTile(
                icon = Icons.Default.Person,
                iconBg = CobaltPulseDim,
                iconTint = CobaltPulse,
                value = "${today.uniqueArtists}",
                label = "Artists",
                modifier = Modifier.weight(1f)
            )
        }

        // Horizontal strip of Today's Spins (clean floating white pills)
        if (today.recentTodayEvents.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                today.recentTodayEvents.take(6).forEach { ev ->
                    val tStr = Instant.ofEpochMilli(ev.playedAtEpochMs)
                        .atZone(ZoneId.systemDefault())
                        .toLocalTime()
                        .format(todayTimeFmt)
                    Surface(
                        modifier = Modifier
                            .width(178.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onSongClick(ev.trackKey) },
                        shape = RoundedCornerShape(20.dp),
                        color = PureSurface,
                        border = BorderStroke(1.dp, SoftHairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(LavenderTint),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Album,
                                    contentDescription = null,
                                    tint = IndigoPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ev.trackName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CharcoalInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$tStr • ${ev.artistName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlate,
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

@Composable
private fun ReferenceQuickTile(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = PureSurface,
        border = BorderStroke(1.dp, SoftHairline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall,
                    color = CharcoalInk
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
