package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.analytics.AlbumRanking
import com.example.analytics.ArtistRanking
import com.example.analytics.DailyHistoryGroup
import com.example.analytics.DiscoveryReport
import com.example.analytics.ListeningIntelligenceReport
import com.example.analytics.MonthlyDashboardStats
import com.example.analytics.ReplayAnalyticsEngine
import com.example.analytics.SongDetailStats
import com.example.analytics.TodayListeningStats
import com.example.analytics.TrackRanking
import com.example.analytics.WrappedDeck
import com.example.analytics.WrappedEngine
import com.example.analytics.WrappedSlide
import com.example.data.demo.DemoDatasetGenerator
import com.example.data.local.ListeningStorageAdapter
import com.example.data.local.PreferencesStore
import com.example.data.local.ReplayDatabase
import com.example.data.local.RoomListeningStorageAdapter
import com.example.data.model.AppPreferences
import com.example.data.model.ListeningEvent
import com.example.services.AiInsightMode
import com.example.services.AiInsightResponse
import com.example.services.CurrentlyPlayingState
import com.example.services.ExportService
import com.example.services.HistoryImportService
import com.example.services.ImportProgress
import com.example.services.ImportSummary
import com.example.services.OpenRouterAiService
import com.example.services.SpotifyApiService
import com.example.services.SpotifyHistoricalTopSnapshot
import com.example.services.SpotifyPkceAuthService
import com.example.services.SpotifySyncResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class DiscoverUiState(
    val yearMonth: YearMonth,
    val topSongs: List<TrackRanking>,
    val mostReplayedSong: TrackRanking?,
    val mostConsistentSong: TrackRanking?,
    val topArtists: List<ArtistRanking>,
    val topAlbums: List<AlbumRanking>,
    val discoveries: DiscoveryReport,
    val intelligence: ListeningIntelligenceReport
)

data class HistoryFilterState(
    val query: String = "",
    val selectedMonth: YearMonth? = null,
    val selectedYear: Int? = null,
    val selectedArtist: String? = null,
    val selectedAlbum: String? = null,
    val selectedSource: String? = null,
    val sortAscending: Boolean = false
)

data class HistoryUiState(
    val filter: HistoryFilterState,
    val groups: List<DailyHistoryGroup>,
    val totalMatchingEvents: Int,
    val availableArtists: List<String>,
    val availableAlbums: List<String>,
    val availableMonths: List<YearMonth>,
    val availableYears: List<Int>
)

data class AiInsightUiState(
    val isConfigured: Boolean = false,
    val isLoading: Boolean = false,
    val activeMode: AiInsightMode = AiInsightMode.LINER_NOTES,
    val response: AiInsightResponse? = null,
    val errorMessage: String? = null
)

sealed interface UiEvent {
    data class ShowMessage(val message: String, val isError: Boolean = false) : UiEvent
    data class LaunchBrowserAuth(val uri: Uri) : UiEvent
    data class ShareImageUri(val uri: Uri, val title: String) : UiEvent
}

class ReplayViewModel(application: Application) : AndroidViewModel(application) {

    private val database = ReplayDatabase.getInstance(application)
    private val storageAdapter: ListeningStorageAdapter =
        RoomListeningStorageAdapter(database.listeningEventDao())
    private val preferencesStore = PreferencesStore(application)
    private val authService = SpotifyPkceAuthService(preferencesStore)
    private val spotifyApi = SpotifyApiService(authService, preferencesStore, storageAdapter)
    private val importService = HistoryImportService(storageAdapter)
    private val openRouterAi = OpenRouterAiService()

    // Strictly isolated deterministic demo dataset — never stored in Room or mixed with real events
    private val demoEvents: List<ListeningEvent> by lazy {
        DemoDatasetGenerator.generate(LocalDate.now(), ZoneId.systemDefault())
    }

