package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SongDetailScreen
import com.example.ui.screens.WrappedScreen
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ReplayTheme
import com.example.viewmodel.ReplayViewModel
import com.example.viewmodel.UiEvent
import kotlinx.coroutines.flow.collectLatest

object ReplayRoutes {
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val HISTORY = "history"
    const val WRAPPED = "wrapped"
    const val SETTINGS = "settings"
    const val SONG_DETAIL = "song_detail/{trackKey}"

    fun songDetail(trackKey: String): String = "song_detail/${Uri.encode(trackKey)}"
}

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val primaryDestinations = listOf(
    NavDestination(ReplayRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    NavDestination(ReplayRoutes.DISCOVER, "Discover", Icons.Filled.Explore, Icons.Outlined.Explore),
    NavDestination(ReplayRoutes.HISTORY, "History", Icons.Filled.History, Icons.Outlined.History),
    NavDestination(ReplayRoutes.WRAPPED, "Wrapped", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavDestination(ReplayRoutes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
)

class MainActivity : ComponentActivity() {

    private val viewModel: ReplayViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingAuthIntent(intent)

        setContent {
            ReplayTheme {
                ReplayAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingAuthIntent(intent)
    }

    private fun handleIncomingAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        val hasOAuthParam = data.getQueryParameter("code") != null || data.getQueryParameter("error") != null
        if (hasOAuthParam) {
            viewModel.handleSpotifyAuthRedirect(data)
        }
    }
}

@Composable
fun ReplayAppRoot(viewModel: ReplayViewModel) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val lastImportSummary by viewModel.lastImportSummary.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.uiEvents.collectLatest { event ->
            when (event) {
                is UiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                is UiEvent.LaunchBrowserAuth -> {
                    val intent = Intent(Intent.ACTION_VIEW, event.uri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }.onFailure {
                        snackbarHostState.showSnackbar("No browser found to open Spotify authorization.")
                    }
                }
                is UiEvent.ShareImageUri -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        putExtra(Intent.EXTRA_SUBJECT, event.title)
                        putExtra(Intent.EXTRA_TEXT, event.title)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val chooser = Intent.createChooser(shareIntent, "Share REPLAY Story")
                    runCatching { context.startActivity(chooser) }.onFailure {
                        snackbarHostState.showSnackbar("Unable to open Android Share Sheet.")
                    }
                }
            }
        }
    }

    if (!preferences.onboardingCompleted) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Box(modifier = Modifier.padding(innerPadding)) {
                OnboardingScreen(
                    preferences = preferences,
                    importProgress = importProgress,
                    importSummary = lastImportSummary,
                    onConnectSpotify = viewModel::startSpotifyConnect,
                    onImportFiles = viewModel::importHistoryFiles,
                    onFinish = viewModel::completeOnboarding
                )
            }
        }
        return
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ReplayRoutes.HOME

    val monthlyDashboard by viewModel.monthlyDashboard.collectAsStateWithLifecycle()
    val todayListening by viewModel.todayListening.collectAsStateWithLifecycle()
    val currentlyPlaying by viewModel.currentlyPlaying.collectAsStateWithLifecycle()
    val isRefreshingNowPlaying by viewModel.isRefreshingNowPlaying.collectAsStateWithLifecycle()
    val historicalTopSnapshot by viewModel.historicalTopSnapshot.collectAsStateWithLifecycle()
    val isLoadingHistoricalTop by viewModel.isLoadingHistoricalTop.collectAsStateWithLifecycle()
    val aiInsightState by viewModel.aiInsightState.collectAsStateWithLifecycle()
    val discoverState by viewModel.discoverState.collectAsStateWithLifecycle()
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    val monthlyWrapped by viewModel.monthlyWrapped.collectAsStateWithLifecycle()
    val yearlyWrapped by viewModel.yearlyWrapped.collectAsStateWithLifecycle()
    val selectedYearMonth by viewModel.selectedYearMonth.collectAsStateWithLifecycle()
    val selectedYear by viewModel.selectedYear.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val lastSyncResult by viewModel.lastSyncResult.collectAsStateWithLifecycle()
    val realEventsCount by viewModel.realEventsCount.collectAsStateWithLifecycle()
    val activeSourceSummary by viewModel.allActiveEventsSummary.collectAsStateWithLifecycle()

    LaunchedEffect(preferences.isSpotifyConnected, preferences.isDemoMode) {
        if (preferences.isSpotifyConnected && !preferences.isDemoMode) {
            viewModel.refreshCurrentlyPlaying()
        }
    }

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail && currentRoute in primaryDestinations.map { it.route }) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        primaryDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.background,
                                    selectedTextColor = ElectricMint,
                                    indicatorColor = ElectricMint,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        primaryDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.background,
                                    selectedTextColor = ElectricMint,
                                    indicatorColor = ElectricMint,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ReplayRoutes.HOME,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                    ) {
                        composable(ReplayRoutes.HOME) {
                            HomeScreen(
                                stats = monthlyDashboard,
                                today = todayListening,
                                currentlyPlaying = currentlyPlaying,
                                isRefreshingNowPlaying = isRefreshingNowPlaying,
                                aiInsightState = aiInsightState,
                                preferences = preferences,
                                isSyncing = isSyncing,
                                onPreviousMonth = viewModel::previousMonth,
                                onNextMonth = viewModel::nextMonth,
                                onSyncSpotify = viewModel::syncSpotifyNow,
                                onRefreshNowPlaying = viewModel::refreshCurrentlyPlaying,
                                onGenerateAiInsight = { mode -> viewModel.generateAiInsight(mode) },
                                onAskAiQuestion = { q -> viewModel.generateAiInsight(com.example.services.AiInsightMode.LINER_NOTES, q) },
                                onSongClick = { trackKey ->
                                    navController.navigate(ReplayRoutes.songDetail(trackKey))
                                },
                                onExitDemoMode = { viewModel.setDemoMode(false) },
                                onEnableDemoMode = { viewModel.setDemoMode(true) },
                                onOpenSettings = { navigateToTab(ReplayRoutes.SETTINGS) },
                                onOpenWrapped = { navigateToTab(ReplayRoutes.WRAPPED) }
                            )
                        }

                        composable(ReplayRoutes.DISCOVER) {
                            DiscoverScreen(
                                state = discoverState,
                                preferences = preferences,
                                historicalTopSnapshot = historicalTopSnapshot,
                                isLoadingHistoricalTop = isLoadingHistoricalTop,
                                aiInsightState = aiInsightState,
                                onPreviousMonth = viewModel::previousMonth,
                                onNextMonth = viewModel::nextMonth,
                                onFetchSpotifyHistoricalTop = viewModel::fetchSpotifyHistoricalTop,
                                onGenerateAiInsight = { mode -> viewModel.generateAiInsight(mode) },
                                onAskAiQuestion = { q -> viewModel.generateAiInsight(com.example.services.AiInsightMode.LINER_NOTES, q) },
                                onSongClick = { trackKey ->
                                    navController.navigate(ReplayRoutes.songDetail(trackKey))
                                },
                                onExitDemoMode = { viewModel.setDemoMode(false) },
                                onEnableDemoMode = { viewModel.setDemoMode(true) },
                                onOpenSettings = { navigateToTab(ReplayRoutes.SETTINGS) }
                            )
                        }

                        composable(ReplayRoutes.HISTORY) {
                            HistoryScreen(
                                state = historyState,
                                preferences = preferences,
                                onQueryChange = viewModel::updateHistoryQuery,
                                onMonthSelected = viewModel::updateHistoryMonth,
                                onYearSelected = viewModel::updateHistoryYear,
                                onArtistSelected = viewModel::updateHistoryArtist,
                                onAlbumSelected = viewModel::updateHistoryAlbum,
                                onSourceSelected = viewModel::updateHistorySource,
                                onToggleSort = viewModel::toggleHistorySort,
                                onClearFilters = viewModel::clearHistoryFilters,
                                onSongClick = { trackKey ->
                                    navController.navigate(ReplayRoutes.songDetail(trackKey))
                                },
                                onExitDemoMode = { viewModel.setDemoMode(false) },
                                onEnableDemoMode = { viewModel.setDemoMode(true) },
                                onOpenSettings = { navigateToTab(ReplayRoutes.SETTINGS) }
                            )
                        }

                        composable(ReplayRoutes.WRAPPED) {
                            WrappedScreen(
                                monthlyDeck = monthlyWrapped,
                                yearlyDeck = yearlyWrapped,
                                selectedYearMonth = selectedYearMonth,
                                selectedYear = selectedYear,
                                preferences = preferences,
                                onPreviousMonth = viewModel::previousMonth,
                                onNextMonth = viewModel::nextMonth,
                                onSelectYear = viewModel::selectYear,
                                onSaveSlidePng = viewModel::saveWrappedSlidePng,
                                onShareSlidePng = viewModel::shareWrappedSlidePng,
                                onExitDemoMode = { viewModel.setDemoMode(false) },
                                onEnableDemoMode = { viewModel.setDemoMode(true) },
                                onOpenSettings = { navigateToTab(ReplayRoutes.SETTINGS) }
                            )
                        }

                        composable(ReplayRoutes.SETTINGS) {
                            SettingsScreen(
                                preferences = preferences,
                                realEventsCount = realEventsCount,
                                activeSourceSummary = activeSourceSummary,
                                isSyncing = isSyncing,
                                lastSyncResult = lastSyncResult,
                                importProgress = importProgress,
                                lastImportSummary = lastImportSummary,
                                onConnectSpotify = viewModel::startSpotifyConnect,
                                onSaveSpotifyConfig = viewModel::saveSpotifyConfig,
                                onSyncSpotify = viewModel::syncSpotifyNow,
                                onDisconnectSpotify = viewModel::disconnectSpotify,
                                onImportFiles = viewModel::importHistoryFiles,
                                onExportJsonUri = viewModel::exportHistoryJsonToUri,
                                onExportCsvUri = viewModel::exportAnalyticsCsvToUri,
                                onToggleDemoMode = viewModel::setDemoMode,
                                onThresholdChanged = viewModel::setQualifiedPlayThresholdSeconds,
                                onRemoveImportedData = viewModel::removeImportedData,
                                onClearAllData = viewModel::clearAllData
                            )
                        }

                        composable(
                            route = ReplayRoutes.SONG_DETAIL,
                            arguments = listOf(navArgument("trackKey") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val encodedKey = backStackEntry.arguments?.getString("trackKey").orEmpty()
                            val trackKey = Uri.decode(encodedKey)
                            val detailFlow = remember(trackKey) { viewModel.observeSongDetail(trackKey) }
                            val detail by detailFlow.collectAsStateWithLifecycle()
                            SongDetailScreen(
                                detail = detail,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
