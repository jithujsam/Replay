package com.example

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.core.view.drawToBitmap
import com.example.analytics.ReplayAnalyticsEngine
import com.example.analytics.TrackRanking
import com.example.analytics.WrappedEngine
import com.example.data.demo.DemoDatasetGenerator
import com.example.data.model.AppPreferences
import com.example.services.AiInsightMode
import com.example.services.AiInsightResponse
import com.example.services.CurrentlyPlayingState
import com.example.services.OpenRouterAiService
import com.example.services.SpotifyHistoricalTopSnapshot
import com.example.services.SpotifyTopEntry
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SongDetailScreen
import com.example.ui.screens.WrappedScreen
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ReplayTheme
import com.example.viewmodel.AiInsightUiState
import com.example.viewmodel.DiscoverUiState
import com.example.viewmodel.HistoryFilterState
import com.example.viewmodel.HistoryUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UiScreenshotGeneratorTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val zone = ZoneId.of("UTC")
    private val refDate = LocalDate.of(2026, 4, 12)
    private val refYm = YearMonth.from(refDate)
    private val demoEvents by lazy { DemoDatasetGenerator.generate(refDate, zone) }
    private val demoPrefs = AppPreferences(
        onboardingCompleted = true,
        isDemoMode = true,
        qualifiedPlayThresholdMs = 30_000L,
        spotifyClientId = "demo_client_id",
        spotifyRedirectUri = AppPreferences.DEFAULT_REDIRECT_URI
    )

    private val sampleNowPlaying by lazy {
        val latest = demoEvents.maxByOrNull { it.playedAtEpochMs }!!
        CurrentlyPlayingState(
            isPlaying = true,
            trackName = latest.trackName,
            artistName = latest.artistName,
            albumName = latest.albumName,
            albumArtUrl = latest.albumArtUrl,
            spotifyTrackUri = latest.spotifyTrackUri,
            progressMs = (latest.estimatedDurationMs * 0.62).toLong(),
            durationMs = latest.estimatedDurationMs,
            fetchedAtMs = System.currentTimeMillis(),
            isDemo = true
        )
    }

    private val sampleAiState = AiInsightUiState(
        isConfigured = true,
        isLoading = false,
        activeMode = AiInsightMode.LINER_NOTES,
        response = AiInsightResponse(
            title = AiInsightMode.LINER_NOTES.label,
            content = "Your April listening leaned heavily into nocturnal synth-pop and crisp electronic grooves, anchored by Solstice Radio and Nadia K. Peak activity clustered between 21:00 and midnight with unusually high repeat loyalty on Midnight Telemetry.",
            modelUsed = OpenRouterAiService.MODEL_ID,
            generatedAtMs = System.currentTimeMillis()
        )
    )

    private val sampleHistoricalTop = SpotifyHistoricalTopSnapshot(
        timeRange = "medium_term",
        label = "Last 6 Months",
        topTracks = listOf(
            SpotifyTopEntry(1, "Midnight Telemetry", "Solstice Radio • Neon Frequencies", null),
            SpotifyTopEntry(2, "Hyperdrive Pulse", "Nadia K • Chromatica Nights", null),
            SpotifyTopEntry(3, "Paper Satellites", "Kora Vance • Glass Architecture", null),
            SpotifyTopEntry(4, "3AM Cassette", "Nocturne Motel • Sleepwalk Sessions", null),
            SpotifyTopEntry(5, "Cobalt Skyline", "Vesper Club • Terminal 4", null)
        ),
        topArtists = listOf(
            SpotifyTopEntry(1, "Solstice Radio", "Indie Electronic, Synthpop", null),
            SpotifyTopEntry(2, "Nadia K", "Nu-Disco, Electropop", null),
            SpotifyTopEntry(3, "Kora Vance", "Dream Pop, Ambient", null),
            SpotifyTopEntry(4, "Nocturne Motel", "Chillwave, Lo-Fi", null),
            SpotifyTopEntry(5, "Vesper Club", "Alt-Dance, Indie", null)
        ),
        fetchedAtMs = System.currentTimeMillis()
    )

    private fun saveScreenshot(fileName: String) {
        composeTestRule.waitForIdle()
        var bitmap: Bitmap? = null
        composeTestRule.runOnIdle {
            val contentView = composeTestRule.activity.findViewById<View>(android.R.id.content)
            bitmap = contentView.drawToBitmap(Bitmap.Config.ARGB_8888)
        }
        val rendered = requireNotNull(bitmap) { "Failed to render bitmap for $fileName" }
        val dir = resolveScreenshotsDir()
        val outFile = File(dir, fileName)
        FileOutputStream(outFile).use { stream ->
            rendered.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        assertTrue("Screenshot $fileName should exist and be non-empty", outFile.exists() && outFile.length() > 1024)
    }

    private fun resolveScreenshotsDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val root = if (cwd.name == "app") cwd.parentFile else cwd
        return File(root, "screenshots").apply { mkdirs() }
    }

    private fun buildDiscoverState(): DiscoverUiState {
        val monthEvents = ReplayAnalyticsEngine.filterByMonth(demoEvents, refYm, zone)
        val periodStartMs = refYm.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val topSongs = ReplayAnalyticsEngine.computeTrackRankings(monthEvents, 30_000L, zone, limit = 50)
        val mostReplayed = topSongs.maxByOrNull { it.playCount }
        val mostConsistent = topSongs.maxWithOrNull(
            compareBy<TrackRanking> { it.activeDaysCount }.thenBy { it.playCount }
        )
        return DiscoverUiState(
            yearMonth = refYm,
            topSongs = topSongs,
            mostReplayedSong = mostReplayed,
            mostConsistentSong = mostConsistent,
            topArtists = ReplayAnalyticsEngine.computeArtistRankings(monthEvents, demoEvents, 30_000L, zone, limit = 20),
            topAlbums = ReplayAnalyticsEngine.computeAlbumRankings(monthEvents, limit = 30),
            discoveries = ReplayAnalyticsEngine.computeDiscoveries(demoEvents, monthEvents, periodStartMs, zone),
            intelligence = ReplayAnalyticsEngine.computeListeningIntelligence(demoEvents, monthEvents, periodStartMs, 30_000L, zone)
        )
    }

    @Test
    fun capture_01_onboarding() {
        composeTestRule.setContent {
            ReplayTheme {
                OnboardingScreen(
                    preferences = AppPreferences(onboardingCompleted = false),
                    importProgress = null,
                    importSummary = null,
                    onConnectSpotify = { _, _ -> },
                    onImportFiles = {},
                    onFinish = {}
                )
            }
        }
        saveScreenshot("01_onboarding.png")
    }

    @Test
    fun capture_02_and_03_home() {
        val stats = ReplayAnalyticsEngine.computeMonthlyDashboard(demoEvents, refYm, 30_000L, zone)
        val today = ReplayAnalyticsEngine.computeTodayListening(demoEvents, 30_000L, zone, refDate)
        composeTestRule.setContent {
            ReplayShellFrame(selectedRoute = ReplayRoutes.HOME) {
                HomeScreen(
                    stats = stats,
                    today = today,
                    currentlyPlaying = sampleNowPlaying,
                    isRefreshingNowPlaying = false,
                    aiInsightState = sampleAiState,
                    preferences = demoPrefs,
                    isSyncing = false,
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onSyncSpotify = {},
                    onRefreshNowPlaying = {},
                    onGenerateAiInsight = {},
                    onAskAiQuestion = {},
                    onSongClick = {},
                    onExitDemoMode = {},
                    onEnableDemoMode = {},
                    onOpenSettings = {},
                    onOpenWrapped = {}
                )
            }
        }
        saveScreenshot("02_home_now_playing_today.png")

        // Scroll down to showcase Top Tracks/Artists, AI Critic & Analytics Charts
        composeTestRule.onNodeWithTag("home_screen_list").performScrollToIndex(7)
        saveScreenshot("03_home_analytics_ai.png")
    }

    @Test
    fun capture_04_05_06_discover_tabs() {
        val discoverState = buildDiscoverState()
        composeTestRule.setContent {
            ReplayShellFrame(selectedRoute = ReplayRoutes.DISCOVER) {
                DiscoverScreen(
                    state = discoverState,
                    preferences = demoPrefs,
                    historicalTopSnapshot = sampleHistoricalTop,
                    isLoadingHistoricalTop = false,
                    aiInsightState = sampleAiState,
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onFetchSpotifyHistoricalTop = {},
                    onGenerateAiInsight = {},
                    onAskAiQuestion = {},
                    onSongClick = {},
                    onExitDemoMode = {},
                    onEnableDemoMode = {},
                    onOpenSettings = {}
                )
            }
        }
        saveScreenshot("04_discover_songs.png")

        composeTestRule.onNodeWithTag("discover_tab_discoveries").performClick()
        saveScreenshot("05_discover_discoveries.png")

        composeTestRule.onNodeWithTag("discover_tab_intelligence").performClick()
        saveScreenshot("06_discover_intelligence.png")
    }

    @Test
    fun capture_07_history() {
        val groups = ReplayAnalyticsEngine.groupHistoryByDay(demoEvents.take(120), zone, ascending = false)
        val historyState = HistoryUiState(
            filter = HistoryFilterState(),
            groups = groups,
            totalMatchingEvents = demoEvents.size,
            availableArtists = demoEvents.map { it.artistName }.distinct().take(12),
            availableAlbums = demoEvents.map { it.albumName }.distinct().take(12),
            availableMonths = ReplayAnalyticsEngine.availableMonths(demoEvents, zone),
            availableYears = ReplayAnalyticsEngine.availableYears(demoEvents, zone)
        )
        composeTestRule.setContent {
            ReplayShellFrame(selectedRoute = ReplayRoutes.HISTORY) {
                HistoryScreen(
                    state = historyState,
                    preferences = demoPrefs,
                    onQueryChange = {},
                    onMonthSelected = {},
                    onYearSelected = {},
                    onArtistSelected = {},
                    onAlbumSelected = {},
                    onSourceSelected = {},
                    onToggleSort = {},
                    onClearFilters = {},
                    onSongClick = {},
                    onExitDemoMode = {},
                    onEnableDemoMode = {},
                    onOpenSettings = {}
                )
            }
        }
        saveScreenshot("07_history.png")
    }

    @Test
    fun capture_08_song_detail() {
        val topTrackKey = ReplayAnalyticsEngine.computeTrackRankings(demoEvents, 30_000L, zone, limit = 1)
            .first().trackKey
        val detail = ReplayAnalyticsEngine.computeSongDetail(demoEvents, topTrackKey, 30_000L, zone)
        composeTestRule.setContent {
            ReplayTheme {
                SongDetailScreen(
                    detail = detail,
                    onBack = {}
                )
            }
        }
        saveScreenshot("08_song_detail.png")
    }

    @Test
    fun capture_09_and_10_wrapped() {
        val monthlyDeck = WrappedEngine.buildMonthlyWrapped(demoEvents, refYm, 30_000L, zone)
        val yearlyDeck = WrappedEngine.buildYearlyWrapped(demoEvents, refDate.year, 30_000L, zone)
        composeTestRule.setContent {
            ReplayShellFrame(selectedRoute = ReplayRoutes.WRAPPED) {
                WrappedScreen(
                    monthlyDeck = monthlyDeck,
                    yearlyDeck = yearlyDeck,
                    selectedYearMonth = refYm,
                    selectedYear = refDate.year,
                    preferences = demoPrefs,
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onSelectYear = {},
                    onSaveSlidePng = { _, _ -> },
                    onShareSlidePng = { _, _ -> },
                    onExitDemoMode = {},
                    onEnableDemoMode = {},
                    onOpenSettings = {}
                )
            }
        }
        saveScreenshot("09_wrapped_monthly.png")

        composeTestRule.onNodeWithTag("wrapped_yearly_toggle").performClick()
        saveScreenshot("10_wrapped_yearly.png")
    }

    @Test
    fun capture_11_settings() {
        val sourceSummary = ReplayAnalyticsEngine.computeSourceSummary(demoEvents)
        composeTestRule.setContent {
            ReplayShellFrame(selectedRoute = ReplayRoutes.SETTINGS) {
                SettingsScreen(
                    preferences = demoPrefs,
                    realEventsCount = 0,
                    activeSourceSummary = sourceSummary,
                    isSyncing = false,
                    lastSyncResult = null,
                    importProgress = null,
                    lastImportSummary = null,
                    onConnectSpotify = { _, _ -> },
                    onSaveSpotifyConfig = { _, _ -> },
                    onSyncSpotify = {},
                    onDisconnectSpotify = {},
                    onImportFiles = {},
                    onExportJsonUri = {},
                    onExportCsvUri = {},
                    onToggleDemoMode = {},
                    onThresholdChanged = {},
                    onRemoveImportedData = {},
                    onClearAllData = {}
                )
            }
        }
        saveScreenshot("11_settings.png")
    }
}

private data class FrameTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val frameTabs = listOf(
    FrameTab(ReplayRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    FrameTab(ReplayRoutes.DISCOVER, "Discover", Icons.Filled.Explore, Icons.Outlined.Explore),
    FrameTab(ReplayRoutes.HISTORY, "History", Icons.Filled.History, Icons.Outlined.History),
    FrameTab(ReplayRoutes.WRAPPED, "Wrapped", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    FrameTab(ReplayRoutes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
)

@Composable
private fun ReplayShellFrame(
    selectedRoute: String,
    content: @Composable () -> Unit
) {
    ReplayTheme {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    frameTabs.forEach { tab ->
                        val selected = tab.route == selectedRoute
                        NavigationBarItem(
                            selected = selected,
                            onClick = {},
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = {
                                Text(tab.label, style = MaterialTheme.typography.labelSmall)
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.background,
                                selectedTextColor = ElectricMint,
                                indicatorColor = ElectricMint,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(innerPadding)
            ) {
                content()
            }
        }
    }
}
