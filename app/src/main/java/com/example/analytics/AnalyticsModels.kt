package com.example.analytics

import com.example.data.model.ListeningEvent
import java.time.LocalDate
import java.time.YearMonth

enum class DataConfidence {
    EXACT,
    MIXED,
    ESTIMATED,
    EMPTY
}

data class DurationBreakdown(
    val exactMs: Long,
    val estimatedMs: Long,
    val exactEventCount: Int,
    val estimatedEventCount: Int
) {
    val totalMs: Long get() = exactMs + estimatedMs
    val exactMinutes: Double get() = exactMs / 60_000.0
    val estimatedMinutes: Double get() = estimatedMs / 60_000.0
    val totalMinutes: Double get() = totalMs / 60_000.0
    val totalHours: Double get() = totalMs / 3_600_000.0

    val confidence: DataConfidence
        get() = when {
            exactEventCount == 0 && estimatedEventCount == 0 -> DataConfidence.EMPTY
            estimatedEventCount == 0 -> DataConfidence.EXACT
            exactEventCount == 0 -> DataConfidence.ESTIMATED
            else -> DataConfidence.MIXED
        }

    val confidenceBadge: String
        get() = when (confidence) {
            DataConfidence.EXACT -> "EXACT"
            DataConfidence.MIXED -> "EXACT + EST."
            DataConfidence.ESTIMATED -> "ESTIMATED"
            DataConfidence.EMPTY -> "NO DATA"
        }
}

data class DataSourceSummary(
    val importedCount: Int,
    val apiCount: Int,
    val duration: DurationBreakdown,
    val explanation: String
) {
    val totalCount: Int get() = importedCount + apiCount
}

data class DailyActivityPoint(
    val date: LocalDate,
    val playCount: Int,
    val exactMs: Long,
    val estimatedMs: Long
) {
    val totalMs: Long get() = exactMs + estimatedMs
    val totalMinutes: Double get() = totalMs / 60_000.0
}

data class WeeklyTrendPoint(
    val weekLabel: String,
    val startDate: LocalDate,
    val playCount: Int,
    val totalMinutes: Double
)

data class HourlyPoint(
    val hour: Int,
    val playCount: Int,
    val totalMinutes: Double
)

data class WeekdayWeekendSplit(
    val weekdayPlays: Int,
    val weekendPlays: Int,
    val weekdayMinutes: Double,
    val weekendMinutes: Double
) {
    val totalMinutes: Double get() = weekdayMinutes + weekendMinutes
    val weekdaySharePercent: Double
        get() = if (totalMinutes > 0) (weekdayMinutes / totalMinutes) * 100.0 else 0.0
    val weekendSharePercent: Double
        get() = if (totalMinutes > 0) (weekendMinutes / totalMinutes) * 100.0 else 0.0
}

data class StreakStats(
    val currentStreakDays: Int,
    val longestStreakDays: Int,
    val longestStreakStart: LocalDate?,
    val longestStreakEnd: LocalDate?
)

data class TrackRanking(
    val rank: Int,
    val trackKey: String,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val albumArtUrl: String?,
    val playCount: Int,
    val qualifiedPlays: Int,
    val exactDurationPlays: Int,
    val duration: DurationBreakdown,
    val firstPlayedMs: Long,
    val lastPlayedMs: Long,
    val activeDaysCount: Int
)

data class ArtistRanking(
    val rank: Int,
    val artistKey: String,
    val artistName: String,
    val albumArtUrl: String?,
    val playCount: Int,
    val qualifiedPlays: Int,
    val duration: DurationBreakdown,
    val uniqueTracksPlayed: Int,
    val shareOfListeningPercent: Double,
    val firstDiscoveredMs: Long,
    val mostActiveMonth: YearMonth?
)

data class AlbumRanking(
    val rank: Int,
    val albumKey: String,
    val albumName: String,
    val artistName: String,
    val albumArtUrl: String?,
    val uniqueTracksPlayed: Int,
    val playCount: Int,
    val duration: DurationBreakdown,
    val listeningSessionsCount: Int
)

data class DiscoveryItem(
    val title: String,
    val subtitle: String,
    val trackKey: String? = null,
    val playCountInPeriod: Int,
    val badgeText: String,
    val detailText: String
)

data class DiscoveryReport(
    val newArtists: List<DiscoveryItem>,
    val newTracks: List<DiscoveryItem>,
    val firstTimeArtistsInPeriod: List<DiscoveryItem>,
    val dormantReturningSongs: List<DiscoveryItem>,
    val returningFavouriteArtists: List<DiscoveryItem>
)

data class TimeOfDayBreakdown(
    val morningMinutes: Double,    // 05:00 - 11:59
    val afternoonMinutes: Double,  // 12:00 - 16:59
    val eveningMinutes: Double,    // 17:00 - 21:59
    val nightMinutes: Double,      // 22:00 - 04:59
    val morningPlays: Int,
    val afternoonPlays: Int,
    val eveningPlays: Int,
    val nightPlays: Int
)

data class ListeningPersonality(
    val label: String,
    val tagline: String,
    val ruleExplanation: String,
    val keyMetric: String,
    val accentIndex: Int
)