    val preferences: StateFlow<AppPreferences> = preferencesStore.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppPreferences()
    )

    val realEventsCount: StateFlow<Int> = database.listeningEventDao().observeTotalCount().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    private val activeEvents: StateFlow<List<ListeningEvent>> = combine(
        storageAdapter.observeAllRealEvents(),
        preferences
    ) { realEvents, prefs ->
        if (prefs.isDemoMode) demoEvents else realEvents
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _selectedYearMonth = MutableStateFlow(YearMonth.now())
    val selectedYearMonth: StateFlow<YearMonth> = _selectedYearMonth.asStateFlow()

    private val _selectedYear = MutableStateFlow(LocalDate.now().year)
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()

    private val _historyFilter = MutableStateFlow(HistoryFilterState())
    val historyFilter: StateFlow<HistoryFilterState> = _historyFilter.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncResult = MutableStateFlow<SpotifySyncResult?>(null)
    val lastSyncResult: StateFlow<SpotifySyncResult?> = _lastSyncResult.asStateFlow()

    private val _importProgress = MutableStateFlow<ImportProgress?>(null)
    val importProgress: StateFlow<ImportProgress?> = _importProgress.asStateFlow()

    private val _lastImportSummary = MutableStateFlow<ImportSummary?>(null)
    val lastImportSummary: StateFlow<ImportSummary?> = _lastImportSummary.asStateFlow()

    private val _liveCurrentlyPlaying = MutableStateFlow<CurrentlyPlayingState?>(null)
    private val _isRefreshingNowPlaying = MutableStateFlow(false)
    val isRefreshingNowPlaying: StateFlow<Boolean> = _isRefreshingNowPlaying.asStateFlow()

    val currentlyPlaying: StateFlow<CurrentlyPlayingState?> = combine(
        _liveCurrentlyPlaying,
        preferences
    ) { live, prefs ->
        if (prefs.isDemoMode) {
            CurrentlyPlayingState(
                isPlaying = true,
                trackName = "Midnight Telemetry",
                artistName = "Solstice Radio",
                albumName = "Neon Frequencies",
                albumArtUrl = null,
                spotifyTrackUri = "spotify:track:demo001",
                progressMs = 138_000L,
                durationMs = 224_000L,
                fetchedAtMs = System.currentTimeMillis(),
                isDemo = true
            )
        } else {
            live
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _historicalTopSnapshot = MutableStateFlow<SpotifyHistoricalTopSnapshot?>(null)
    val historicalTopSnapshot: StateFlow<SpotifyHistoricalTopSnapshot?> = _historicalTopSnapshot.asStateFlow()

    private val _isLoadingHistoricalTop = MutableStateFlow(false)
    val isLoadingHistoricalTop: StateFlow<Boolean> = _isLoadingHistoricalTop.asStateFlow()

    private val _aiInsightState = MutableStateFlow(
        AiInsightUiState(isConfigured = openRouterAi.isConfigured())
    )
    val aiInsightState: StateFlow<AiInsightUiState> = _aiInsightState.asStateFlow()

    private val _uiEvents = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val uiEvents: SharedFlow<UiEvent> = _uiEvents.asSharedFlow()

    val todayListening: StateFlow<TodayListeningStats> = combine(
        activeEvents,
        preferences
    ) { events, prefs ->
        ReplayAnalyticsEngine.computeTodayListening(
            allEvents = events,
            thresholdMs = prefs.qualifiedPlayThresholdMs,
            zoneId = ZoneId.systemDefault()
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ReplayAnalyticsEngine.computeTodayListening(emptyList())
    )

    val availableMonths: StateFlow<List<YearMonth>> = activeEvents
        .map { ReplayAnalyticsEngine.availableMonths(it, ZoneId.systemDefault()) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf(YearMonth.now()))

    val availableYears: StateFlow<List<Int>> = activeEvents
        .map { ReplayAnalyticsEngine.availableYears(it, ZoneId.systemDefault()) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf(LocalDate.now().year))

    val monthlyDashboard: StateFlow<MonthlyDashboardStats> = combine(
        activeEvents,
        selectedYearMonth,
        preferences
    ) { events, ym, prefs ->
        ReplayAnalyticsEngine.computeMonthlyDashboard(
            allEvents = events,
            yearMonth = ym,
            thresholdMs = prefs.qualifiedPlayThresholdMs,
            zoneId = ZoneId.systemDefault()
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ReplayAnalyticsEngine.computeMonthlyDashboard(emptyList(), YearMonth.now())
    )

    val discoverState: StateFlow<DiscoverUiState> = combine(
        activeEvents,
        selectedYearMonth,
        preferences
    ) { events, ym, prefs ->
        val zone = ZoneId.systemDefault()
        val monthEvents = ReplayAnalyticsEngine.filterByMonth(events, ym, zone)
        val periodStartMs = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val topSongs = ReplayAnalyticsEngine.computeTrackRankings(
            monthEvents, prefs.qualifiedPlayThresholdMs, zone, limit = 50
        )
        val mostReplayed = topSongs.maxByOrNull { it.playCount }
        val mostConsistent = topSongs.maxWithOrNull(
            compareBy<TrackRanking> { it.activeDaysCount }.thenBy { it.playCount }
        )
        val topArtists = ReplayAnalyticsEngine.computeArtistRankings(
            monthEvents, events, prefs.qualifiedPlayThresholdMs, zone, limit = 20
        )
        val topAlbums = ReplayAnalyticsEngine.computeAlbumRankings(monthEvents, limit = 30)
        val discoveries = ReplayAnalyticsEngine.computeDiscoveries(events, monthEvents, periodStartMs, zone)
        val intelligence = ReplayAnalyticsEngine.computeListeningIntelligence(
            events, monthEvents, periodStartMs, prefs.qualifiedPlayThresholdMs, zone
        )
        DiscoverUiState(
            yearMonth = ym,
            topSongs = topSongs,
            mostReplayedSong = mostReplayed,
            mostConsistentSong = mostConsistent,
            topArtists = topArtists,
            topAlbums = topAlbums,
            discoveries = discoveries,
            intelligence = intelligence
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DiscoverUiState(
            yearMonth = YearMonth.now(),
            topSongs = emptyList(),
            mostReplayedSong = null,
            mostConsistentSong = null,
            topArtists = emptyList(),
            topAlbums = emptyList(),
            discoveries = DiscoveryReport(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()),
            intelligence = ReplayAnalyticsEngine.computeListeningIntelligence(emptyList(), emptyList(), 0L)
        )
    )

    val historyState: StateFlow<HistoryUiState> = combine(
        activeEvents,
        historyFilter
    ) { events, filter ->
        val zone = ZoneId.systemDefault()
        val query = filter.query.trim().lowercase()
        val filtered = events.filter { ev ->
            val ym = ReplayAnalyticsEngine.eventYearMonth(ev, zone)
            val matchesQuery = query.isEmpty() ||
                ev.trackName.lowercase().contains(query) ||
                ev.artistName.lowercase().contains(query) ||
                ev.albumName.lowercase().contains(query)
            val matchesMonth = filter.selectedMonth == null || ym == filter.selectedMonth
            val matchesYear = filter.selectedYear == null || ym.year == filter.selectedYear
            val matchesArtist = filter.selectedArtist == null || ev.artistName.equals(filter.selectedArtist, ignoreCase = true)
            val matchesAlbum = filter.selectedAlbum == null || ev.albumName.equals(filter.selectedAlbum, ignoreCase = true)
            val matchesSource = filter.selectedSource == null || ev.source == filter.selectedSource
            matchesQuery && matchesMonth && matchesYear && matchesArtist && matchesAlbum && matchesSource
        }

        val groups = ReplayAnalyticsEngine.groupHistoryByDay(
            events = filtered,
            zoneId = zone,
            ascending = filter.sortAscending
        )

        val topArtistsForFilter = events.groupBy { it.artistName }
            .entries.sortedByDescending { it.value.size }.take(30).map { it.key }
        val topAlbumsForFilter = events.filter { it.albumName.isNotBlank() }
            .groupBy { it.albumName }
            .entries.sortedByDescending { it.value.size }.take(30).map { it.key }

        HistoryUiState(
            filter = filter,
            groups = groups,
            totalMatchingEvents = filtered.size,
            availableArtists = topArtistsForFilter,
            availableAlbums = topAlbumsForFilter,
            availableMonths = ReplayAnalyticsEngine.availableMonths(events, zone),
            availableYears = ReplayAnalyticsEngine.availableYears(events, zone)
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HistoryUiState(
            filter = HistoryFilterState(),
            groups = emptyList(),
            totalMatchingEvents = 0,
            availableArtists = emptyList(),
            availableAlbums = emptyList(),
            availableMonths = emptyList(),
            availableYears = emptyList()
        )
    )

    val monthlyWrapped: StateFlow<WrappedDeck> = combine(
        activeEvents,
        selectedYearMonth,
        preferences
    ) { events, ym, prefs ->
        WrappedEngine.buildMonthlyWrapped(
            allEvents = events,
            yearMonth = ym,
            thresholdMs = prefs.qualifiedPlayThresholdMs,
            zoneId = ZoneId.systemDefault()
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = WrappedEngine.buildMonthlyWrapped(emptyList(), YearMonth.now())
    )

    val yearlyWrapped: StateFlow<WrappedDeck> = combine(
        activeEvents,
        selectedYear,
        preferences
    ) { events, year, prefs ->
        WrappedEngine.buildYearlyWrapped(
            allEvents = events,
            year = year,
            thresholdMs = prefs.qualifiedPlayThresholdMs,
            zoneId = ZoneId.systemDefault()
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = WrappedEngine.buildYearlyWrapped(emptyList(), LocalDate.now().year)
    )

    val allActiveEventsSummary = activeEvents.map {
        ReplayAnalyticsEngine.computeSourceSummary(it)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ReplayAnalyticsEngine.computeSourceSummary(emptyList())
    )

    fun observeSongDetail(trackKey: String): StateFlow<SongDetailStats?> {
        return combine(activeEvents, preferences) { events, prefs ->
            ReplayAnalyticsEngine.computeSongDetail(
                allEvents = events,
                trackKey = trackKey,
                thresholdMs = prefs.qualifiedPlayThresholdMs,
                zoneId = ZoneId.systemDefault()
            )
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )
    }

    // Period navigation
    fun previousMonth() {
        _selectedYearMonth.update { it.minusMonths(1) }
    }

    fun nextMonth() {
        _selectedYearMonth.update { it.plusMonths(1) }
    }

    fun selectMonth(yearMonth: YearMonth) {
        _selectedYearMonth.value = yearMonth
    }

    fun selectYear(year: Int) {
        _selectedYear.value = year
    }

    // History filter mutations
    fun updateHistoryQuery(query: String) {
        _historyFilter.update { it.copy(query = query) }
    }

    fun updateHistoryMonth(ym: YearMonth?) {
        _historyFilter.update { it.copy(selectedMonth = ym, selectedYear = if (ym != null) null else it.selectedYear) }
    }

    fun updateHistoryYear(year: Int?) {
        _historyFilter.update { it.copy(selectedYear = year, selectedMonth = if (year != null) null else it.selectedMonth) }
    }

    fun updateHistoryArtist(artist: String?) {
        _historyFilter.update { it.copy(selectedArtist = artist) }
    }

    fun updateHistoryAlbum(album: String?) {
        _historyFilter.update { it.copy(selectedAlbum = album) }
    }

    fun updateHistorySource(source: String?) {
        _historyFilter.update { it.copy(selectedSource = source) }
    }

    fun toggleHistorySort() {
        _historyFilter.update { it.copy(sortAscending = !it.sortAscending) }
    }

    fun clearHistoryFilters() {
        _historyFilter.value = HistoryFilterState()
    }

    // Onboarding & Mode controls
    fun completeOnboarding(enableDemoMode: Boolean) {
        viewModelScope.launch {
            preferencesStore.setDemoMode(enableDemoMode)
            preferencesStore.setOnboardingCompleted(true)
            if (enableDemoMode) {
                _selectedYearMonth.value = YearMonth.now()
                _selectedYear.value = LocalDate.now().year
            }
        }
    }

    fun setDemoMode(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setDemoMode(enabled)
            if (enabled) {
                _selectedYearMonth.value = YearMonth.now()
                _selectedYear.value = LocalDate.now().year
                _uiEvents.tryEmit(UiEvent.ShowMessage("Demo Mode enabled — exploring isolated sample listening history."))
            } else {
                val real = storageAdapter.getAllRealEventsSnapshot()
                val latestRealMonth = ReplayAnalyticsEngine.availableMonths(real).firstOrNull()
                if (latestRealMonth != null && real.isNotEmpty()) {
                    _selectedYearMonth.value = latestRealMonth
                    _selectedYear.value = latestRealMonth.year
                }
                _uiEvents.tryEmit(UiEvent.ShowMessage("Switched to your real local listening records."))
            }
        }
    }

    fun setQualifiedPlayThresholdSeconds(seconds: Int) {
        viewModelScope.launch {
            preferencesStore.setQualifiedPlayThresholdMs(seconds * 1000L)
        }
    }

    // Spotify OAuth PKCE & Sync
    fun saveSpotifyConfig(clientId: String, redirectUri: String) {
        viewModelScope.launch {
            preferencesStore.saveSpotifyConfig(clientId, redirectUri)
            _uiEvents.tryEmit(UiEvent.ShowMessage("Spotify configuration saved locally."))
        }
    }

    fun startSpotifyConnect(clientId: String, redirectUri: String) {
        viewModelScope.launch {
            val result = authService.prepareAuthorizationUri(clientId, redirectUri)
            result.onSuccess { uri ->
                _uiEvents.tryEmit(UiEvent.LaunchBrowserAuth(uri))
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.message ?: "Invalid Spotify configuration.", isError = true))
            }
        }
    }

    fun handleSpotifyAuthRedirect(uri: Uri) {
        viewModelScope.launch {
            _isSyncing.value = true
            val tokenRes = authService.handleAuthCallback(uri)
            if (tokenRes.isFailure) {
                _isSyncing.value = false
                _uiEvents.tryEmit(
                    UiEvent.ShowMessage(tokenRes.exceptionOrNull()?.message ?: "Spotify login failed.", isError = true)
                )
                return@launch
            }
            val profileRes = spotifyApi.fetchCurrentProfile()
            val name = profileRes.getOrNull()?.displayName ?: "Spotify"
            preferencesStore.setDemoMode(false)
            _uiEvents.tryEmit(UiEvent.ShowMessage("Connected to $name! Syncing recently played tracks..."))
            val syncRes = spotifyApi.syncRecentlyPlayed()
            refreshCurrentlyPlaying()
            _isSyncing.value = false
            syncRes.onSuccess { sync ->
                _lastSyncResult.value = sync
                _uiEvents.tryEmit(UiEvent.ShowMessage(sync.note))
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.message ?: "Initial sync failed.", isError = true))
            }
        }
    }

    fun refreshCurrentlyPlaying() {
        if (preferences.value.isDemoMode) return
        if (!preferences.value.isSpotifyConnected) {
            _liveCurrentlyPlaying.value = null
            return
        }
        viewModelScope.launch {
            _isRefreshingNowPlaying.value = true
            val res = spotifyApi.fetchCurrentlyPlaying()
            _isRefreshingNowPlaying.value = false
            res.onSuccess { state ->
                _liveCurrentlyPlaying.value = state
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.message ?: "Could not check Now Playing.", isError = true))
            }
        }
    }

    fun fetchSpotifyHistoricalTop(timeRange: String = "long_term") {
        viewModelScope.launch {
            _isLoadingHistoricalTop.value = true
            val res = spotifyApi.fetchHistoricalTopSnapshot(timeRange)
            _isLoadingHistoricalTop.value = false
            res.onSuccess { snapshot ->
                _historicalTopSnapshot.value = snapshot
                _uiEvents.tryEmit(UiEvent.ShowMessage("Loaded Spotify ${snapshot.label} top tracks & artists."))
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.message ?: "Could not load Spotify top history.", isError = true))
            }
        }
    }

    fun generateAiInsight(mode: AiInsightMode, customQuestion: String? = null) {
        if (_aiInsightState.value.isLoading) return
        val monthly = monthlyDashboard.value
        val today = todayListening.value
        val intel = discoverState.value.intelligence
        if (monthly.totalPlayEvents == 0 && today.playCount == 0) {
            _uiEvents.tryEmit(UiEvent.ShowMessage("Import listening history or enable Demo Mode first so AI can analyze real stats.", isError = true))
            return
        }
        viewModelScope.launch {
            _aiInsightState.update {
                it.copy(
                    isLoading = true,
                    activeMode = mode,
                    errorMessage = null
                )
            }
            val result = openRouterAi.generateListeningInsight(
                mode = mode,
                monthly = monthly,
                today = today,
                intelligence = intel,
                customQuestion = customQuestion
            )
            result.onSuccess { response ->
                _aiInsightState.update {
                    it.copy(isLoading = false, response = response, errorMessage = null)
                }
            }.onFailure { err ->
                val msg = err.message ?: "AI insight request failed."
                _aiInsightState.update {
                    it.copy(isLoading = false, errorMessage = msg)
                }
                _uiEvents.tryEmit(UiEvent.ShowMessage(msg, isError = true))
            }
        }
    }

    fun syncSpotifyNow() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            refreshCurrentlyPlaying()
            val result = spotifyApi.syncRecentlyPlayed()
            _isSyncing.value = false
            result.onSuccess { sync ->
                _lastSyncResult.value = sync
                if (preferences.value.isDemoMode) {
                    preferencesStore.setDemoMode(false)
                }
                _uiEvents.tryEmit(UiEvent.ShowMessage(sync.note))
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.message ?: "Spotify sync failed.", isError = true))
            }
        }
    }

    fun disconnectSpotify() {
        viewModelScope.launch {
            preferencesStore.disconnectSpotify()
            _lastSyncResult.value = null
            _uiEvents.tryEmit(UiEvent.ShowMessage("Disconnected Spotify account. Local history remains intact."))
        }
    }

    // Historical JSON Import
    fun importHistoryFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _lastImportSummary.value = null
            val summary = importService.importUris(getApplication(), uris) { progress ->
                _importProgress.value = progress
            }
            _importProgress.value = null
            _lastImportSummary.value = summary
            if (summary.insertedCount > 0 || summary.upgradedCount > 0) {
                preferencesStore.setDemoMode(false)
                val allReal = storageAdapter.getAllRealEventsSnapshot()
                ReplayAnalyticsEngine.availableMonths(allReal).firstOrNull()?.let { latest ->
                    _selectedYearMonth.value = latest
                    _selectedYear.value = latest.year
                }
            }
            val msg = buildString {
                append("Imported ${summary.insertedCount} plays")
                if (summary.upgradedCount > 0) append(", upgraded ${summary.upgradedCount} API plays to exact")
                if (summary.duplicateCount > 0) append(", ${summary.duplicateCount} duplicates skipped")
                if (summary.failedRecords.isNotEmpty()) append(", ${summary.failedRecords.size} failed")
            }
            _uiEvents.tryEmit(UiEvent.ShowMessage(msg, isError = summary.insertedCount == 0 && summary.failedRecords.isNotEmpty()))
        }
    }

    // Exports
    fun exportHistoryJsonToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val realEvents = storageAdapter.getAllRealEventsSnapshot()
            val payload = ExportService.buildHistoryJson(realEvents)
            val res = ExportService.writeTextToUri(getApplication(), uri, payload)
            res.onSuccess {
                _uiEvents.tryEmit(UiEvent.ShowMessage("Exported ${realEvents.size} local records to JSON."))
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.message ?: "JSON export failed.", isError = true))
            }
        }
    }

    fun exportAnalyticsCsvToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val events = if (preferences.value.isDemoMode) demoEvents else storageAdapter.getAllRealEventsSnapshot()
            val csv = ExportService.buildAnalyticsCsv(events, preferences.value.qualifiedPlayThresholdMs)
            val res = ExportService.writeTextToUri(getApplication(), uri, csv)
            res.onSuccess {
                _uiEvents.tryEmit(UiEvent.ShowMessage("Exported REPLAY analytics summary to CSV."))
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.message ?: "CSV export failed.", isError = true))
            }
        }
    }

    fun saveWrappedSlidePng(slide: WrappedSlide, periodLabel: String) {
        viewModelScope.launch {
            val res = ExportService.saveWrappedSlideToGallery(getApplication(), slide, periodLabel)
            res.onSuccess { msg ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(msg))
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.message ?: "Could not save PNG.", isError = true))
            }
        }
    }

    fun shareWrappedSlidePng(slide: WrappedSlide, periodLabel: String) {
        viewModelScope.launch {
            val res = ExportService.createShareableWrappedSlideUri(getApplication(), slide, periodLabel)
            res.onSuccess { uri ->
                _uiEvents.tryEmit(UiEvent.ShareImageUri(uri, "REPLAY — $periodLabel (${slide.headline})"))
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.message ?: "Could not prepare slide image.", isError = true))
            }
        }
    }

    // Data Management
    fun removeImportedData() {
        viewModelScope.launch {
            val removed = storageAdapter.removeImportedEvents()
            _lastImportSummary.value = null
            _uiEvents.tryEmit(UiEvent.ShowMessage("Removed $removed imported historical records."))
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            val removed = storageAdapter.clearAllRealEvents()
            preferencesStore.disconnectSpotify()
            preferencesStore.clearAllAppData()
            _lastImportSummary.value = null
            _lastSyncResult.value = null
            _uiEvents.tryEmit(UiEvent.ShowMessage("Cleared $removed local listening records and reset settings."))
        }
    }
}
