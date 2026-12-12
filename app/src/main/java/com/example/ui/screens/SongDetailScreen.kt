package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.analytics.SongDetailStats
import com.example.data.model.EventSource
import com.example.ui.components.AlbumArtThumb
import com.example.ui.components.ConfidencePill
import com.example.ui.components.EditorialKpiCard
import com.example.ui.components.MiniBarTrendChart
import com.example.ui.components.formatDurationHuman
import com.example.ui.components.formatMsShort
import com.example.ui.theme.CobaltPulse
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.SolarTangerine
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val fullTimestampFmt = DateTimeFormatter.ofPattern("MMM d, yyyy • HH:mm")
private val dateOnlyFmt = DateTimeFormatter.ofPattern("MMM d, yyyy")
private val ymShortFmt = DateTimeFormatter.ofPattern("MMM yy")

@Composable
fun SongDetailScreen(
    detail: SongDetailStats?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("song_detail_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("song_detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Navigate back",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = "SONG ARCHIVE",
                style = MaterialTheme.typography.labelLarge,
                color = ElectricMint
            )
        }

        if (detail == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Song record not found.", style = MaterialTheme.typography.titleMedium)
            }
            return
        }

        val zone = ZoneId.systemDefault()
        val firstStr = Instant.ofEpochMilli(detail.firstPlayedMs).atZone(zone).format(dateOnlyFmt)
        val lastStr = Instant.ofEpochMilli(detail.lastPlayedMs).atZone(zone).format(dateOnlyFmt)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ElectricMint.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AlbumArtThumb(
                            albumArtUrl = detail.albumArtUrl,
                            titleForMonogram = detail.trackName,
                            size = 82.dp,
                            cornerRadius = 18.dp
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(detail.trackName, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                detail.artistName,
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricMint
                            )
                            if (detail.albumName.isNotBlank()) {
                                Text(
                                    detail.albumName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            ConfidencePill(text = detail.duration.confidenceBadge, color = CobaltPulse)
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorialKpiCard(
                            label = "Total Plays",
                            value = "${detail.totalPlayEvents}",
                            subtitle = "${detail.qualifiedPlays} qualified",
                            accentColor = ElectricMint,
                            modifier = Modifier.weight(1f)
                        )
                        EditorialKpiCard(
                            label = "Total Duration",
                            value = formatDurationHuman(detail.duration),
                            subtitle = detail.duration.confidenceBadge,
                            accentColor = ElectricViolet,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorialKpiCard(
                            label = "First Listened",
                            value = firstStr,
                            accentColor = CobaltPulse,
                            modifier = Modifier.weight(1f)
                        )
                        EditorialKpiCard(
                            label = "Last Listened",
                            value = lastStr,
                            accentColor = SolarTangerine,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (detail.monthlyBreakdown.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Monthly Play Cadence", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(10.dp))
                            MiniBarTrendChart(
                                values = detail.monthlyBreakdown.map {
                                    it.yearMonth.format(ymShortFmt) to it.playCount.toDouble()
                                },
                                accent = ElectricMint
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "COMPLETE PLAY LOG (${detail.playsChronologicalDesc.size} EVENTS)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items(detail.playsChronologicalDesc, key = { it.dedupeKey }) { play ->
                val ts = Instant.ofEpochMilli(play.playedAtEpochMs).atZone(zone).format(fullTimestampFmt)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ts, style = MaterialTheme.typography.titleSmall)
                            val meta = buildString {
                                append(if (play.source == EventSource.IMPORTED_HISTORY) "Imported Archive" else "Spotify API")
                                if (play.skipped == true) append(" • Skipped")
                                if (!play.reasonEnd.isNullOrBlank()) append(" • end: ${play.reasonEnd}")
                            }
                            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatMsShort(play.displayDurationMs),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (play.durationIsExact) ElectricMint else SolarTangerine
                            )
                            Text(
                                text = if (play.durationIsExact) "EXACT" else "ESTIMATED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
