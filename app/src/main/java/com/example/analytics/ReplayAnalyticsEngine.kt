package com.example.analytics

import com.example.data.model.EventSource
import com.example.data.model.ListeningEvent
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Pure Kotlin, timezone-aware analytics engine.
 * All statistics across Home, Discover, History, Intelligence, and Wrapped flow from here.
 */
object ReplayAnalyticsEngine {

    private const val SESSION_GAP_MS = 30 * 60 * 1000L // 30-minute gap starts a new listening session
    private val monthShortFmt = DateTimeFormatter.ofPattern("MMM yyyy")
    private val dayMonthFmt = DateTimeFormatter.ofPattern("MMM d")

    fun eventLocalDate(event: ListeningEvent, zoneId: ZoneId): LocalDate =
        Instant.ofEpochMilli(event.playedAtEpochMs).atZone(zoneId).toLocalDate()

    fun eventYearMonth(event: ListeningEvent, zoneId: ZoneId): YearMonth =
        YearMonth.from(eventLocalDate(event, zoneId))

    fun eventLocalHour(event: ListeningEvent, zoneId: ZoneId): Int =
        Instant.ofEpochMilli(event.playedAtEpochMs).atZone(zoneId).hour

    fun filterByMonth(
        allEvents: List<ListeningEvent>,
        yearMonth: YearMonth,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<ListeningEvent> {
        val startMs = yearMonth.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = yearMonth.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return allEvents.filter { it.playedAtEpochMs in startMs until endMs }
    }

    fun filterByYear(
        allEvents: List<ListeningEvent>,
        year: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<ListeningEvent> {
        val startMs = LocalDate.of(year, 1, 1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = LocalDate.of(year + 1, 1, 1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return allEvents.filter { it.playedAtEpochMs in startMs until endMs }
    }

    fun availableMonths(
        allEvents: List<ListeningEvent>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<YearMonth> {
        if (allEvents.isEmpty()) return listOf(YearMonth.now(zoneId))
        return allEvents.map { eventYearMonth(it, zoneId) }.distinct().sortedDescending()
    }

    fun availableYears(
        allEvents: List<ListeningEvent>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<Int> {
        if (allEvents.isEmpty()) return listOf(LocalDate.now(zoneId).year)
        return allEvents.map { eventLocalDate(it, zoneId).year }.distinct().sortedDescending()
    }

    fun computeDurationBreakdown(events: List<ListeningEvent>): DurationBreakdown {
        var exactMs = 0L
        var estimatedMs = 0L
        var exactCount = 0
        var estimatedCount = 0
        for (e in events) {
            if (e.durationIsExact) {
                exactMs += e.exactDurationMs
                exactCount++
            } else {
                estimatedMs += e.estimatedDurationMs
                estimatedCount++
            }
        }
        return DurationBreakdown(
            exactMs = exactMs,
            estimatedMs = estimatedMs,
            exactEventCount = exactCount,
            estimatedEventCount = estimatedCount
        )
    }

    fun computeSourceSummary(events: List<ListeningEvent>): DataSourceSummary {
        val imported = events.count { it.source == EventSource.IMPORTED_HISTORY }
        val api = events.count { it.source == EventSource.SPOTIFY_API }
        val duration = computeDurationBreakdown(events)
        val explanation = when (duration.confidence) {
            DataConfidence.EXACT ->
                "100% exact listening durations from imported Spotify streaming history (ms_played)."
            DataConfidence.ESTIMATED ->
                "Spotify Web API recently-played events only provide track length, not actual milliseconds listened. Durations are labelled as estimates."
            DataConfidence.MIXED ->
                "$imported exact imported plays + $api Spotify API estimated plays. Exact and estimated totals are tracked separately."
            DataConfidence.EMPTY ->
                "No listening records stored for this period yet."
        }
        return DataSourceSummary(
            importedCount = imported,
            apiCount = api,
            duration = duration,
            explanation = explanation
        )
    }

    fun computeStreaks(
        events: List<ListeningEvent>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        referenceDate: LocalDate = LocalDate.now(zoneId)
    ): StreakStats {
        if (events.isEmpty()) return StreakStats(0, 0, null, null)
        val activeDates = events.map { eventLocalDate(it, zoneId) }.distinct().sorted()
        if (activeDates.isEmpty()) return StreakStats(0, 0, null, null)

        var longest = 1
        var longestStart = activeDates.first()
        var longestEnd = activeDates.first()

        var runLength = 1
        var runStart = activeDates.first()

        for (i in 1 until activeDates.size) {
            val prev = activeDates[i - 1]
            val curr = activeDates[i]
            if (ChronoUnit.DAYS.between(prev, curr) == 1L) {
                runLength++
            } else {
                if (runLength > longest) {
                    longest = runLength
                    longestStart = runStart
                    longestEnd = prev
                }
                runLength = 1
                runStart = curr
            }
        }
        if (runLength > longest) {
            longest = runLength
            longestStart = runStart
            longestEnd = activeDates.last()
        }

        // Current streak: counts backward from today (or yesterday if user hasn't listened yet today)
        val activeSet = activeDates.toHashSet()
        val anchor = when {
            activeSet.contains(referenceDate) -> referenceDate
            activeSet.contains(referenceDate.minusDays(1)) -> referenceDate.minusDays(1)
            else -> null
        }
        var currentStreak = 0
        var cursor = anchor
        while (cursor != null && activeSet.contains(cursor)) {
            currentStreak++
            cursor = cursor.minusDays(1)
        }

        return StreakStats(
            currentStreakDays = currentStreak,
            longestStreakDays = longest,
            longestStreakStart = longestStart,
            longestStreakEnd = longestEnd
        )
    }

    fun computeMonthlyDashboard(
        allEvents: List<ListeningEvent>,
        yearMonth: YearMonth,
        thresholdMs: Long = 30_000L,
        zoneId: ZoneId = ZoneId.systemDefault(),
        referenceDate: LocalDate = LocalDate.now(zoneId)
    ): MonthlyDashboardStats {
        val monthEvents = filterByMonth(allEvents, yearMonth, zoneId)
        val duration = computeDurationBreakdown(monthEvents)
        val qualifiedPlays = monthEvents.count { it.isQualifiedPlay(thresholdMs) }
        val uniqueTracks = monthEvents.map { it.trackKey }.distinct().size
        val uniqueArtists = monthEvents.map { it.artistKey }.distinct().size
        val uniqueAlbums = monthEvents.map { it.albumKey }.distinct().size

        val daysInMonth = yearMonth.lengthOfMonth()
        val currentYm = YearMonth.from(referenceDate)
        val elapsedDays = when {
            yearMonth == currentYm -> referenceDate.dayOfMonth.coerceAtLeast(1)
            yearMonth.isAfter(currentYm) -> 1
            else -> daysInMonth
        }

        val eventsByDate = monthEvents.groupBy { eventLocalDate(it, zoneId) }
        val dailyActivity = (1..daysInMonth).map { day ->
            val date = yearMonth.atDay(day)
            val dayEvents = eventsByDate[date].orEmpty()
            var exactMs = 0L
            var estMs = 0L
            for (e in dayEvents) {
                if (e.durationIsExact) exactMs += e.exactDurationMs else estMs += e.estimatedDurationMs
            }
            DailyActivityPoint(
                date = date,
                playCount = dayEvents.size,
                exactMs = exactMs,
                estimatedMs = estMs
            )
        }

        val weeklyTrends = dailyActivity.chunked(7).mapIndexed { index, chunk ->
            val start = chunk.first().date
            val end = chunk.last().date
            WeeklyTrendPoint(
                weekLabel = "W${index + 1} (${start.dayOfMonth}-${end.dayOfMonth})",
                startDate = start,
                playCount = chunk.sumOf { it.playCount },
                totalMinutes = chunk.sumOf { it.totalMinutes }
            )
        }

        val hourlyDistribution = computeHourlyDistribution(monthEvents, zoneId)
        val weekdayWeekend = computeWeekdayWeekend(monthEvents, zoneId)

        val nonZeroDays = dailyActivity.filter { it.playCount > 0 }
        val mostActiveByPlays = nonZeroDays.maxWithOrNull(
            compareBy<DailyActivityPoint> { it.playCount }.thenBy { it.totalMs }
        )
        val longestListeningDay = nonZeroDays.maxWithOrNull(
            compareBy<DailyActivityPoint> { it.totalMs }.thenBy { it.playCount }
        )

        val streaks = computeStreaks(allEvents, zoneId, referenceDate)
        val topSongs = computeTrackRankings(monthEvents, thresholdMs, zoneId, limit = 5)
        val topArtists = computeArtistRankings(monthEvents, allEvents, thresholdMs, zoneId, limit = 5)
        val prevComparison = computeMonthOverMonthComparison(allEvents, yearMonth, zoneId)

        return MonthlyDashboardStats(
            yearMonth = yearMonth,
            totalPlayEvents = monthEvents.size,
            qualifiedPlays = qualifiedPlays,
            duration = duration,
            uniqueTracks = uniqueTracks,
            uniqueArtists = uniqueArtists,
            uniqueAlbums = uniqueAlbums,
            averageMinutesPerDay = duration.totalMinutes / elapsedDays.toDouble(),
            averagePlaysPerDay = monthEvents.size.toDouble() / elapsedDays.toDouble(),
            mostActiveDayByPlays = mostActiveByPlays,
            longestListeningDay = longestListeningDay,
            streaks = streaks,
            dailyActivity = dailyActivity,
            weeklyTrends = weeklyTrends,
            hourlyDistribution = hourlyDistribution,
            weekdayWeekend = weekdayWeekend,
            topFiveSongs = topSongs,
            topFiveArtists = topArtists,
            sourceSummary = computeSourceSummary(monthEvents),
            comparisonWithPrevious = prevComparison
        )
    }

    fun computeHourlyDistribution(
        events: List<ListeningEvent>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<HourlyPoint> {
        val counts = IntArray(24)
        val durations = LongArray(24)
        for (e in events) {
            val h = eventLocalHour(e, zoneId)
            counts[h]++
            durations[h] += e.displayDurationMs
        }
        return (0..23).map { hour ->
            HourlyPoint(
                hour = hour,
                playCount = counts[hour],
                totalMinutes = durations[hour] / 60_000.0
            )
        }
    }

    fun computeWeekdayWeekend(
        events: List<ListeningEvent>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WeekdayWeekendSplit {
        var wdPlays = 0
        var wePlays = 0
        var wdMs = 0L
        var weMs = 0L
        for (e in events) {
            val dow = eventLocalDate(e, zoneId).dayOfWeek.value
            if (dow >= 6) {
                wePlays++
                weMs += e.displayDurationMs
            } else {
                wdPlays++
                wdMs += e.displayDurationMs
            }
        }
        return WeekdayWeekendSplit(
            weekdayPlays = wdPlays,
            weekendPlays = wePlays,
            weekdayMinutes = wdMs / 60_000.0,
            weekendMinutes = weMs / 60_000.0
        )
    }

    fun computeTrackRankings(
        periodEvents: List<ListeningEvent>,
        thresholdMs: Long = 30_000L,
        zoneId: ZoneId = ZoneId.systemDefault(),
        limit: Int = 50
    ): List<TrackRanking> {
        if (periodEvents.isEmpty()) return emptyList()
        return periodEvents.groupBy { it.trackKey }
            .values
            .map { group ->
                val rep = group.firstOrNull { !it.albumArtUrl.isNullOrBlank() } ?: group.first()
                val duration = computeDurationBreakdown(group)
                val activeDays = group.map { eventLocalDate(it, zoneId) }.distinct().size
                TrackRanking(
                    rank = 0,
                    trackKey = rep.trackKey,
                    trackName = rep.trackName,
                    artistName = rep.artistName,
                    albumName = rep.albumName,
                    albumArtUrl = rep.albumArtUrl,
                    playCount = group.size,
                    qualifiedPlays = group.count { it.isQualifiedPlay(thresholdMs) },
                    exactDurationPlays = group.count { it.durationIsExact },
                    duration = duration,
                    firstPlayedMs = group.minOf { it.playedAtEpochMs },
                    lastPlayedMs = group.maxOf { it.playedAtEpochMs },
                    activeDaysCount = activeDays
                )
            }
            .sortedWith(
                compareByDescending<TrackRanking> { it.playCount }
                    .thenByDescending { it.duration.totalMs }
                    .thenBy { it.trackName.lowercase() }
            )
            .take(limit)
            .mapIndexed { idx, item -> item.copy(rank = idx + 1) }
    }

    fun computeArtistRankings(
        periodEvents: List<ListeningEvent>,
        allEvents: List<ListeningEvent> = periodEvents,
        thresholdMs: Long = 30_000L,
        zoneId: ZoneId = ZoneId.systemDefault(),
        limit: Int = 20
    ): List<ArtistRanking> {
        if (periodEvents.isEmpty()) return emptyList()
        val totalPeriodMs = periodEvents.sumOf { it.displayDurationMs }.coerceAtLeast(1L)
        val totalPeriodPlays = periodEvents.size.coerceAtLeast(1)
        val allByArtist = allEvents.groupBy { it.artistKey }

        return periodEvents.groupBy { it.artistKey }
            .values
            .map { group ->
                val rep = group.firstOrNull { !it.albumArtUrl.isNullOrBlank() } ?: group.first()
                val duration = computeDurationBreakdown(group)
                val fullArtistHistory = allByArtist[rep.artistKey].orEmpty().ifEmpty { group }
                val firstDiscovered = fullArtistHistory.minOf { it.playedAtEpochMs }
                val mostActiveMonth = fullArtistHistory
                    .groupBy { eventYearMonth(it, zoneId) }
                    .maxByOrNull { it.value.size }
                    ?.key
                val share = if (totalPeriodMs > 1L) {
                    (duration.totalMs.toDouble() / totalPeriodMs.toDouble()) * 100.0
                } else {
                    (group.size.toDouble() / totalPeriodPlays.toDouble()) * 100.0
                }
                ArtistRanking(
                    rank = 0,
                    artistKey = rep.artistKey,
                    artistName = rep.artistName,
                    albumArtUrl = rep.albumArtUrl,
                    playCount = group.size,
                    qualifiedPlays = group.count { it.isQualifiedPlay(thresholdMs) },
                    duration = duration,
                    uniqueTracksPlayed = group.map { it.trackKey }.distinct().size,
                    shareOfListeningPercent = share,
                    firstDiscoveredMs = firstDiscovered,
                    mostActiveMonth = mostActiveMonth
                )
            }
            .sortedWith(
                compareByDescending<ArtistRanking> { it.duration.totalMs }
                    .thenByDescending { it.playCount }
                    .thenBy { it.artistName.lowercase() }
            )
            .take(limit)
            .mapIndexed { idx, item -> item.copy(rank = idx + 1) }
    }

    fun computeAlbumRankings(
        periodEvents: List<ListeningEvent>,
        limit: Int = 30
    ): List<AlbumRanking> {
        if (periodEvents.isEmpty()) return emptyList()
        return periodEvents
            .filter { it.albumName.isNotBlank() }
            .groupBy { it.albumKey }
            .values
            .map { group ->
                val rep = group.firstOrNull { !it.albumArtUrl.isNullOrBlank() } ?: group.first()
                val sorted = group.sortedBy { it.playedAtEpochMs }
                var sessions = 1
                for (i in 1 until sorted.size) {
                    if (sorted[i].playedAtEpochMs - sorted[i - 1].playedAtEpochMs > SESSION_GAP_MS) {
                        sessions++
                    }
                }
                AlbumRanking(
                    rank = 0,
                    albumKey = rep.albumKey,
                    albumName = rep.albumName,
                    artistName = rep.artistName,
                    albumArtUrl = rep.albumArtUrl,
                    uniqueTracksPlayed = group.map { it.trackKey }.distinct().size,
                    playCount = group.size,
                    duration = computeDurationBreakdown(group),
                    listeningSessionsCount = sessions
                )
            }
            .sortedWith(
                compareByDescending<AlbumRanking> { it.duration.totalMs }
                    .thenByDescending { it.playCount }
            )
            .take(limit)
            .mapIndexed { idx, item -> item.copy(rank = idx + 1) }
    }

    fun computeDiscoveries(
        allEvents: List<ListeningEvent>,
        periodEvents: List<ListeningEvent>,
        periodStartMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DiscoveryReport {
        if (periodEvents.isEmpty()) {
            return DiscoveryReport(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        }
        val priorEvents = allEvents.filter { it.playedAtEpochMs < periodStartMs }
        val priorArtists = priorEvents.map { it.artistKey }.toHashSet()
        val priorTracks = priorEvents.map { it.trackKey }.toHashSet()

        val newArtistItems = periodEvents
            .filter { it.artistKey !in priorArtists }
            .groupBy { it.artistKey }
            .values
            .map { group ->
                val rep = group.first()
                val firstDate = eventLocalDate(group.minBy { it.playedAtEpochMs }, zoneId)
                DiscoveryItem(
                    title = rep.artistName,
                    subtitle = "${group.map { it.trackKey }.distinct().size} tracks explored",
                    playCountInPeriod = group.size,
                    badgeText = "FIRST TIME",
                    detailText = "Discovered ${firstDate.format(dayMonthFmt)}"
                )
            }
            .sortedByDescending { it.playCountInPeriod }
            .take(15)

        val newTrackItems = periodEvents
            .filter { it.trackKey !in priorTracks }
            .groupBy { it.trackKey }
            .values
            .map { group ->
                val rep = group.first()
                val firstDate = eventLocalDate(group.minBy { it.playedAtEpochMs }, zoneId)
                DiscoveryItem(
                    title = rep.trackName,
                    subtitle = rep.artistName,
                    trackKey = rep.trackKey,
                    playCountInPeriod = group.size,
                    badgeText = "NEW TRACK",
                    detailText = "First spin ${firstDate.format(dayMonthFmt)}"
                )
            }
            .sortedByDescending { it.playCountInPeriod }
            .take(20)

        // Songs not played in the previous 3 months (~90 days) prior to periodStartMs
        val threeMonthsBeforeStartMs = Instant.ofEpochMilli(periodStartMs)
            .atZone(zoneId)
            .minusMonths(3)
            .toInstant()
            .toEpochMilli()

        val priorByTrack = priorEvents.groupBy { it.trackKey }
        val dormantReturningSongs = periodEvents
            .groupBy { it.trackKey }
            .values
            .mapNotNull { group ->
                val rep = group.first()
                val earlierPlays = priorByTrack[rep.trackKey].orEmpty()
                if (earlierPlays.isEmpty()) return@mapNotNull null
                val lastPriorMs = earlierPlays.maxOf { it.playedAtEpochMs }
                if (lastPriorMs >= threeMonthsBeforeStartMs) return@mapNotNull null
                val gapDays = ChronoUnit.DAYS.between(
                    Instant.ofEpochMilli(lastPriorMs).atZone(zoneId).toLocalDate(),
                    Instant.ofEpochMilli(group.minOf { it.playedAtEpochMs }).atZone(zoneId).toLocalDate()
                )
                DiscoveryItem(
                    title = rep.trackName,
                    subtitle = rep.artistName,
                    trackKey = rep.trackKey,
                    playCountInPeriod = group.size,
                    badgeText = "COMEBACK",
                    detailText = "Returned after $gapDays days quiet"
                )
            }
            .sortedByDescending { it.playCountInPeriod }
            .take(15)

        val priorByArtist = priorEvents.groupBy { it.artistKey }
        val returningFavouriteArtists = periodEvents
            .groupBy { it.artistKey }
            .values
            .mapNotNull { group ->
                val rep = group.first()
                val earlier = priorByArtist[rep.artistKey].orEmpty()
                if (earlier.size < 3) return@mapNotNull null
                val lastPriorMs = earlier.maxOf { it.playedAtEpochMs }
                if (lastPriorMs >= threeMonthsBeforeStartMs) return@mapNotNull null
                val gapDays = ChronoUnit.DAYS.between(
                    Instant.ofEpochMilli(lastPriorMs).atZone(zoneId).toLocalDate(),
                    Instant.ofEpochMilli(group.minOf { it.playedAtEpochMs }).atZone(zoneId).toLocalDate()
                )
                DiscoveryItem(
                    title = rep.artistName,
                    subtitle = "${earlier.size} prior plays before break",
                    playCountInPeriod = group.size,
                    badgeText = "RETURNING",
                    detailText = "Back after $gapDays days"
                )
            }
            .sortedByDescending { it.playCountInPeriod }
            .take(10)

        return DiscoveryReport(
            newArtists = newArtistItems,
            newTracks = newTrackItems,
            firstTimeArtistsInPeriod = newArtistItems,
            dormantReturningSongs = dormantReturningSongs,
            returningFavouriteArtists = returningFavouriteArtists
        )
    }

    fun computeMonthOverMonthComparison(
        allEvents: List<ListeningEvent>,
        yearMonth: YearMonth,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): PeriodComparison? {
        val prevYm = yearMonth.minusMonths(1)
        val curr = filterByMonth(allEvents, yearMonth, zoneId)
        val prev = filterByMonth(allEvents, prevYm, zoneId)
        if (prev.isEmpty() && curr.isEmpty()) return null

        val currMin = computeDurationBreakdown(curr).totalMinutes
        val prevMin = computeDurationBreakdown(prev).totalMinutes
        val playsDelta = if (prev.isNotEmpty()) ((curr.size - prev.size).toDouble() / prev.size) * 100.0 else null
        val minsDelta = if (prevMin > 0.1) ((currMin - prevMin) / prevMin) * 100.0 else null

        return PeriodComparison(
            previousPeriodLabel = prevYm.format(monthShortFmt),
            previousPlays = prev.size,
            currentPlays = curr.size,
            previousMinutes = prevMin,
            currentMinutes = currMin,
            playsDeltaPercent = playsDelta,
            minutesDeltaPercent = minsDelta,
            uniqueArtistsDelta = curr.map { it.artistKey }.distinct().size - prev.map { it.artistKey }.distinct().size,
            uniqueTracksDelta = curr.map { it.trackKey }.distinct().size - prev.map { it.trackKey }.distinct().size
        )
    }

    fun computeYearOverYearComparison(
        allEvents: List<ListeningEvent>,
        year: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): PeriodComparison? {
        val curr = filterByYear(allEvents, year, zoneId)
        val prev = filterByYear(allEvents, year - 1, zoneId)
        if (prev.isEmpty()) return null
        val currMin = computeDurationBreakdown(curr).totalMinutes
        val prevMin = computeDurationBreakdown(prev).totalMinutes
        return PeriodComparison(
            previousPeriodLabel = "${year - 1}",
            previousPlays = prev.size,
            currentPlays = curr.size,
            previousMinutes = prevMin,
            currentMinutes = currMin,
            playsDeltaPercent = ((curr.size - prev.size).toDouble() / prev.size) * 100.0,
            minutesDeltaPercent = if (prevMin > 0.1) ((currMin - prevMin) / prevMin) * 100.0 else null,
            uniqueArtistsDelta = curr.map { it.artistKey }.distinct().size - prev.map { it.artistKey }.distinct().size,
            uniqueTracksDelta = curr.map { it.trackKey }.distinct().size - prev.map { it.trackKey }.distinct().size
        )
    }

    fun computeListeningIntelligence(
        allEvents: List<ListeningEvent>,
        periodEvents: List<ListeningEvent>,
        periodStartMs: Long,
        thresholdMs: Long = 30_000L,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ListeningIntelligenceReport {
        val hourly = computeHourlyDistribution(periodEvents, zoneId)
        val weekdayWeekend = computeWeekdayWeekend(periodEvents, zoneId)

        var morningMin = 0.0; var afternoonMin = 0.0; var eveningMin = 0.0; var nightMin = 0.0
        var morningPlays = 0; var afternoonPlays = 0; var eveningPlays = 0; var nightPlays = 0
        for (h in hourly) {
            when (h.hour) {
                in 5..11 -> { morningMin += h.totalMinutes; morningPlays += h.playCount }
                in 12..16 -> { afternoonMin += h.totalMinutes; afternoonPlays += h.playCount }
                in 17..21 -> { eveningMin += h.totalMinutes; eveningPlays += h.playCount }
                else -> { nightMin += h.totalMinutes; nightPlays += h.playCount }
            }
        }
        val activeDays = periodEvents.map { eventLocalDate(it, zoneId) }.distinct().size.coerceAtLeast(1)
        val totalMin = computeDurationBreakdown(periodEvents).totalMinutes
        val mostActiveHours = hourly.filter { it.playCount > 0 }
            .sortedByDescending { it.playCount }
            .take(3)
            .map { it.hour }

        val behaviour = ListeningBehaviourStats(
            timeOfDay = TimeOfDayBreakdown(
                morningMinutes = morningMin,
                afternoonMinutes = afternoonMin,
                eveningMinutes = eveningMin,
                nightMinutes = nightMin,
                morningPlays = morningPlays,
                afternoonPlays = afternoonPlays,
                eveningPlays = eveningPlays,
                nightPlays = nightPlays
            ),
            hourlyDistribution = hourly,
            weekdayWeekend = weekdayWeekend,
            mostActiveHours = mostActiveHours,
            averageDailyMinutes = totalMin / activeDays.toDouble()
        )

        // Musical Identity
        val totalPlays = periodEvents.size.coerceAtLeast(1)
        val artistRankings = computeArtistRankings(periodEvents, allEvents, thresholdMs, zoneId, limit = 50)
        val top3ArtistShare = artistRankings.take(3).sumOf { it.shareOfListeningPercent }

        val priorEvents = allEvents.filter { it.playedAtEpochMs < periodStartMs }
        val priorTrackKeys = priorEvents.map { it.trackKey }.toHashSet()
        val newMusicPlays = if (priorEvents.isEmpty()) 0 else periodEvents.count { it.trackKey !in priorTrackKeys }
        val newMusicShare = if (priorEvents.isEmpty()) 0.0 else (newMusicPlays.toDouble() / totalPlays) * 100.0
        val familiarShare = (100.0 - newMusicShare).coerceIn(0.0, 100.0)

        val uniqueTracksCount = periodEvents.map { it.trackKey }.distinct().size
        val repeatedPlays = (periodEvents.size - uniqueTracksCount).coerceAtLeast(0)
        val repeatRatePercent = (repeatedPlays.toDouble() / totalPlays) * 100.0

        // Shannon entropy over artist play shares normalized to 0..100
        val artistGroups = periodEvents.groupBy { it.artistKey }
        val diversityScore = if (artistGroups.size <= 1) {
            0
        } else {
            val entropy = artistGroups.values.sumOf { grp ->
                val p = grp.size.toDouble() / totalPlays
                if (p > 0.0) -p * ln(p) else 0.0
            }
            val maxEntropy = ln(artistGroups.size.toDouble())
            val evenness = if (maxEntropy > 0.0) entropy / maxEntropy else 0.0
            val breadthFactor = (artistGroups.size.toDouble() / 18.0).coerceIn(0.2, 1.0)
            (evenness * breadthFactor * 100.0).roundToInt().coerceIn(0, 100)
        }

        val monthlyShifts = buildMonthlyArtistShifts(allEvents, zoneId)
        val concentrationLabel = when {
            top3ArtistShare >= 65.0 -> "Deep Devotion (Top 3 artists = ${top3ArtistShare.roundToInt()}%)"
            top3ArtistShare >= 40.0 -> "Balanced Rotation (Top 3 artists = ${top3ArtistShare.roundToInt()}%)"
            else -> "Wide Spectrum (Top 3 artists = ${top3ArtistShare.roundToInt()}%)"
        }

        val identity = MusicalIdentityStats(
            artistLoyaltyPercent = top3ArtistShare.coerceIn(0.0, 100.0),
            musicDiscoveryRatePercent = newMusicShare.coerceIn(0.0, 100.0),
            repeatListeningPercent = repeatRatePercent.coerceIn(0.0, 100.0),
            musicalDiversityScore = diversityScore,
            musicalDiversityRule = "Calculated by REPLAY using normalized Shannon entropy across artist play distribution weighted by artist breadth (0–100).",
            newMusicSharePercent = newMusicShare.coerceIn(0.0, 100.0),
            familiarMusicSharePercent = familiarShare,
            topArtistConcentrationLabel = concentrationLabel,
            monthlyArtistShifts = monthlyShifts
        )

        // Musical Trends: compare recent half/period vs earlier baseline
        val trends = computeMusicalTrends(allEvents, periodEvents, periodStartMs, zoneId)
        val personality = derivePersonality(behaviour, identity, periodEvents.size)

        return ListeningIntelligenceReport(
            behaviour = behaviour,
            identity = identity,
            trends = trends,
            personality = personality
        )
    }

    private fun buildMonthlyArtistShifts(
        allEvents: List<ListeningEvent>,
        zoneId: ZoneId
    ): List<String> {
        val byMonth = allEvents.groupBy { eventYearMonth(it, zoneId) }
            .toSortedMap()
        val recentMonths = byMonth.entries.toList().takeLast(6)
        return recentMonths.map { (ym, events) ->
            val topArtist = events.groupBy { it.artistName }.maxByOrNull { it.value.size }
            val name = topArtist?.key ?: "—"
            val count = topArtist?.value?.size ?: 0
            "${ym.format(monthShortFmt)}: $name ($count plays)"
        }
    }

    private fun computeMusicalTrends(
        allEvents: List<ListeningEvent>,
        periodEvents: List<ListeningEvent>,
        periodStartMs: Long,
        zoneId: ZoneId
    ): MusicalTrendsStats {
        val priorWindowStart = Instant.ofEpochMilli(periodStartMs)
            .atZone(zoneId)
            .minusMonths(3)
            .toInstant()
            .toEpochMilli()
        val priorWindowEvents = allEvents.filter { it.playedAtEpochMs in priorWindowStart until periodStartMs }

        val currByArtist = periodEvents.groupBy { it.artistKey }
        val prevByArtist = priorWindowEvents.groupBy { it.artistKey }

        val rising = currByArtist.mapNotNull { (key, currList) ->
            val prevMonthlyAvg = (prevByArtist[key]?.size ?: 0) / 3.0
            val diff = currList.size - prevMonthlyAvg
            if (currList.size >= 3 && diff >= 2.0) {
                val label = if (prevMonthlyAvg < 0.5) {
                    "New surge (${currList.size} plays)"
                } else {
                    "+${(((currList.size - prevMonthlyAvg) / prevMonthlyAvg) * 100.0).roundToInt()}% vs 3-mo avg"
                }
                ArtistTrendItem(
                    artistName = currList.first().artistName,
                    previousPlays = prevMonthlyAvg.roundToInt(),
                    currentPlays = currList.size,
                    changeSummary = label
                )
            } else null
        }.sortedByDescending { it.currentPlays - it.previousPlays }.take(6)

        val fading = prevByArtist.mapNotNull { (key, prevList) ->
            val prevMonthlyAvg = prevList.size / 3.0
            val currCount = currByArtist[key]?.size ?: 0
            if (prevMonthlyAvg >= 2.0 && currCount < prevMonthlyAvg * 0.5) {
                ArtistTrendItem(
                    artistName = prevList.first().artistName,
                    previousPlays = prevMonthlyAvg.roundToInt(),
                    currentPlays = currCount,
                    changeSummary = if (currCount == 0) "Absent this period" else "Down from ~${prevMonthlyAvg.roundToInt()}/mo"
                )
            } else null
        }.sortedByDescending { it.previousPlays - it.currentPlays }.take(6)

        val discoveries = computeDiscoveries(allEvents, periodEvents, periodStartMs, zoneId)

        val yearlyPatterns = allEvents
            .groupBy { eventYearMonth(it, zoneId) }
            .toSortedMap()
            .entries
            .toList()
            .takeLast(12)
            .map { (ym, evs) ->
                YearlyPatternPoint(
                    yearMonth = ym,
                    playCount = evs.size,
                    totalMinutes = computeDurationBreakdown(evs).totalMinutes,
                    topArtistName = evs.groupBy { it.artistName }.maxByOrNull { it.value.size }?.key
                )
            }

        val shiftSummary = when {
            rising.isNotEmpty() && fading.isNotEmpty() ->
                "Your rotation is shifting toward ${rising.first().artistName} while ${fading.first().artistName} has stepped back."
            rising.isNotEmpty() ->
                "${rising.first().artistName} is your fastest-climbing obsession right now."
            else ->
                "Your core artist lineup has stayed remarkably steady across recent months."
        }

        return MusicalTrendsStats(
            risingArtists = rising,
            fadingArtists = fading,
            returningSongs = discoveries.dormantReturningSongs,
            yearlyPatterns = yearlyPatterns,
            preferenceShiftSummary = shiftSummary
        )
    }

    fun derivePersonality(
        behaviour: ListeningBehaviourStats,
        identity: MusicalIdentityStats,
        totalPlays: Int
    ): ListeningPersonality {
        if (totalPlays == 0) {
            return ListeningPersonality(
                label = "Blank Vinyl",
                tagline = "Your sonic fingerprint awaits its first spins.",
                ruleExplanation = "Import Spotify history or sync recently played tracks to unlock your listening personality.",
                keyMetric = "0 plays",
                accentIndex = 0
            )
        }
        val tod = behaviour.timeOfDay
        val totalTodPlays = (tod.morningPlays + tod.afternoonPlays + tod.eveningPlays + tod.nightPlays).coerceAtLeast(1)
        val nightRatio = tod.nightPlays.toDouble() / totalTodPlays
        val morningRatio = tod.morningPlays.toDouble() / totalTodPlays

        return when {
            nightRatio >= 0.30 -> ListeningPersonality(
                label = "Midnight Frequency",
                tagline = "Your best listening happens after the city goes quiet.",
                ruleExplanation = "Rule: Awarded when at least 30% of plays occur between 10 PM and 5 AM (yours: ${(nightRatio * 100).roundToInt()}%).",
                keyMetric = "${(nightRatio * 100).roundToInt()}% late-night plays",
                accentIndex = 1
            )
            identity.repeatListeningPercent >= 62.0 && identity.artistLoyaltyPercent >= 45.0 -> ListeningPersonality(
                label = "Obsessive Archivist",
                tagline = "When a track locks in, you run it until every note is memorized.",
                ruleExplanation = "Rule: Awarded when repeat listening >= 62% and top-3 artist loyalty >= 45% (yours: ${identity.repeatListeningPercent.roundToInt()}% repeat, ${identity.artistLoyaltyPercent.roundToInt()}% loyalty).",
                keyMetric = "${identity.repeatListeningPercent.roundToInt()}% repeat rate",
                accentIndex = 2
            )
            identity.musicalDiversityScore >= 72 || identity.musicDiscoveryRatePercent >= 35.0 -> ListeningPersonality(
                label = "Sonic Cartographer",
                tagline = "Always hunting new horizons and wide artist palettes.",
                ruleExplanation = "Rule: Awarded when diversity score >= 72/100 or new-music share >= 35% (yours: ${identity.musicalDiversityScore}/100 diversity, ${identity.musicDiscoveryRatePercent.roundToInt()}% new).",
                keyMetric = "${identity.musicalDiversityScore}/100 diversity",
                accentIndex = 0
            )
            morningRatio >= 0.30 -> ListeningPersonality(
                label = "Daybreak Ritualist",
                tagline = "You set the tempo of your day before noon.",
                ruleExplanation = "Rule: Awarded when at least 30% of plays happen between 5 AM and 12 PM (yours: ${(morningRatio * 100).roundToInt()}%).",
                keyMetric = "${(morningRatio * 100).roundToInt()}% morning plays",
                accentIndex = 3
            )
            behaviour.weekdayWeekend.weekendSharePercent >= 40.0 -> ListeningPersonality(
                label = "Weekend Headliner",
                tagline = "Your speakers come alive when the workweek ends.",
                ruleExplanation = "Rule: Awarded when >= 40% of listening time lands on Saturday & Sunday (yours: ${behaviour.weekdayWeekend.weekendSharePercent.roundToInt()}%).",
                keyMetric = "${behaviour.weekdayWeekend.weekendSharePercent.roundToInt()}% weekend share",
                accentIndex = 2
            )
            else -> ListeningPersonality(
                label = "Velvet Curator",
                tagline = "A refined equilibrium between loyal staples and fresh spins.",
                ruleExplanation = "Rule: Awarded for balanced time-of-day rhythm, ${identity.musicalDiversityScore}/100 diversity, and ${identity.artistLoyaltyPercent.roundToInt()}% top-3 artist loyalty.",
                keyMetric = "${identity.musicalDiversityScore}/100 diversity",
                accentIndex = 0
            )
        }
    }

    fun computeSongDetail(
        allEvents: List<ListeningEvent>,
        trackKey: String,
        thresholdMs: Long = 30_000L,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): SongDetailStats? {
        val matching = allEvents.filter { it.trackKey == trackKey }
            .sortedByDescending { it.playedAtEpochMs }
        if (matching.isEmpty()) return null

        val rep = matching.firstOrNull { !it.albumArtUrl.isNullOrBlank() } ?: matching.first()
        val monthly = matching.groupBy { eventYearMonth(it, zoneId) }
            .toSortedMap()
            .map { (ym, list) ->
                SongMonthlyPoint(
                    yearMonth = ym,
                    playCount = list.size,
                    totalMinutes = computeDurationBreakdown(list).totalMinutes
                )
            }

        return SongDetailStats(
            trackKey = trackKey,
            trackName = rep.trackName,
            artistName = rep.artistName,
            albumName = rep.albumName,
            albumArtUrl = rep.albumArtUrl,
            totalPlayEvents = matching.size,
            qualifiedPlays = matching.count { it.isQualifiedPlay(thresholdMs) },
            duration = computeDurationBreakdown(matching),
            firstPlayedMs = matching.minOf { it.playedAtEpochMs },
            lastPlayedMs = matching.maxOf { it.playedAtEpochMs },
            monthlyBreakdown = monthly,
            playsChronologicalDesc = matching
        )
    }

    fun groupHistoryByDay(
        events: List<ListeningEvent>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        ascending: Boolean = false
    ): List<DailyHistoryGroup> {
        if (events.isEmpty()) return emptyList()
        val grouped = events.groupBy { eventLocalDate(it, zoneId) }
        val sortedDates = if (ascending) grouped.keys.sorted() else grouped.keys.sortedDescending()
        return sortedDates.map { date ->
            val dayEvents = grouped[date].orEmpty().let { list ->
                if (ascending) list.sortedBy { it.playedAtEpochMs } else list.sortedByDescending { it.playedAtEpochMs }
            }
            val repeated = dayEvents.groupBy { it.trackKey }
                .filter { it.value.size > 1 }
                .keys
            DailyHistoryGroup(
                date = date,
                playCount = dayEvents.size,
                duration = computeDurationBreakdown(dayEvents),
                events = dayEvents,
                repeatedTrackKeys = repeated
            )
        }
    }

    fun computeTodayListening(
        allEvents: List<ListeningEvent>,
        thresholdMs: Long = 30_000L,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): TodayListeningStats {
        val startMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val todayEvents = allEvents
            .filter { it.playedAtEpochMs in startMs until endMs }
            .sortedByDescending { it.playedAtEpochMs }

        val topTrackGroup = todayEvents.groupBy { it.trackKey }.values.maxByOrNull { it.size }
        val topArtist = todayEvents.groupBy { it.artistName }.maxByOrNull { it.value.size }?.key

        return TodayListeningStats(
            date = today,
            playCount = todayEvents.size,
            qualifiedPlays = todayEvents.count { it.isQualifiedPlay(thresholdMs) },
            duration = computeDurationBreakdown(todayEvents),
            uniqueTracks = todayEvents.map { it.trackKey }.distinct().size,
            uniqueArtists = todayEvents.map { it.artistKey }.distinct().size,
            topTrackName = topTrackGroup?.firstOrNull()?.trackName,
            topTrackKey = topTrackGroup?.firstOrNull()?.trackKey,
            topArtistName = topArtist,
            recentTodayEvents = todayEvents.take(8)
        )
    }
}