data class ListeningBehaviourStats(
    val timeOfDay: TimeOfDayBreakdown,
    val hourlyDistribution: List<HourlyPoint>,
    val weekdayWeekend: WeekdayWeekendSplit,
    val mostActiveHours: List<Int>,
    val averageDailyMinutes: Double
)

data class MusicalIdentityStats(
    val artistLoyaltyPercent: Double,
    val musicDiscoveryRatePercent: Double,
    val repeatListeningPercent: Double,
    val musicalDiversityScore: Int, // 0..100 normalized Shannon entropy + artist spread
    val musicalDiversityRule: String,
    val newMusicSharePercent: Double,
    val familiarMusicSharePercent: Double,
    val topArtistConcentrationLabel: String,
    val monthlyArtistShifts: List<String>
)

data class ArtistTrendItem(
    val artistName: String,
    val previousPlays: Int,
    val currentPlays: Int,
    val changeSummary: String
)

data class YearlyPatternPoint(
    val yearMonth: YearMonth,
    val playCount: Int,
    val totalMinutes: Double,
    val topArtistName: String?
)

data class MusicalTrendsStats(
    val risingArtists: List<ArtistTrendItem>,
    val fadingArtists: List<ArtistTrendItem>,
    val returningSongs: List<DiscoveryItem>,
    val yearlyPatterns: List<YearlyPatternPoint>,
    val preferenceShiftSummary: String
)

data class ListeningIntelligenceReport(
    val behaviour: ListeningBehaviourStats,
    val identity: MusicalIdentityStats,
    val trends: MusicalTrendsStats,
    val personality: ListeningPersonality
)

data class PeriodComparison(
    val previousPeriodLabel: String,
    val previousPlays: Int,
    val currentPlays: Int,
    val previousMinutes: Double,
    val currentMinutes: Double,
    val playsDeltaPercent: Double?,
    val minutesDeltaPercent: Double?,
    val uniqueArtistsDelta: Int,
    val uniqueTracksDelta: Int
)

data class MonthlyDashboardStats(
    val yearMonth: YearMonth,
    val totalPlayEvents: Int,
    val qualifiedPlays: Int,
    val duration: DurationBreakdown,
    val uniqueTracks: Int,
    val uniqueArtists: Int,
    val uniqueAlbums: Int,
    val averageMinutesPerDay: Double,
    val averagePlaysPerDay: Double,
    val mostActiveDayByPlays: DailyActivityPoint?,
    val longestListeningDay: DailyActivityPoint?,
    val streaks: StreakStats,
    val dailyActivity: List<DailyActivityPoint>,
    val weeklyTrends: List<WeeklyTrendPoint>,
    val hourlyDistribution: List<HourlyPoint>,
    val weekdayWeekend: WeekdayWeekendSplit,
    val topFiveSongs: List<TrackRanking>,
    val topFiveArtists: List<ArtistRanking>,
    val sourceSummary: DataSourceSummary,
    val comparisonWithPrevious: PeriodComparison?
)

data class SongMonthlyPoint(
    val yearMonth: YearMonth,
    val playCount: Int,
    val totalMinutes: Double
)

data class SongDetailStats(
    val trackKey: String,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val albumArtUrl: String?,
    val totalPlayEvents: Int,
    val qualifiedPlays: Int,
    val duration: DurationBreakdown,
    val firstPlayedMs: Long,
    val lastPlayedMs: Long,
    val monthlyBreakdown: List<SongMonthlyPoint>,
    val playsChronologicalDesc: List<ListeningEvent>
)

data class WrappedSlideListItem(
    val rank: Int,
    val title: String,
    val subtitle: String,
    val metric: String
)

data class WrappedSlide(
    val slideNumber: Int,
    val totalSlides: Int,
    val eyebrow: String,
    val headline: String,
    val heroStat: String,
    val subheadline: String,
    val accentIndex: Int,
    val highlights: List<Pair<String, String>> = emptyList(),
    val rankedList: List<WrappedSlideListItem> = emptyList(),
    val ruleFootnote: String? = null
)

data class CreativeAward(
    val id: String,
    val awardName: String,
    val winnerTitle: String,
    val winnerSubtitle: String,
    val statBadge: String,
    val explanation: String,
    val accentIndex: Int
)

data class WrappedDeck(
    val periodLabel: String,
    val isYearly: Boolean,
    val totalEvents: Int,
    val slides: List<WrappedSlide>,
    val awards: List<CreativeAward>,
    val sourceSummary: DataSourceSummary
)

data class DailyHistoryGroup(
    val date: LocalDate,
    val playCount: Int,
    val duration: DurationBreakdown,
    val events: List<ListeningEvent>,
    val repeatedTrackKeys: Set<String>
)

data class TodayListeningStats(
    val date: LocalDate,
    val playCount: Int,
    val qualifiedPlays: Int,
    val duration: DurationBreakdown,
    val uniqueTracks: Int,
    val uniqueArtists: Int,
    val topTrackName: String?,
    val topTrackKey: String?,
    val topArtistName: String?,
    val recentTodayEvents: List<ListeningEvent>
)

