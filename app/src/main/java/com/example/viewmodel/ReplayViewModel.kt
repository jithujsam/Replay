package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.analytics.AlbumRanking
import com.example.analytics.ArtistRanking
import com.example.analytics.DailyHistoryGroup
import com.example.analytics.DataSourceSummary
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
import com.example.data.cloud.ReplayFirestoreRepository
import com.example.data.demo.DemoDatasetGenerator
import com.example.data.local.ListeningStorageAdapter
import com.example.data.local.PreferencesStore
import com.example.data.local.ReplayDatabase
import com.example.data.local.RoomListeningStorageAdapter
import com.example.data.model.AppPreferences
import com.example.data.model.EventSource
import com.example.data.model.ListeningEvent
import com.example.services.CurrentlyPlayingState
import com.example.services.ExportService
import com.example.services.HistoryImportService
import com.example.services.ImportProgress
import com.example.services.ImportSummary
import com.example.services.SpotifyApiService
import com.example.services.SpotifyHistoricalTopSnapshot
import com.example.services.SpotifyPkceAuthService
import com.example.services.SpotifySyncResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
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

data class CloudSyncStatus(
    val isConnected: Boolean = false,
    val isSyncingToCloud: Boolean = false,
    val cloudEventsCount: Int = 0,
    val lastCloudSyncMs: Long = 0L,
    val errorMessage: String? = null
)

sealed interface UiEvent {
    data class ShowMessage(val message: String, val isError: Boolean = false) : UiEvent
    data class LaunchBrowserAuth(val uri: Uri) : UiEvent
    data class ShareImageUri(val uri: Uri, val title: String) : UiEvent
}

