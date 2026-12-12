package com.example.analytics

import com.example.data.model.ListeningEvent
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Generates the complete 12-slide interactive Wrapped story deck and 9 Creative Awards
 * for any single Month or full Year, grounded strictly in stored listening records.
 */
object WrappedEngine {

    private val monthTitleFmt = DateTimeFormatter.ofPattern("MMMM yyyy")
    private val dayDisplayFmt = DateTimeFormatter.ofPattern("EEE, MMM d")

    fun buildMonthlyWrapped(
        allEvents: List<ListeningEvent>,
        yearMonth: YearMonth,
        thresholdMs: Long = 30_000L,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WrappedDeck {
        val periodEvents = ReplayAnalyticsEngine.filterByMonth(allEvents, yearMonth, zoneId)
        val periodStartMs = yearMonth.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val comparison = ReplayAnalyticsEngine.computeMonthOverMonthComparison(allEvents, yearMonth, zoneId)
        return buildDeck(
            periodLabel = yearMonth.format(monthTitleFmt),
            shortScopeWord = "Month",
            isYearly = false,
            allEvents = allEvents,
            periodEvents = periodEvents,
            periodStartMs = periodStartMs,
            comparison = comparison,
            thresholdMs = thresholdMs,
            zoneId = zoneId
        )
    }

    fun buildYearlyWrapped(
        allEvents: List<ListeningEvent>,
        year: Int,
        thresholdMs: Long = 30_000L,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WrappedDeck {
        val periodEvents = ReplayAnalyticsEngine.filterByYear(allEvents, year, zoneId)
        val periodStartMs = LocalDate.of(year, 1, 1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val comparison = ReplayAnalyticsEngine.computeYearOverYearComparison(allEvents, year, zoneId)
        return buildDeck(
            periodLabel = "$year",
            shortScopeWord = "Year",
            isYearly = true,
            allEvents = allEvents,
            periodEvents = periodEvents,
            periodStartMs = periodStartMs,
            comparison = comparison,
            thresholdMs = thresholdMs,
            zoneId = zoneId
        )
    }

    private fun buildDeck(
        periodLabel: String,
        shortScopeWord: String,
        isYearly: Boolean,
        allEvents: List<ListeningEvent>,
        periodEvents: List<ListeningEvent>,
        periodStartMs: Long,
        comparison: PeriodComparison?,
        thresholdMs: Long,
        zoneId: ZoneId
    ): WrappedDeck {
        val sourceSummary = ReplayAnalyticsEngine.computeSourceSummary(periodEvents)
        if (periodEvents.isEmpty()) {
            return WrappedDeck(
                periodLabel = periodLabel,
                isYearly = isYearly,
                totalEvents = 0,
                slides = emptyList(),
                awards = emptyList(),
                sourceSummary = sourceSummary
            )
        }

        val duration = sourceSummary.duration
        val qualifiedPlays = periodEvents.count { it.isQualifiedPlay(thresholdMs) }
        val uniqueTracks = periodEvents.map { it.trackKey }.distinct().size
        val uniqueArtists = periodEvents.map { it.artistKey }.distinct().size
        val uniqueAlbums = periodEvents.map { it.albumKey }.distinct().size

        val tracks = ReplayAnalyticsEngine.computeTrackRankings(periodEvents, thresholdMs, zoneId, limit = 50)
        val artists = ReplayAnalyticsEngine.computeArtistRankings(periodEvents, allEvents, thresholdMs, zoneId, limit = 20)
        val discoveries = ReplayAnalyticsEngine.computeDiscoveries(allEvents, periodEvents, periodStartMs, zoneId)
        val intel = ReplayAnalyticsEngine.computeListeningIntelligence(allEvents, periodEvents, periodStartMs, thresholdMs, zoneId)

        val topSong = tracks.firstOrNull()
        val topArtist = artists.firstOrNull()

        // Most replayed song in a single day (repeat burst)
        val repeatBurst = findBiggestSingleDayRepeat(periodEvents, zoneId)
        val mostReplayedTrack = tracks.maxByOrNull { it.playCount }

        // Most active day
        val dayGroups = periodEvents.groupBy { ReplayAnalyticsEngine.eventLocalDate(it, zoneId) }
        val peakDayEntry = dayGroups.maxByOrNull { it.value.size }
        val peakDayDate = peakDayEntry?.key
        val peakDayEvents = peakDayEntry?.value.orEmpty()
        val peakDayDuration = ReplayAnalyticsEngine.computeDurationBreakdown(peakDayEvents)

        val biggestDiscovery = discoveries.newArtists.firstOrNull() ?: discoveries.newTracks.firstOrNull()

        val totalSlides = 12
        val slides = listOf(
            // 1. Your month/year in numbers
            WrappedSlide(
                slideNumber = 1,
                totalSlides = totalSlides,
                eyebrow = "REPLAY EDITION • $periodLabel".uppercase(),
                headline = "Your $shortScopeWord in Numbers",
                heroStat = "${periodEvents.size}",
                subheadline = "total listening events captured in your local journal.",
                accentIndex = 0,
                highlights = listOf(
                    "Qualified plays" to "$qualifiedPlays",
                    "Unique tracks" to "$uniqueTracks",
                    "Unique artists" to "$uniqueArtists",
                    "Unique albums" to "$uniqueAlbums"
                ),
                ruleFootnote = "Data source: ${duration.confidenceBadge}. Independent personal analytics by REPLAY."
            ),
            // 2. Total listening hours
            WrappedSlide(
                slideNumber = 2,
                totalSlides = totalSlides,
                eyebrow = "TIME SPENT IN SOUND",
                headline = "Total Listening Hours",
                heroStat = String.format("%.1f hrs", duration.totalHours),
                subheadline = "${duration.totalMinutes.roundToInt()} total minutes across ${dayGroups.size} active listening days.",
                accentIndex = 1,
                highlights = listOf(
                    "Exact (Imported)" to "${duration.exactMinutes.roundToInt()} min",
                    "Estimated (API)" to "${duration.estimatedMinutes.roundToInt()} min",
                    "Daily average" to "${intel.behaviour.averageDailyMinutes.roundToInt()} min/active day"
                ),
                ruleFootnote = sourceSummary.explanation
            ),
            // 3. Your number-one song
            WrappedSlide(
                slideNumber = 3,
                totalSlides = totalSlides,
                eyebrow = "#1 TRACK OF THE ${shortScopeWord.uppercase()}",
                headline = topSong?.trackName ?: "—",
                heroStat = "${topSong?.playCount ?: 0} plays",
                subheadline = "by ${topSong?.artistName ?: "Unknown"} • ${topSong?.albumName ?: ""}",
                accentIndex = 0,
                highlights = listOf(
                    "Listening time" to "${topSong?.duration?.totalMinutes?.roundToInt() ?: 0} min (${topSong?.duration?.confidenceBadge ?: ""})",
                    "Qualified plays" to "${topSong?.qualifiedPlays ?: 0}",
                    "Active days" to "${topSong?.activeDaysCount ?: 0} days"
                )
            ),
            // 4. Your number-one artist
            WrappedSlide(
                slideNumber = 4,
                totalSlides = totalSlides,
                eyebrow = "#1 ARTIST OF THE ${shortScopeWord.uppercase()}",
                headline = topArtist?.artistName ?: "—",
                heroStat = "${topArtist?.duration?.totalMinutes?.roundToInt() ?: 0} min",
                subheadline = "${topArtist?.playCount ?: 0} plays across ${topArtist?.uniqueTracksPlayed ?: 0} distinct tracks.",
                accentIndex = 2,
                highlights = listOf(
                    "Share of listening" to String.format("%.1f%%", topArtist?.shareOfListeningPercent ?: 0.0),
                    "Qualified plays" to "${topArtist?.qualifiedPlays ?: 0}",
                    "Duration precision" to (topArtist?.duration?.confidenceBadge ?: "—")
                )
            ),
            // 5. Your most replayed song
            WrappedSlide(
                slideNumber = 5,
                totalSlides = totalSlides,
                eyebrow = "ON HEAVY ROTATION",
                headline = repeatBurst?.trackName ?: (mostReplayedTrack?.trackName ?: "—"),
                heroStat = if (repeatBurst != null) "${repeatBurst.playsInSingleDay}× in 1 day" else "${mostReplayedTrack?.playCount ?: 0}×",
                subheadline = if (repeatBurst != null) {
                    "${repeatBurst.artistName} — peaked on ${repeatBurst.date.format(dayDisplayFmt)}"
                } else {
                    "${mostReplayedTrack?.artistName ?: ""} led your repeat counter."
                },
                accentIndex = 3,
                highlights = listOf(
                    "Total $shortScopeWord plays" to "${mostReplayedTrack?.playCount ?: 0}",
                    "Repeat rate overall" to "${intel.identity.repeatListeningPercent.roundToInt()}%"
                )
            ),
            // 6. Your top five artists
            WrappedSlide(
                slideNumber = 6,
                totalSlides = totalSlides,
                eyebrow = "HEADLINER LINEUP",
                headline = "Your Top 5 Artists",
                heroStat = "TOP 5",
                subheadline = "The voices that shaped $periodLabel.",
                accentIndex = 1,
                rankedList = artists.take(5).map { a ->
                    WrappedSlideListItem(
                        rank = a.rank,
                        title = a.artistName,
                        subtitle = "${a.uniqueTracksPlayed} tracks • ${String.format("%.1f%%", a.shareOfListeningPercent)}",
                        metric = "${a.duration.totalMinutes.roundToInt()}m"
                    )
                }
            ),
            // 7. Your top five songs
            WrappedSlide(
                slideNumber = 7,
                totalSlides = totalSlides,
                eyebrow = "SOUNDTRACK ESSENTIALS",
                headline = "Your Top 5 Songs",
                heroStat = "TOP 5",
                subheadline = "The tracks you kept queuing back up.",
                accentIndex = 0,
                rankedList = tracks.take(5).map { t ->
                    WrappedSlideListItem(
                        rank = t.rank,
                        title = t.trackName,
                        subtitle = t.artistName,
                        metric = "${t.playCount} plays"
                    )
                }
            ),
            // 8. Your biggest musical discovery
            WrappedSlide(
                slideNumber = 8,
                totalSlides = totalSlides,
                eyebrow = "FRESH DISCOVERY",
                headline = biggestDiscovery?.title ?: "Familiar Comforts",
                heroStat = if (biggestDiscovery != null) "${biggestDiscovery.playCountInPeriod} plays" else "${discoveries.newTracks.size} new",
                subheadline = biggestDiscovery?.let { "${it.subtitle} • ${it.detailText}" }
                    ?: "You stayed loyal to trusted favourites throughout $periodLabel.",
                accentIndex = 2,
                highlights = listOf(
                    "New artists" to "${discoveries.newArtists.size}",
                    "New tracks" to "${discoveries.newTracks.size}",
                    "Comeback songs (3+ mo)" to "${discoveries.dormantReturningSongs.size}"
                )
            ),
            // 9. Your most active listening day
            WrappedSlide(
                slideNumber = 9,
                totalSlides = totalSlides,
                eyebrow = "PEAK LISTENING DAY",
                headline = peakDayDate?.format(dayDisplayFmt) ?: "—",
                heroStat = "${peakDayEvents.size} plays",
                subheadline = "${peakDayDuration.totalMinutes.roundToInt()} minutes (${peakDayDuration.confidenceBadge}) logged in a single day.",
                accentIndex = 3,
                highlights = listOf(
                    "Peak day top artist" to (peakDayEvents.groupBy { it.artistName }.maxByOrNull { it.value.size }?.key ?: "—"),
                    "Peak listening hour" to (intel.behaviour.mostActiveHours.firstOrNull()?.let { formatHour(it) } ?: "—"),
                    "Weekend share" to "${intel.behaviour.weekdayWeekend.weekendSharePercent.roundToInt()}%"
                )
            ),
            // 10. Your listening personality
            WrappedSlide(
                slideNumber = 10,
                totalSlides = totalSlides,
                eyebrow = "LISTENING IDENTITY",
                headline = intel.personality.label,
                heroStat = intel.personality.keyMetric,
                subheadline = intel.personality.tagline,
                accentIndex = intel.personality.accentIndex,
                ruleFootnote = intel.personality.ruleExplanation
            ),
            // 11. Your musical diversity
            WrappedSlide(
                slideNumber = 11,
                totalSlides = totalSlides,
                eyebrow = "MUSICAL SPECTRUM",
                headline = "Your Musical Diversity",
                heroStat = "${intel.identity.musicalDiversityScore}/100",
                subheadline = intel.identity.topArtistConcentrationLabel,
                accentIndex = 0,
                highlights = listOf(
                    "New vs. Familiar" to "${intel.identity.newMusicSharePercent.roundToInt()}% / ${intel.identity.familiarMusicSharePercent.roundToInt()}%",
                    "Artist loyalty (Top 3)" to "${intel.identity.artistLoyaltyPercent.roundToInt()}%",
                    "Repeat listening" to "${intel.identity.repeatListeningPercent.roundToInt()}%"
                ),
                ruleFootnote = intel.identity.musicalDiversityRule
            ),
            // 12. Period compared with previous month / year
            WrappedSlide(
                slideNumber = 12,
                totalSlides = totalSlides,
                eyebrow = if (isYearly) "YEAR OVER YEAR" else "MONTH OVER MONTH",
                headline = if (comparison != null) "vs. ${comparison.previousPeriodLabel}" else "A Fresh Baseline",
                heroStat = comparison?.minutesDeltaPercent?.let { delta ->
                    val sign = if (delta >= 0) "+" else ""
                    "$sign${delta.roundToInt()}%"
                } ?: "${duration.totalMinutes.roundToInt()}m",
                subheadline = if (comparison != null) {
                    val verb = if ((comparison.minutesDeltaPercent ?: 0.0) >= 0) "more" else "less"
                    "Listening time was $verb than ${comparison.previousPeriodLabel} (${comparison.previousMinutes.roundToInt()} min → ${comparison.currentMinutes.roundToInt()} min)."
                } else {
                    "No earlier ${shortScopeWord.lowercase()} records exist yet—keep syncing or import older history to unlock comparisons."
                },
                accentIndex = 1,
                highlights = if (comparison != null) {
                    listOf(
                        "Plays change" to "${comparison.previousPlays} → ${comparison.currentPlays}",
                        "Artists delta" to formatSigned(comparison.uniqueArtistsDelta),
                        "Tracks delta" to formatSigned(comparison.uniqueTracksDelta)
                    )
                } else emptyList()
            )
        )

        val awards = buildCreativeAwards(
            shortScopeWord = shortScopeWord,
            periodEvents = periodEvents,
            allEvents = allEvents,
            tracks = tracks,
            artists = artists,
            discoveries = discoveries,
            repeatBurst = repeatBurst,
            intel = intel,
            zoneId = zoneId
        )

        return WrappedDeck(
            periodLabel = periodLabel,
            isYearly = isYearly,
            totalEvents = periodEvents.size,
            slides = slides,
            awards = awards,
            sourceSummary = sourceSummary
        )
    }

    private fun buildCreativeAwards(
        shortScopeWord: String,
        periodEvents: List<ListeningEvent>,
        allEvents: List<ListeningEvent>,
        tracks: List<TrackRanking>,
        artists: List<ArtistRanking>,
        discoveries: DiscoveryReport,
        repeatBurst: SingleDayRepeat?,
        intel: ListeningIntelligenceReport,
        zoneId: ZoneId
    ): List<CreativeAward> {
        val topSong = tracks.firstOrNull()
        val topArtist = artists.firstOrNull()
        val mostConsistentTrack = tracks.maxWithOrNull(
            compareBy<TrackRanking> { it.activeDaysCount }.thenBy { it.playCount }
        )

        // Most Loyal Artist: artist present across the most distinct months in all history who also appeared this period
        val periodArtistKeys = periodEvents.map { it.artistKey }.toHashSet()
        val mostLoyalArtist = allEvents
            .filter { it.artistKey in periodArtistKeys }
            .groupBy { it.artistKey }
            .values
            .map { list ->
                val distinctMonths = list.map { ReplayAnalyticsEngine.eventYearMonth(it, zoneId) }.distinct().size
                Triple(list.first().artistName, distinctMonths, list.size)
            }
            .maxWithOrNull(compareBy<Triple<String, Int, Int>> { it.second }.thenBy { it.third })

        // Late Night Companion: top artist/track between 22:00 and 04:59
        val lateNightEvents = periodEvents.filter {
            val h = ReplayAnalyticsEngine.eventLocalHour(it, zoneId)
            h >= 22 || h < 5
        }
        val lateNightArtist = lateNightEvents.groupBy { it.artistName }
            .maxByOrNull { it.value.size }

        val unexpectedDiscovery = discoveries.newArtists.firstOrNull() ?: discoveries.newTracks.firstOrNull()
        val comebackArtist = discoveries.returningFavouriteArtists.firstOrNull()
            ?: discoveries.dormantReturningSongs.firstOrNull()

        return listOf(
            CreativeAward(
                id = "song_of_period",
                awardName = "Song of the $shortScopeWord",
                winnerTitle = topSong?.trackName ?: "—",
                winnerSubtitle = topSong?.artistName ?: "",
                statBadge = "${topSong?.playCount ?: 0} plays",
                explanation = "Ranked #1 by total play events in this ${shortScopeWord.lowercase()}.",
                accentIndex = 0
            ),
            CreativeAward(
                id = "artist_of_period",
                awardName = "Artist of the $shortScopeWord",
                winnerTitle = topArtist?.artistName ?: "—",
                winnerSubtitle = "${topArtist?.uniqueTracksPlayed ?: 0} unique tracks",
                statBadge = "${topArtist?.duration?.totalMinutes?.roundToInt() ?: 0} min",
                explanation = "Captured ${String.format("%.1f%%", topArtist?.shareOfListeningPercent ?: 0.0)} of your total listening time.",
                accentIndex = 1
            ),
            CreativeAward(
                id = "musical_obsession",
                awardName = "Musical Obsession",
                winnerTitle = mostConsistentTrack?.trackName ?: "—",
                winnerSubtitle = mostConsistentTrack?.artistName ?: "",
                statBadge = "${mostConsistentTrack?.activeDaysCount ?: 0} days",
                explanation = "Most consistent track—played across the highest number of distinct days.",
                accentIndex = 2
            ),
            CreativeAward(
                id = "unexpected_discovery",
                awardName = "Unexpected Discovery",
                winnerTitle = unexpectedDiscovery?.title ?: "Steadfast Taste",
                winnerSubtitle = unexpectedDiscovery?.subtitle ?: "No brand-new artists this period",
                statBadge = unexpectedDiscovery?.let { "${it.playCountInPeriod} plays" } ?: "—",
                explanation = unexpectedDiscovery?.detailText ?: "First-time artists or tracks that surged straight into your queue.",
                accentIndex = 3
            ),
            CreativeAward(
                id = "comeback_artist",
                awardName = "Comeback Artist",
                winnerTitle = comebackArtist?.title ?: "No Dormant Returns",
                winnerSubtitle = comebackArtist?.subtitle ?: "All active favourites stayed in regular rotation",
                statBadge = comebackArtist?.let { "${it.playCountInPeriod} plays" } ?: "—",
                explanation = comebackArtist?.detailText ?: "Awarded to artists/tracks returning after 3+ quiet months.",
                accentIndex = 1
            ),
            CreativeAward(
                id = "most_loyal_artist",
                awardName = "Most Loyal Artist",
                winnerTitle = mostLoyalArtist?.first ?: (topArtist?.artistName ?: "—"),
                winnerSubtitle = "${mostLoyalArtist?.third ?: 0} all-time plays",
                statBadge = "${mostLoyalArtist?.second ?: 1} mos",
                explanation = "Appeared across the highest number of months in your listening history.",
                accentIndex = 0
            ),
            CreativeAward(
                id = "repeat_button",
                awardName = "Repeat Button Award",
                winnerTitle = repeatBurst?.trackName ?: (topSong?.trackName ?: "—"),
                winnerSubtitle = repeatBurst?.artistName ?: (topSong?.artistName ?: ""),
                statBadge = repeatBurst?.let { "${it.playsInSingleDay}×/day" } ?: "${topSong?.playCount ?: 0}×",
                explanation = repeatBurst?.let { "Single-day marathon on ${it.date.format(dayDisplayFmt)}." }
                    ?: "Highest single-day replay intensity.",
                accentIndex = 2
            ),
            CreativeAward(
                id = "late_night_companion",
                awardName = "Late Night Companion",
                winnerTitle = lateNightArtist?.key ?: "Daytime Listener",
                winnerSubtitle = if (lateNightArtist != null) "Between 10 PM and 5 AM" else "No plays logged after 10 PM",
                statBadge = "${lateNightArtist?.value?.size ?: 0} plays",
                explanation = "Most played artist during late-night sessions (22:00–04:59).",
                accentIndex = 3
            ),
            CreativeAward(
                id = "musical_explorer",
                awardName = "Musical Explorer",
                winnerTitle = "${intel.identity.musicalDiversityScore}/100 Diversity",
                winnerSubtitle = "${discoveries.newArtists.size} new artists • ${discoveries.newTracks.size} new tracks",
                statBadge = "${intel.identity.musicDiscoveryRatePercent.roundToInt()}% new",
                explanation = intel.identity.musicalDiversityRule,
                accentIndex = 0
            )
        )
    }

    private data class SingleDayRepeat(
        val trackName: String,
        val artistName: String,
        val date: LocalDate,
        val playsInSingleDay: Int
    )

    private fun findBiggestSingleDayRepeat(
        events: List<ListeningEvent>,
        zoneId: ZoneId
    ): SingleDayRepeat? {
        return events
            .groupBy { ReplayAnalyticsEngine.eventLocalDate(it, zoneId) to it.trackKey }
            .values
            .maxWithOrNull(compareBy<List<ListeningEvent>> { it.size }.thenBy { it.first().playedAtEpochMs })
            ?.let { list ->
                val rep = list.first()
                SingleDayRepeat(
                    trackName = rep.trackName,
                    artistName = rep.artistName,
                    date = ReplayAnalyticsEngine.eventLocalDate(rep, zoneId),
                    playsInSingleDay = list.size
                )
            }
    }

    private fun formatHour(hour: Int): String = when {
        hour == 0 -> "12 AM"
        hour < 12 -> "$hour AM"
        hour == 12 -> "12 PM"
        else -> "${hour - 12} PM"
    }

    private fun formatSigned(value: Int): String = if (value >= 0) "+$value" else "$value"
}
