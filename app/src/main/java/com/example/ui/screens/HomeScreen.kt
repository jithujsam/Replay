package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import com.example.analytics.ArtistRanking
import com.example.analytics.MonthlyDashboardStats
import com.example.analytics.TodayListeningStats
import com.example.analytics.TrackRanking
import com.example.data.model.AppPreferences
import com.example.services.CurrentlyPlayingState
import com.example.ui.components.AlbumArtThumb
import com.example.ui.components.ConfidencePill
import com.example.ui.components.DailyMinutesBarChart
import com.example.ui.components.DailyPlaysBarChart
import com.example.ui.components.DataConfidenceCard
import com.example.ui.components.DemoModeBanner
import com.example.ui.components.EditorialKpiCard
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HourlyDistributionChart
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.MonthlyActivityHeatmap
import com.example.ui.components.NowPlayingAndTodaySection
import com.example.ui.components.WeekdayWeekendChart
import com.example.ui.components.WeeklyTrendsLineChart
import com.example.ui.theme.CharcoalInk
import com.example.ui.theme.CobaltPulse
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.LavenderTint
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.PureSurface
import com.example.ui.theme.ReplayAccents
import com.example.ui.theme.SoftHairline
import com.example.ui.theme.SolarTangerine
import com.example.viewmodel.CloudSyncStatus
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val shortDayFmt = DateTimeFormatter.ofPattern("MMM d")

