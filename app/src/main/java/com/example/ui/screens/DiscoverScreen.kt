package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.analytics.AlbumRanking
import com.example.analytics.ArtistRanking
import com.example.analytics.DiscoveryItem
import com.example.analytics.DiscoveryReport
import com.example.analytics.ListeningIntelligenceReport
import com.example.analytics.TrackRanking
import com.example.data.model.AppPreferences
import com.example.services.AiInsightMode
import com.example.services.SpotifyHistoricalTopSnapshot
import com.example.ui.components.AlbumArtThumb
import com.example.ui.components.ConfidencePill
import com.example.ui.components.DemoModeBanner
import com.example.ui.components.EditorialKpiCard
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HourlyDistributionChart
import com.example.ui.components.MiniBarTrendChart
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.OpenRouterAiInsightsCard
import com.example.ui.components.WeekdayWeekendChart
import com.example.ui.theme.CobaltPulse
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ReplayAccents
import com.example.ui.theme.SolarTangerine
import com.example.viewmodel.AiInsightUiState
import com.example.viewmodel.DiscoverUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val shortDateFmt = DateTimeFormatter.ofPattern("MMM d, yy")
private val monthOnlyFmt = DateTimeFormatter.ofPattern("MMM yy")

@Composable
fun DiscoverScreen(
    state: DiscoverUiState,
    preferences: AppPreferences,
    historicalTopSnapshot: SpotifyHistoricalTopSnapshot?,
    isLoadingHistoricalTop: Boolean,
    aiInsightState: AiInsightUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onFetchSpotifyHistoricalTop: (String) -> Unit,
    onGenerateAiInsight: (AiInsightMode) -> Unit,
    onAskAiQuestion: (String) -> Unit,
    onSongClick: (String) -> Unit,
    onExitDemoMode: () -> Unit,
    onEnableDemoMode: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Songs", "Artists", "Albums", "Discoveries", "Intelligence")

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("discover_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            EditorialSectionHeader(
                eyebrow = "RANKINGS & INTELLIGENCE",
                title = "Discover",
                accentColor = ElectricViolet
            )
        }

        if (preferences.isDemoMode) {
            item { DemoModeBanner(onSwitchToReal = onExitDemoMode) }
        }

        item {
            MonthSelectorBar(
                yearMonth = state.yearMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth
            )
        }

        // Segmented editorial tab bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEachIndexed { idx, label ->
                    val selected = idx == activeTab
                    FilterChip(
                        selected = selected,
                        onClick = { activeTab = idx },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleSmall
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricMint,
                            selectedLabelColor = MaterialTheme.colorScheme.background,
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = MaterialTheme.colorScheme.outline,
                            selectedBorderColor = ElectricMint
                        ),
                        modifier = Modifier.testTag("discover_tab_${label.lowercase()}")
                    )
                }
            }
        }

        if (state.topSongs.isEmpty() && activeTab != 4) {
            item {
                EmptyStateCard(
                    title = "No Rankings for This Month",
                    description = "All rankings are computed strictly from stored listening records—never invented. Switch months, import history, or try Demo Mode.",
                    primaryLabel = "Open Import & Settings",
                    onPrimaryClick = onOpenSettings,
                    secondaryLabel = if (!preferences.isDemoMode) "Try Demo Mode" else null,
                    onSecondaryClick = if (!preferences.isDemoMode) onEnableDemoMode else null
                )
            }
            return@LazyColumn
        }

        when (activeTab) {
            0 -> {
                // Songs (Top 50 + Most Replayed + Most Consistent)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        state.mostReplayedSong?.let { song ->
                            SpotlightTrackCard(
                                eyebrow = "MOST REPLAYED",
                                track = song,
                                highlight = "${song.playCount} plays",
                                accent = ElectricMint,
                                onClick = { onSongClick(song.trackKey) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        state.mostConsistentSong?.let { song ->
                            SpotlightTrackCard(
                                eyebrow = "MOST CONSISTENT",
                                track = song,
                                highlight = "${song.activeDaysCount} active days",
                                accent = ElectricViolet,
                                onClick = { onSongClick(song.trackKey) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                item {
                    Text(
                        text = "TOP ${state.topSongs.size} SONGS • TAP ANY SONG FOR FULL PLAY LOG",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(state.topSongs, key = { it.trackKey }) { song ->
                    RankedSongRow(song = song, onClick = { onSongClick(song.trackKey) })
                }
            }

            1 -> {
                // Artists (Top 20)
                item {
                    Text(
                        text = "TOP ${state.topArtists.size} ARTISTS BY LISTENING DURATION",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(state.topArtists, key = { it.artistKey }) { artist ->
                    RankedArtistRow(artist = artist)
                }
            }

            2 -> {
                // Albums
                item {
                    Text(
                        text = "TOP ${state.topAlbums.size} ALBUMS • SESSIONS GROUPED BY 30M GAPS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(state.topAlbums, key = { it.albumKey }) { album ->
                    RankedAlbumRow(album = album)
                }
            }

            3 -> {
                // Discoveries + Spotify Historical Top Snapshots
                item {
                    SpotifyHistoricalTopCard(
                        isConnected = preferences.isSpotifyConnected,
                        snapshot = historicalTopSnapshot,
                        isLoading = isLoadingHistoricalTop,
                        onFetchRange = onFetchSpotifyHistoricalTop,
                        onOpenSettings = onOpenSettings
                    )
                }
                item {
                    DiscoverySectionContent(
                        report = state.discoveries,
                        onSongClick = onSongClick
                    )
                }
            }

            4 -> {
                // Listening Intelligence (AI + Behaviour + Identity + Trends)
                item {
                    OpenRouterAiInsightsCard(
                        state = aiInsightState,
                        onGeneratePreset = onGenerateAiInsight,
                        onAskCustomQuestion = onAskAiQuestion
                    )
                }
                item {
                    ListeningIntelligenceSection(
                        report = state.intelligence,
                        onSongClick = onSongClick
                    )
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun SpotlightTrackCard(
    eyebrow: String,
    track: TrackRanking,
    highlight: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(eyebrow, style = MaterialTheme.typography.labelSmall, color = accent)
            Spacer(Modifier.height(6.dp))
            Text(
                text = track.trackName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artistName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            ConfidencePill(text = highlight, color = accent)
        }
    }
}

@Composable
private fun RankedSongRow(
    song: TrackRanking,
    onClick: () -> Unit
) {
    val zone = ZoneId.systemDefault()
    val firstStr = Instant.ofEpochMilli(song.firstPlayedMs).atZone(zone).toLocalDate().format(shortDateFmt)
    val lastStr = Instant.ofEpochMilli(song.lastPlayedMs).atZone(zone).toLocalDate().format(shortDateFmt)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("discover_song_row_${song.rank}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = String.format("%02d", song.rank),
                style = MaterialTheme.typography.labelLarge,
                color = if (song.rank <= 3) ElectricMint else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(28.dp)
            )
            AlbumArtThumb(
                albumArtUrl = song.albumArtUrl,
                titleForMonogram = song.trackName,
                size = 48.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.trackName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.artistName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Qualified: ${song.qualifiedPlays} • $firstStr → $lastStr",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${song.playCount}×",
                    style = MaterialTheme.typography.titleMedium,
                    color = ElectricMint
                )
                Text(
                    text = "${song.duration.totalMinutes.roundToInt()}m",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = song.duration.confidenceBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = CobaltPulse
                )
            }
        }
    }
}

@Composable
private fun RankedArtistRow(artist: ArtistRanking) {
    val zone = ZoneId.systemDefault()
    val firstStr = Instant.ofEpochMilli(artist.firstDiscoveredMs).atZone(zone).toLocalDate().format(shortDateFmt)
    val peakMonth = artist.mostActiveMonth?.format(monthOnlyFmt) ?: "—"
    val accent = ReplayAccents.byIndex(artist.rank - 1)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format("%02d", artist.rank),
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    modifier = Modifier.width(28.dp)
                )
                AlbumArtThumb(
                    albumArtUrl = artist.albumArtUrl,
                    titleForMonogram = artist.artistName,
                    size = 46.dp,
                    cornerRadius = 23.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = artist.artistName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${artist.uniqueTracksPlayed} tracks • ${artist.playCount} plays • Peak: $peakMonth",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "First discovered: $firstStr",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${artist.duration.totalMinutes.roundToInt()} min",
                        style = MaterialTheme.typography.labelLarge,
                        color = accent
                    )
                    Text(
                        text = String.format("%.1f%% share", artist.shareOfListeningPercent),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((artist.shareOfListeningPercent / 100.0).toFloat().coerceIn(0.03f, 1f))
                        .height(4.dp)
                        .background(accent)
                )
            }
        }
    }
}

@Composable
private fun RankedAlbumRow(album: AlbumRanking) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = String.format("%02d", album.rank),
                style = MaterialTheme.typography.labelLarge,
                color = CobaltPulse,
                modifier = Modifier.width(28.dp)
            )
            AlbumArtThumb(
                albumArtUrl = album.albumArtUrl,
                titleForMonogram = album.albumName,
                size = 50.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = album.albumName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = album.artistName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${album.uniqueTracksPlayed} tracks • ${album.listeningSessionsCount} listening sessions",
                    style = MaterialTheme.typography.labelSmall,
                    color = CobaltPulse
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${album.duration.totalMinutes.roundToInt()}m",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricMint
                )
                Text(
                    text = "${album.playCount} plays",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DiscoverySectionContent(
    report: DiscoveryReport,
    onSongClick: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        DiscoveryBlock(
            title = "First-Time Artists This Month",
            emptyHint = "No brand-new artists appeared in this month compared with earlier history.",
            items = report.firstTimeArtistsInPeriod,
            accent = ElectricMint,
            onSongClick = onSongClick
        )
        DiscoveryBlock(
            title = "Newly Discovered Tracks",
            emptyHint = "Every track played this month had been spun before.",
            items = report.newTracks,
            accent = CobaltPulse,
            onSongClick = onSongClick
        )
        DiscoveryBlock(
            title = "Songs Returning After 3+ Quiet Months",
            emptyHint = "No dormant songs returned after a 3-month hiatus in this period.",
            items = report.dormantReturningSongs,
            accent = SolarTangerine,
            onSongClick = onSongClick
        )
        DiscoveryBlock(
            title = "Returning Favourite Artists",
            emptyHint = "No previously shelved favourite artists made a comeback this month.",
            items = report.returningFavouriteArtists,
            accent = ElectricViolet,
            onSongClick = onSongClick
        )
    }
}

@Composable
private fun DiscoveryBlock(
    title: String,
    emptyHint: String,
    items: List<DiscoveryItem>,
    accent: Color,
    onSongClick: (String) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                ConfidencePill(text = "${items.size}", color = accent)
            }
            if (items.isEmpty()) {
                Text(emptyHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                items.take(8).forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                            .clickable(enabled = item.trackKey != null) {
                                item.trackKey?.let(onSongClick)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.subtitle} • ${item.detailText}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        ConfidencePill(text = "${item.playCountInPeriod}×", color = accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun ListeningIntelligenceSection(
    report: ListeningIntelligenceReport,
    onSongClick: (String) -> Unit
) {
    val pAccent = ReplayAccents.byIndex(report.personality.accentIndex)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Personality Banner with transparent rule
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, pAccent.copy(alpha = 0.55f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(listOf(pAccent.copy(alpha = 0.2f), MaterialTheme.colorScheme.surface))
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("LISTENING PERSONALITY", style = MaterialTheme.typography.labelLarge, color = pAccent)
                    Text(report.personality.label, style = MaterialTheme.typography.displaySmall)
                    Text(report.personality.tagline, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    ConfidencePill(text = report.personality.keyMetric, color = pAccent)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = report.personality.ruleExplanation,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Musical Identity KPIs
        EditorialSectionHeader(eyebrow = "MUSICAL IDENTITY", title = "Taste Fingerprint", accentColor = ElectricViolet)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKpiCard(
                    label = "Artist Loyalty",
                    value = "${report.identity.artistLoyaltyPercent.roundToInt()}%",
                    subtitle = "Top 3 artists share",
                    accentColor = ElectricViolet,
                    modifier = Modifier.weight(1f)
                )
                EditorialKpiCard(
                    label = "Discovery Rate",
                    value = "${report.identity.musicDiscoveryRatePercent.roundToInt()}%",
                    subtitle = "New tracks this month",
                    accentColor = ElectricMint,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKpiCard(
                    label = "Repeat Rate",
                    value = "${report.identity.repeatListeningPercent.roundToInt()}%",
                    subtitle = "Re-spun plays share",
                    accentColor = SolarTangerine,
                    modifier = Modifier.weight(1f)
                )
                EditorialKpiCard(
                    label = "Diversity Score",
                    value = "${report.identity.musicalDiversityScore}/100",
                    subtitle = "REPLAY entropy index",
                    accentColor = CobaltPulse,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("New vs. Familiar Music", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${report.identity.newMusicSharePercent.roundToInt()}% New • ${report.identity.familiarMusicSharePercent.roundToInt()}% Familiar",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricMint
                )
                Text(
                    text = report.identity.musicalDiversityRule,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (report.identity.monthlyArtistShifts.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("MONTHLY #1 ARTIST SHIFTS", style = MaterialTheme.typography.labelSmall, color = ElectricViolet)
                    report.identity.monthlyArtistShifts.forEach { line ->
                        Text("• $line", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        // Listening Behaviour
        EditorialSectionHeader(eyebrow = "LISTENING BEHAVIOUR", title = "Daily Cadence", accentColor = SolarTangerine)
        TimeOfDayCard(report)
        HourlyDistributionChart(hourly = report.behaviour.hourlyDistribution)
        WeekdayWeekendChart(split = report.behaviour.weekdayWeekend)

        // Musical Trends
        EditorialSectionHeader(eyebrow = "MUSICAL TRENDS", title = "Momentum & Evolution", accentColor = CobaltPulse)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(report.trends.preferenceShiftSummary, style = MaterialTheme.typography.bodyMedium)
                if (report.trends.risingArtists.isNotEmpty()) {
                    Text("GAINING POPULARITY", style = MaterialTheme.typography.labelSmall, color = ElectricMint)
                    report.trends.risingArtists.forEach { item ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(item.artistName, style = MaterialTheme.typography.titleSmall)
                            Text(item.changeSummary, style = MaterialTheme.typography.labelSmall, color = ElectricMint)
                        }
                    }
                }
                if (report.trends.fadingArtists.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("STEPPING BACK", style = MaterialTheme.typography.labelSmall, color = SolarTangerine)
                    report.trends.fadingArtists.forEach { item ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(item.artistName, style = MaterialTheme.typography.titleSmall)
                            Text(item.changeSummary, style = MaterialTheme.typography.labelSmall, color = SolarTangerine)
                        }
                    }
                }
                if (report.trends.yearlyPatterns.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("LISTENING PATTERNS ACROSS THE YEAR (MIN)", style = MaterialTheme.typography.labelSmall, color = CobaltPulse)
                    MiniBarTrendChart(
                        values = report.trends.yearlyPatterns.map { it.yearMonth.format(monthOnlyFmt) to it.totalMinutes },
                        accent = CobaltPulse
                    )
                }
            }
        }

        if (report.trends.returningSongs.isNotEmpty()) {
            DiscoveryBlock(
                title = "Songs Returning After a Long Break",
                emptyHint = "",
                items = report.trends.returningSongs,
                accent = SolarTangerine,
                onSongClick = onSongClick
            )
        }
    }
}

@Composable
private fun TimeOfDayCard(report: ListeningIntelligenceReport) {
    val tod = report.behaviour.timeOfDay
    val total = (tod.morningMinutes + tod.afternoonMinutes + tod.eveningMinutes + tod.nightMinutes).coerceAtLeast(1.0)
    val rows = listOf(
        Triple("Morning (5a–12p)", tod.morningMinutes, ElectricMint),
        Triple("Afternoon (12p–5p)", tod.afternoonMinutes, CobaltPulse),
        Triple("Evening (5p–10p)", tod.eveningMinutes, SolarTangerine),
        Triple("Night (10p–5a)", tod.nightMinutes, ElectricViolet)
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Time of Day Split", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Avg ${report.behaviour.averageDailyMinutes.roundToInt()} min/day",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricMint
                )
            }
            rows.forEach { (label, mins, color) ->
                val pct = ((mins / total) * 100.0).roundToInt()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, style = MaterialTheme.typography.bodySmall)
                        Text("${mins.roundToInt()}m ($pct%)", style = MaterialTheme.typography.labelSmall, color = color)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((mins / total).toFloat().coerceIn(0.02f, 1f))
                                .height(6.dp)
                                .background(color)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotifyHistoricalTopCard(
    isConnected: Boolean,
    snapshot: SpotifyHistoricalTopSnapshot?,
    isLoading: Boolean,
    onFetchRange: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("spotify_historical_top_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CobaltPulse.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SPOTIFY API HISTORICAL SNAPSHOTS",
                        style = MaterialTheme.typography.labelMedium,
                        color = CobaltPulse
                    )
                    Text(
                        text = "Top Tracks & Artists by Era",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                ConfidencePill(text = "SPOTIFY API", color = CobaltPulse)
            }

            Text(
                text = "Spotify’s Web API limits play-by-play logs to 50 recent items, but provides historical top rankings across 4 weeks, 6 months, and long-term. For full timestamped history, import Extended Streaming History JSON in Settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!isConnected) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenSettings),
                    shape = RoundedCornerShape(12.dp),
                    color = ElectricMint.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ElectricMint.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "Connect Spotify in Settings to Load Top Eras",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricMint,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "short_term" to "4 Weeks",
                        "medium_term" to "6 Months",
                        "long_term" to "All-Time"
                    ).forEach { (rangeKey, label) ->
                        FilterChip(
                            selected = snapshot?.timeRange == rangeKey,
                            onClick = { onFetchRange(rangeKey) },
                            enabled = !isLoading,
                            label = { Text(label) }
                        )
                    }
                }

                if (isLoading) {
                    androidx.compose.material3.LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = CobaltPulse
                    )
                }

                if (snapshot != null) {
                    Text(
                        text = "TOP ARTISTS • ${snapshot.label.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricViolet
                    )
                    snapshot.topArtists.take(5).forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${entry.rank}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricViolet,
                                modifier = Modifier.width(28.dp)
                            )
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = entry.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "TOP TRACKS • ${snapshot.label.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricMint
                    )
                    snapshot.topTracks.take(5).forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${entry.rank}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricMint,
                                modifier = Modifier.width(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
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