class ReplayViewModel(
    private val appContext: Context,
    private val firestoreRepo: ReplayFirestoreRepository,
    val currentUserId: String,
    val userDisplayName: String
) : ViewModel() {

    private val database = ReplayDatabase.getInstance(appContext)
    private val storageAdapter: ListeningStorageAdapter =
        RoomListeningStorageAdapter(database.listeningEventDao())
    private val preferencesStore = PreferencesStore(appContext)
    private val authService = SpotifyPkceAuthService(preferencesStore)
    private val spotifyApi = SpotifyApiService(authService, preferencesStore, storageAdapter)
    private val importService = HistoryImportService(storageAdapter)

    // Strictly isolated deterministic demo dataset — never stored in Room or Firebase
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

    private val _cloudSyncStatus = MutableStateFlow(CloudSyncStatus())
    val cloudSyncStatus: StateFlow<CloudSyncStatus> = _cloudSyncStatus.asStateFlow()

    private val _cloudLivePlayback = MutableStateFlow<CurrentlyPlayingState?>(null)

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
    private val _liveTickOffsetMs = MutableStateFlow(0L)
    private val _isRefreshingNowPlaying = MutableStateFlow(false)
    val isRefreshingNowPlaying: StateFlow<Boolean> = _isRefreshingNowPlaying.asStateFlow()

    val currentlyPlaying: StateFlow<CurrentlyPlayingState?> = combine(
        _liveCurrentlyPlaying,
        _cloudLivePlayback,
        _liveTickOffsetMs,
        preferences
    ) { live, cloudLive, tickMs, prefs ->
        val base = if (prefs.isDemoMode) {
            CurrentlyPlayingState(
                isPlaying = true,
                trackName = "Midnight Telemetry",
                artistName = "Solstice Radio",
                albumName = "Neon Frequencies",
                albumArtUrl = null,
                spotifyTrackUri = "spotify:track:demo001",
                progressMs = 128_000L,
                durationMs = 224_000L,
                fetchedAtMs = System.currentTimeMillis(),
                isDemo = true
            )
        } else {
            live ?: cloudLive
        }
        base?.let { state ->
            if (state.isPlaying && state.durationMs > 0L) {
                val advanced = (state.progressMs + tickMs) % state.durationMs
                state.copy(progressMs = advanced)
            } else {
                state
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _historicalTopSnapshot = MutableStateFlow<SpotifyHistoricalTopSnapshot?>(null)
    val historicalTopSnapshot: StateFlow<SpotifyHistoricalTopSnapshot?> = _historicalTopSnapshot.asStateFlow()

    private val _isLoadingHistoricalTop = MutableStateFlow(false)
    val isLoadingHistoricalTop: StateFlow<Boolean> = _isLoadingHistoricalTop.asStateFlow()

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

    val allActiveEventsSummary: StateFlow<DataSourceSummary> = activeEvents
        .map { ReplayAnalyticsEngine.computeSourceSummary(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            ReplayAnalyticsEngine.computeSourceSummary(emptyList())
        )

    init {
        if (currentUserId.isNotBlank()) {
            initializeCloudSync()
        }
        startLivePollingLoop()
        startLiveProgressTicker()
    }

    private fun initializeCloudSync() {
        // Ensure user cloud profile document exists
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = preferences.value
            firestoreRepo.upsertUserProfile(
                userId = currentUserId,
                displayName = userDisplayName,
                spotifyDisplayName = prefs.spotifyDisplayName.takeIf { it.isNotBlank() },
                spotifyUserId = prefs.spotifyUserId.takeIf { it.isNotBlank() },
                qualifiedPlayThresholdMs = prefs.qualifiedPlayThresholdMs,
                lastSyncedAtMs = prefs.lastSyncedAtMs.takeIf { it > 0L },
                totalSyncedEvents = realEventsCount.value.toLong()
            )
        }

        // Realtime Firestore listener: user profile preferences
        viewModelScope.launch {
            firestoreRepo.observeUserProfile(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Profile sync warning", fsErr ?: error)
                }
                .collect { profile ->
                    if (profile != null) {
                        _cloudSyncStatus.update { it.copy(isConnected = true, errorMessage = null) }
                        if (profile.qualifiedPlayThresholdMs in 5_000L..180_000L &&
                            profile.qualifiedPlayThresholdMs != preferences.value.qualifiedPlayThresholdMs
                        ) {
                            preferencesStore.setQualifiedPlayThresholdMs(profile.qualifiedPlayThresholdMs)
                        }
                    }
                }
        }

        // Realtime Firestore listener: cloud listening events -> hydrate local Room mirror live
        viewModelScope.launch {
            firestoreRepo.observeListeningEvents(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val root = fsErr ?: error
                    _cloudSyncStatus.update {
                        it.copy(errorMessage = root.localizedMessage ?: "Cloud sync paused")
                    }
                }
                .collect { cloudEvents ->
                    _cloudSyncStatus.update {
                        it.copy(
                            isConnected = true,
                            cloudEventsCount = cloudEvents.size,
                            lastCloudSyncMs = System.currentTimeMillis(),
                            errorMessage = null
                        )
                    }
                    if (cloudEvents.isNotEmpty()) {
                        storageAdapter.mergeAndStoreEvents(cloudEvents)
                    }
                }
        }

        // Realtime Firestore listener: live Now Playing state across devices
        viewModelScope.launch {
            firestoreRepo.observeLivePlaybackState(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Live playback listener warning", fsErr ?: error)
                }
                .collect { cloudLive ->
                    _cloudLivePlayback.value = cloudLive
                }
        }
    }

    /**
     * Keeps Now Playing & Recently Played continuously live while Spotify is connected.
     */
    private fun startLivePollingLoop() {
        viewModelScope.launch {
            var tickCounter = 0
            while (isActive) {
                val prefs = preferences.value
                if (prefs.isSpotifyConnected && !prefs.isDemoMode) {
                    val nowPlayingRes = spotifyApi.fetchCurrentlyPlaying()
                    nowPlayingRes.onSuccess { state ->
                        _liveCurrentlyPlaying.value = state
                        _liveTickOffsetMs.value = 0L
                        if (state != null && currentUserId.isNotBlank()) {
                            firestoreRepo.upsertLivePlaybackState(currentUserId, state)
                        }
                    }
                    // Every 4th cycle (~60s), also pull recently played & sync to Firebase
                    if (tickCounter % 4 == 0 && !_isSyncing.value) {
                        val syncRes = spotifyApi.syncRecentlyPlayed()
                        syncRes.onSuccess { sync ->
                            _lastSyncResult.value = sync
                            if (sync.insertedCount > 0 || sync.upgradedCount > 0) {
                                pushRecentLocalEventsToCloud(limit = 100)
                            }
                        }
                    }
                    tickCounter++
                }
                delay(15_000L)
            }
        }
    }

    /**
     * Smooth 1-second live elapsed timer for the currently playing track bar.
     */
    private fun startLiveProgressTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                val current = currentlyPlaying.value
                if (current != null && current.isPlaying && current.durationMs > 0L) {
                    _liveTickOffsetMs.update { it + 1_000L }
                }
            }
        }
    }

    private fun pushRecentLocalEventsToCloud(limit: Int = 500) {
        if (currentUserId.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            _cloudSyncStatus.update { it.copy(isSyncingToCloud = true) }
            val localEvents = storageAdapter.getAllRealEventsSnapshot()
            val result = firestoreRepo.syncListeningEvents(currentUserId, localEvents, maxEventsToSync = limit)
            result.onSuccess {
                val prefs = preferences.value
                firestoreRepo.upsertUserProfile(
                    userId = currentUserId,
                    displayName = userDisplayName,
                    spotifyDisplayName = prefs.spotifyDisplayName.takeIf { it.isNotBlank() },
                    spotifyUserId = prefs.spotifyUserId.takeIf { it.isNotBlank() },
                    qualifiedPlayThresholdMs = prefs.qualifiedPlayThresholdMs,
                    lastSyncedAtMs = System.currentTimeMillis(),
                    totalSyncedEvents = localEvents.size.toLong()
                )
                _cloudSyncStatus.update {
                    it.copy(
                        isConnected = true,
                        isSyncingToCloud = false,
                        lastCloudSyncMs = System.currentTimeMillis(),
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _cloudSyncStatus.update {
                    it.copy(
                        isSyncingToCloud = false,
                        errorMessage = err.localizedMessage ?: "Cloud backup failed"
                    )
                }
            }
        }
    }

    fun backupAllToCloud() {
        if (currentUserId.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            _cloudSyncStatus.update { it.copy(isSyncingToCloud = true) }
            val localEvents = storageAdapter.getAllRealEventsSnapshot()
            val res = firestoreRepo.syncListeningEvents(currentUserId, localEvents, maxEventsToSync = 1000)
            _cloudSyncStatus.update { it.copy(isSyncingToCloud = false) }
            res.onSuccess { count ->
                _uiEvents.tryEmit(
                    UiEvent.ShowMessage(
                        if (count > 0) "Backed up $count listening records to Firebase Firestore."
                        else "Firebase cloud archive is already up to date."
                    )
                )
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.localizedMessage ?: "Firebase backup failed.", isError = true))
            }
        }
    }

    fun observeSongDetail(trackKey: String): StateFlow<SongDetailStats?> = combine(
        activeEvents,
        preferences
    ) { events, prefs ->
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

    // Period navigation
    fun previousMonth() {
        _selectedYearMonth.update { it.minusMonths(1) }
    }

    fun nextMonth() {
        val current = YearMonth.now()
        _selectedYearMonth.update { ym ->
            if (ym < current) ym.plusMonths(1) else ym
        }
    }

    fun selectYear(year: Int) {
        _selectedYear.value = year
    }

    // History filters
    fun updateHistoryQuery(query: String) {
        _historyFilter.update { it.copy(query = query) }
    }

    fun updateHistoryMonth(ym: YearMonth?) {
        _historyFilter.update { it.copy(selectedMonth = ym) }
    }

    fun updateHistoryYear(year: Int?) {
        _historyFilter.update { it.copy(selectedYear = year) }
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

    // Onboarding & Demo Mode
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
                _uiEvents.tryEmit(UiEvent.ShowMessage("Demo Mode enabled (sample data isolated from Firebase & real history)."))
            } else {
                _uiEvents.tryEmit(UiEvent.ShowMessage("Switched to Live Data Mode."))
            }
        }
    }

    fun setQualifiedPlayThresholdSeconds(seconds: Int) {
        val clampedMs = (seconds.coerceIn(5, 180)) * 1000L
        viewModelScope.launch {
            preferencesStore.setQualifiedPlayThresholdMs(clampedMs)
            if (currentUserId.isNotBlank()) {
                firestoreRepo.upsertUserProfile(
                    userId = currentUserId,
                    displayName = userDisplayName,
                    qualifiedPlayThresholdMs = clampedMs
                )
            }
        }
    }

    // Spotify OAuth PKCE
    fun saveSpotifyConfig(clientId: String, redirectUri: String) {
        viewModelScope.launch {
            preferencesStore.saveSpotifyConfig(clientId, redirectUri)
            _uiEvents.tryEmit(UiEvent.ShowMessage("Spotify configuration saved."))
        }
    }

    fun startSpotifyConnect(clientId: String, redirectUri: String) {
        viewModelScope.launch {
            val res = authService.prepareAuthorizationUri(clientId, redirectUri)
            res.onSuccess { authUri ->
                _uiEvents.tryEmit(UiEvent.LaunchBrowserAuth(authUri))
            }.onFailure { err ->
                _uiEvents.tryEmit(
                    UiEvent.ShowMessage(err.message ?: "Enter your Spotify Client ID first.", isError = true)
                )
            }
        }
    }

    fun handleSpotifyAuthRedirect(uri: Uri) {
        viewModelScope.launch {
            val res = authService.handleAuthCallback(uri)
            res.onSuccess {
                val profileRes = spotifyApi.fetchCurrentProfile()
                val name = profileRes.getOrNull()?.displayName ?: "Spotify"
                preferencesStore.setDemoMode(false)
                preferencesStore.setOnboardingCompleted(true)
                _uiEvents.tryEmit(UiEvent.ShowMessage("Connected to $name! Syncing live playback & history..."))
                syncSpotifyNow()
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.message ?: "Spotify authorization failed.", isError = true))
            }
        }
    }

    fun refreshCurrentlyPlaying() {
        if (_isRefreshingNowPlaying.value) return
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
                _liveTickOffsetMs.value = 0L
                if (state != null && currentUserId.isNotBlank()) {
                    firestoreRepo.upsertLivePlaybackState(currentUserId, state)
                }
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
                pushRecentLocalEventsToCloud(limit = 200)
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
            _liveCurrentlyPlaying.value = null
            _uiEvents.tryEmit(UiEvent.ShowMessage("Disconnected Spotify account. Saved Firebase & local history remain intact."))
        }
    }

    // Historical JSON Import
    fun importHistoryFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _lastImportSummary.value = null
            val summary = importService.importUris(appContext, uris) { progress ->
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
                pushRecentLocalEventsToCloud(limit = 500)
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
            val res = ExportService.writeTextToUri(appContext, uri, payload)
            res.onSuccess {
                _uiEvents.tryEmit(UiEvent.ShowMessage("Exported ${realEvents.size} records to JSON."))
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.message ?: "JSON export failed.", isError = true))
            }
        }
    }

    fun exportAnalyticsCsvToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val events = if (preferences.value.isDemoMode) demoEvents else storageAdapter.getAllRealEventsSnapshot()
            val csv = ExportService.buildAnalyticsCsv(events, preferences.value.qualifiedPlayThresholdMs)
            val res = ExportService.writeTextToUri(appContext, uri, csv)
            res.onSuccess {
                _uiEvents.tryEmit(UiEvent.ShowMessage("Exported REPLAY analytics summary to CSV."))
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.message ?: "CSV export failed.", isError = true))
            }
        }
    }

    fun saveWrappedSlidePng(slide: WrappedSlide, periodLabel: String) {
        viewModelScope.launch {
            val res = ExportService.saveWrappedSlideToGallery(appContext, slide, periodLabel)
            res.onSuccess { msg ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(msg))
            }.onFailure { err ->
                _uiEvents.tryEmit(UiEvent.ShowMessage(err.message ?: "Could not save PNG.", isError = true))
            }
        }
    }

    fun shareWrappedSlidePng(slide: WrappedSlide, periodLabel: String) {
        viewModelScope.launch {
            val res = ExportService.createShareableWrappedSlideUri(appContext, slide, periodLabel)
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
            if (currentUserId.isNotBlank()) {
                firestoreRepo.clearCloudListeningEvents(currentUserId, EventSource.IMPORTED_HISTORY)
            }
            _lastImportSummary.value = null
            _uiEvents.tryEmit(UiEvent.ShowMessage("Removed $removed imported records from local & Firebase storage."))
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            val removed = storageAdapter.clearAllRealEvents()
            if (currentUserId.isNotBlank()) {
                firestoreRepo.clearCloudListeningEvents(currentUserId, null)
            }
            preferencesStore.disconnectSpotify()
            preferencesStore.clearAllAppData()
            _lastImportSummary.value = null
            _lastSyncResult.value = null
            _liveCurrentlyPlaying.value = null
            _uiEvents.tryEmit(UiEvent.ShowMessage("Cleared $removed listening records from local & Firebase storage."))
        }
    }

    companion object {
        private const val TAG = "ReplayViewModel"
    }
}
