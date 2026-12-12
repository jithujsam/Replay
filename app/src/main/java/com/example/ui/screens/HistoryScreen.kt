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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.analytics.DailyHistoryGroup
import com.example.data.model.AppPreferences
import com.example.data.model.EventSource
import com.example.data.model.ListeningEvent
import com.example.ui.components.AlbumArtThumb
import com.example.ui.components.ConfidencePill
import com.example.ui.components.DemoModeBanner
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.formatMsShort
import com.example.ui.theme.CobaltPulse
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.SolarTangerine
import com.example.viewmodel.HistoryUiState
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val dayHeaderFmt = DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy")
private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
private val monthOptionFmt = DateTimeFormatter.ofPattern("MMM yyyy")

@Composable
fun HistoryScreen(
    state: HistoryUiState,
    preferences: AppPreferences,
    onQueryChange: (String) -> Unit,
    onMonthSelected: (YearMonth?) -> Unit,
    onYearSelected: (Int?) -> Unit,
    onArtistSelected: (String?) -> Unit,
    onAlbumSelected: (String?) -> Unit,
    onSourceSelected: (String?) -> Unit,
    onToggleSort: () -> Unit,
    onClearFilters: () -> Unit,
    onSongClick: (String) -> Unit,
    onExitDemoMode: () -> Unit,
    onEnableDemoMode: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showMonthMenu by remember { mutableStateOf(false) }
    var showYearMenu by remember { mutableStateOf(false) }
    var showArtistMenu by remember { mutableStateOf(false) }
    var showAlbumMenu by remember { mutableStateOf(false) }

    val hasActiveFilter = state.filter.query.isNotBlank() ||
        state.filter.selectedMonth != null ||
        state.filter.selectedYear != null ||
        state.filter.selectedArtist != null ||
        state.filter.selectedAlbum != null ||
        state.filter.selectedSource != null

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("history_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            EditorialSectionHeader(
                eyebrow = "COMPLETE TIMELINE",
                title = "History",
                accentColor = CobaltPulse,
                trailing = {
                    ConfidencePill(
                        text = "${state.totalMatchingEvents} plays",
                        color = CobaltPulse
                    )
                }
            )
        }

        if (preferences.isDemoMode) {
            item { DemoModeBanner(onSwitchToReal = onExitDemoMode) }
        }

        // Search input
        item {
            OutlinedTextField(
                value = state.filter.query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search songs, artists, or albums...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search history") },
                trailingIcon = {
                    if (state.filter.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_search_input")
            )
        }

        // Filter & Sort Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = state.filter.sortAscending,
                    onClick = onToggleSort,
                    leadingIcon = { Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (state.filter.sortAscending) "Oldest" else "Newest") },
                    modifier = Modifier.testTag("history_sort_chip")
                )

                // Month picker
                Box {
                    FilterChip(
                        selected = state.filter.selectedMonth != null,
                        onClick = { showMonthMenu = true },
                        label = { Text(state.filter.selectedMonth?.format(monthOptionFmt) ?: "Month") }
                    )
                    DropdownMenu(expanded = showMonthMenu, onDismissRequest = { showMonthMenu = false }) {
                        DropdownMenuItem(text = { Text("All Months") }, onClick = {
                            onMonthSelected(null); showMonthMenu = false
                        })
                        state.availableMonths.take(24).forEach { ym ->
                            DropdownMenuItem(text = { Text(ym.format(monthOptionFmt)) }, onClick = {
                                onMonthSelected(ym); showMonthMenu = false
                            })
                        }
                    }
                }

                // Year picker
                Box {
                    FilterChip(
                        selected = state.filter.selectedYear != null,
                        onClick = { showYearMenu = true },
                        label = { Text(state.filter.selectedYear?.toString() ?: "Year") }
                    )
                    DropdownMenu(expanded = showYearMenu, onDismissRequest = { showYearMenu = false }) {
                        DropdownMenuItem(text = { Text("All Years") }, onClick = {
                            onYearSelected(null); showYearMenu = false
                        })
                        state.availableYears.forEach { yr ->
                            DropdownMenuItem(text = { Text("$yr") }, onClick = {
                                onYearSelected(yr); showYearMenu = false
                            })
                        }
                    }
                }

                // Artist picker
                Box {
                    FilterChip(
                        selected = state.filter.selectedArtist != null,
                        onClick = { showArtistMenu = true },
                        label = { Text(state.filter.selectedArtist?.take(14) ?: "Artist") }
                    )
                    DropdownMenu(expanded = showArtistMenu, onDismissRequest = { showArtistMenu = false }) {
                        DropdownMenuItem(text = { Text("All Artists") }, onClick = {
                            onArtistSelected(null); showArtistMenu = false
                        })
                        state.availableArtists.forEach { artist ->
                            DropdownMenuItem(text = { Text(artist) }, onClick = {
                                onArtistSelected(artist); showArtistMenu = false
                            })
                        }
                    }
                }

                // Album picker
                Box {
                    FilterChip(
                        selected = state.filter.selectedAlbum != null,
                        onClick = { showAlbumMenu = true },
                        label = { Text(state.filter.selectedAlbum?.take(14) ?: "Album") }
                    )
                    DropdownMenu(expanded = showAlbumMenu, onDismissRequest = { showAlbumMenu = false }) {
                        DropdownMenuItem(text = { Text("All Albums") }, onClick = {
                            onAlbumSelected(null); showAlbumMenu = false
                        })
                        state.availableAlbums.forEach { album ->
                            DropdownMenuItem(text = { Text(album) }, onClick = {
                                onAlbumSelected(album); showAlbumMenu = false
                            })
                        }
                    }
                }

                // Source cycle
                FilterChip(
                    selected = state.filter.selectedSource != null,
                    onClick = {
                        val next = when (state.filter.selectedSource) {
                            null -> EventSource.IMPORTED_HISTORY
                            EventSource.IMPORTED_HISTORY -> EventSource.SPOTIFY_API
                            else -> null
                        }
                        onSourceSelected(next)
                    },
                    label = {
                        Text(
                            when (state.filter.selectedSource) {
                                EventSource.IMPORTED_HISTORY -> "Imported"
                                EventSource.SPOTIFY_API -> "Spotify API"
                                else -> "All Sources"
                            }
                        )
                    }
                )

                if (hasActiveFilter) {
                    TextButton(onClick = onClearFilters) {
                        Text("Reset", color = SolarTangerine)
                    }
                }
            }
        }

        if (state.groups.isEmpty()) {
            item {
                EmptyStateCard(
                    title = if (hasActiveFilter) "No Matching Plays" else "Listening Timeline Empty",
                    description = if (hasActiveFilter) {
                        "Try clearing your search or filter selections to view your full chronological history."
                    } else {
                        "Import your Spotify Extended Streaming History JSON files or connect Spotify in Settings to build your permanent timeline."
                    },
                    primaryLabel = if (hasActiveFilter) "Clear Filters" else "Import History in Settings",
                    onPrimaryClick = if (hasActiveFilter) onClearFilters else onOpenSettings,
                    secondaryLabel = if (!hasActiveFilter && !preferences.isDemoMode) "Explore Demo Data" else null,
                    onSecondaryClick = if (!hasActiveFilter && !preferences.isDemoMode) onEnableDemoMode else null
                )
            }
            return@LazyColumn
        }

        // Daily grouped timeline (cap initial rendered groups sensibly while keeping all searchable/filterable)
        items(state.groups.take(60), key = { it.date.toEpochDay() }) { group ->
            DailyHistorySectionCard(
                group = group,
                onSongClick = onSongClick
            )
        }

        if (state.groups.size > 60) {
            item {
                Text(
                    text = "Showing 60 days (${state.groups.size} total matching days). Use month, year, or search filters to jump to older dates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun DailyHistorySectionCard(
    group: DailyHistoryGroup,
    onSongClick: (String) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(vertical = 10.dp)) {
            // Daily listening summary header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = group.date.format(dayHeaderFmt),
                    style = MaterialTheme.typography.titleSmall,
                    color = ElectricMint
                )
                Text(
                    text = "${group.playCount} plays • ${group.duration.totalMinutes.roundToInt()}m (${group.duration.confidenceBadge})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(6.dp))
            group.events.forEach { event ->
                HistoryEventRow(
                    event = event,
                    isRepeatedThatDay = event.trackKey in group.repeatedTrackKeys,
                    onClick = { onSongClick(event.trackKey) }
                )
            }
        }
    }
}

@Composable
private fun HistoryEventRow(
    event: ListeningEvent,
    isRepeatedThatDay: Boolean,
    onClick: () -> Unit
) {
    val localTime = Instant.ofEpochMilli(event.playedAtEpochMs)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(timeFmt)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = localTime,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(46.dp)
        )
        AlbumArtThumb(
            albumArtUrl = event.albumArtUrl,
            titleForMonogram = event.trackName,
            size = 40.dp,
            cornerRadius = 10.dp
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = event.trackName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isRepeatedThatDay) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.Repeat,
                        contentDescription = "Repeated play",
                        tint = ElectricViolet,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                text = buildString {
                    append(event.artistName)
                    if (event.albumName.isNotBlank()) append(" • ${event.albumName}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatMsShort(event.displayDurationMs),
                style = MaterialTheme.typography.labelMedium,
                color = if (event.durationIsExact) ElectricMint else SolarTangerine
            )
            Text(
                text = if (event.source == EventSource.IMPORTED_HISTORY) "EXACT" else "API EST.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