@Composable
fun HomeScreen(
    userDisplayName: String,
    stats: MonthlyDashboardStats,
    today: TodayListeningStats,
    currentlyPlaying: CurrentlyPlayingState?,
    isRefreshingNowPlaying: Boolean,
    cloudSyncStatus: CloudSyncStatus,
    preferences: AppPreferences,
    isSyncing: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSyncSpotify: () -> Unit,
    onRefreshNowPlaying: () -> Unit,
    onSongClick: (String) -> Unit,
    onExitDemoMode: () -> Unit,
    onEnableDemoMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWrapped: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("home_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Reference-inspired Greeting Header ("Hi, Name" + subtitle + circular live button)
        item {
            val firstName = userDisplayName.trim().substringBefore(" ").ifBlank { "Listener" }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hi, $firstName",
                        style = MaterialTheme.typography.headlineLarge,
                        color = CharcoalInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Your live Spotify listening journal",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSlate
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (stats.totalPlayEvents > 0) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onOpenWrapped)
                                .testTag("home_open_wrapped_pill"),
                            shape = RoundedCornerShape(999.dp),
                            color = LavenderTint,
                            border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = "Wrapped",
                                style = MaterialTheme.typography.labelLarge,
                                color = IndigoPrimary,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Circular white button with live emerald dot (directly mirrors reference header icon)
                    Surface(
                        shape = CircleShape,
                        color = PureSurface,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, SoftHairline),
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isSyncing) {
                                if (preferences.isSpotifyConnected) onSyncSpotify() else onOpenSettings()
                            }
                            .testTag("home_sync_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = IndigoPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Sync live Spotify data",
                                    tint = CharcoalInk,
                                    modifier = Modifier.size(20.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 9.dp, end = 9.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (preferences.isSpotifyConnected || cloudSyncStatus.isConnected) {
                                                LiveEmerald
                                            } else {
                                                IndigoPrimary
                                            }
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }

        if (preferences.isDemoMode) {
            item {
                DemoModeBanner(onSwitchToReal = onExitDemoMode)
            }
        }

        // Live Now Playing & Today's Listening
        item {
            NowPlayingAndTodaySection(
                currentlyPlaying = currentlyPlaying,
                isRefreshingNowPlaying = isRefreshingNowPlaying,
                isSpotifyConnected = preferences.isSpotifyConnected,
                isDemoMode = preferences.isDemoMode,
                cloudSyncStatus = cloudSyncStatus,
                today = today,
                onRefreshNowPlaying = onRefreshNowPlaying,
                onOpenSettings = onOpenSettings,
                onSongClick = onSongClick
            )
        }

        item {
            MonthSelectorBar(
                yearMonth = stats.yearMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth
            )
        }

        if (stats.totalPlayEvents == 0) {
            item {
                EmptyStateCard(
                    title = "No Spins Logged This Month",
                    description = "Import your Spotify Extended Streaming History JSON files, sync your connected Spotify account, or explore Demo Mode to see REPLAY in full motion.",
                    primaryLabel = "Import or Connect in Settings",
                    onPrimaryClick = onOpenSettings,
                    secondaryLabel = if (!preferences.isDemoMode) "Explore Demo Data" else null,
                    onSecondaryClick = if (!preferences.isDemoMode) onEnableDemoMode else null
                )
            }
            return@LazyColumn
        }

        // Editorial Hero Card
        item {
            HeroListeningSummaryCard(
                stats = stats,
                thresholdSec = (preferences.qualifiedPlayThresholdMs / 1000L).toInt()
            )
        }

        // Data Source & Confidence Provenance Card
        item {
            DataConfidenceCard(summary = stats.sourceSummary)
        }

        // Core Metrics Bento Grid (all 13 metrics)
        item {
            EditorialSectionHeader(
                eyebrow = "MONTHLY TELEMETRY",
                title = "Listening Breakdown",
                accentColor = ElectricMint
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditorialKpiCard(
                        label = "Total Plays",
                        value = "${stats.totalPlayEvents}",
                        subtitle = String.format("%.1f / day avg", stats.averagePlaysPerDay),
                        accentColor = ElectricMint,
                        icon = Icons.Default.PlayArrow,
                        modifier = Modifier.weight(1f)
                    )
                    EditorialKpiCard(
                        label = "Qualified Plays",
                        value = "${stats.qualifiedPlays}",
                        subtitle = "≥${preferences.qualifiedPlayThresholdMs / 1000L}s REPLAY rule",
                        accentColor = CobaltPulse,
                        icon = Icons.Default.Verified,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditorialKpiCard(
                        label = "Total Hours",
                        value = String.format("%.1f h", stats.duration.totalHours),
                        subtitle = stats.duration.confidenceBadge,
                        accentColor = ElectricViolet,
                        icon = Icons.Default.Schedule,
                        modifier = Modifier.weight(1f)
                    )
                    EditorialKpiCard(
                        label = "Total Minutes",
                        value = "${stats.duration.totalMinutes.roundToInt()} m",
                        subtitle = "${stats.averageMinutesPerDay.roundToInt()} min/day avg",
                        accentColor = SolarTangerine,
                        icon = Icons.Default.TrendingUp,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditorialKpiCard(
                        label = "Unique Tracks",
                        value = "${stats.uniqueTracks}",
                        accentColor = ElectricMint,
                        icon = Icons.Default.MusicNote,
                        modifier = Modifier.weight(1f)
                    )
                    EditorialKpiCard(
                        label = "Unique Artists",
                        value = "${stats.uniqueArtists}",
                        accentColor = ElectricViolet,
                        icon = Icons.Default.Person,
                        modifier = Modifier.weight(1f)
                    )
                    EditorialKpiCard(
                        label = "Albums",
                        value = "${stats.uniqueAlbums}",
                        accentColor = CobaltPulse,
                        icon = Icons.Default.Album,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditorialKpiCard(
                        label = "Most Active Day",
                        value = stats.mostActiveDayByPlays?.date?.format(shortDayFmt) ?: "—",
                        subtitle = stats.mostActiveDayByPlays?.let { "${it.playCount} plays" },
                        accentColor = SolarTangerine,
                        icon = Icons.Default.CalendarToday,
                        modifier = Modifier.weight(1f)
                    )
                    EditorialKpiCard(
                        label = "Longest Day",
                        value = stats.longestListeningDay?.date?.format(shortDayFmt) ?: "—",
                        subtitle = stats.longestListeningDay?.let { "${it.totalMinutes.roundToInt()} min" },
                        accentColor = ElectricMint,
                        icon = Icons.Default.Bolt,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditorialKpiCard(
                        label = "Current Streak",
                        value = "${stats.streaks.currentStreakDays}d",
                        subtitle = "Consecutive active days",
                        accentColor = SolarTangerine,
                        icon = Icons.Default.LocalFireDepartment,
                        modifier = Modifier.weight(1f)
                    )
                    EditorialKpiCard(
                        label = "Longest Streak",
                        value = "${stats.streaks.longestStreakDays}d",
                        subtitle = stats.streaks.longestStreakStart?.let { s ->
                            "${s.format(shortDayFmt)} – ${stats.streaks.longestStreakEnd?.format(shortDayFmt) ?: ""}"
                        } ?: "All-time best",
                        accentColor = ElectricViolet,
                        icon = Icons.Default.LocalFireDepartment,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Top 5 Songs
        item {
            EditorialSectionHeader(
                eyebrow = "HEAVY ROTATION",
                title = "Top 5 Songs",
                accentColor = ElectricMint
            )
        }
        item {
            TopFiveSongsCard(
                songs = stats.topFiveSongs,
                onSongClick = onSongClick
            )
        }

        // Top 5 Artists
        item {
            EditorialSectionHeader(
                eyebrow = "HEADLINERS",
                title = "Top 5 Artists",
                accentColor = ElectricViolet
            )
        }
        item {
            TopFiveArtistsCard(artists = stats.topFiveArtists)
        }

        // 6 Visual Charts
        item {
            EditorialSectionHeader(
                eyebrow = "VISUAL ANALYTICS",
                title = "Listening Patterns",
                accentColor = CobaltPulse
            )
        }
        item { DailyMinutesBarChart(daily = stats.dailyActivity) }
        item { DailyPlaysBarChart(daily = stats.dailyActivity) }
        item { WeeklyTrendsLineChart(weeks = stats.weeklyTrends) }
        item { HourlyDistributionChart(hourly = stats.hourlyDistribution) }
        item { WeekdayWeekendChart(split = stats.weekdayWeekend) }
        item { MonthlyActivityHeatmap(daily = stats.dailyActivity) }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun HeroListeningSummaryCard(
    stats: MonthlyDashboardStats,
    thresholdSec: Int
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ElectricMint.copy(alpha = 0.35f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            ElectricMint.copy(alpha = 0.16f),
                            ElectricViolet.copy(alpha = 0.10f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(20.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TOTAL TIME IN SOUND",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricMint
                    )
                    stats.comparisonWithPrevious?.minutesDeltaPercent?.let { delta ->
                        val sign = if (delta >= 0) "+" else ""
                        val color = if (delta >= 0) ElectricMint else SolarTangerine
                        ConfidencePill(
                            text = "$sign${delta.roundToInt()}% vs prev",
                            color = color
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = String.format("%.1f", stats.duration.totalHours),
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "hours",
                        style = MaterialTheme.typography.headlineMedium,
                        color = ElectricMint,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${stats.duration.totalMinutes.roundToInt()} minutes • ${stats.totalPlayEvents} plays (${stats.qualifiedPlays} qualified ≥${thresholdSec}s)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TopFiveSongsCard(
    songs: List<TrackRanking>,
    onSongClick: (String) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            songs.forEach { song ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSongClick(song.trackKey) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("home_top_song_${song.rank}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = String.format("%02d", song.rank),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (song.rank == 1) ElectricMint else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(28.dp)
                    )
                    AlbumArtThumb(
                        albumArtUrl = song.albumArtUrl,
                        titleForMonogram = song.trackName,
                        size = 46.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.trackName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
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
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${song.playCount} plays",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricMint
                        )
                        Text(
                            text = "${song.duration.totalMinutes.roundToInt()}m • ${song.duration.confidenceBadge}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopFiveArtistsCard(artists: List<ArtistRanking>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            artists.forEachIndexed { idx, artist ->
                val accent = ReplayAccents.byIndex(idx)
                Column {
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
                            size = 42.dp,
                            cornerRadius = 21.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = artist.artistName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${artist.uniqueTracksPlayed} tracks • ${artist.playCount} plays",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${artist.duration.totalMinutes.roundToInt()}m",
                                style = MaterialTheme.typography.labelLarge,
                                color = accent
                            )
                            Text(
                                text = String.format("%.1f%%", artist.shareOfListeningPercent),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((artist.shareOfListeningPercent / 100.0).toFloat().coerceIn(0.03f, 1f))
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(accent)
                        )
                    }
                }
            }
        }
    }
}
