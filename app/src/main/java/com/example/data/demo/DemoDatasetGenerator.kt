package com.example.data.demo

import com.example.data.model.EventSource
import com.example.data.model.ListeningEvent
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.random.Random

/**
 * Generates an isolated, realistic 14-month listening history dataset for Demo Mode.
 * Never persisted to Room SQLite and never mixed with real user listening records.
 */
object DemoDatasetGenerator {

    private data class DemoTrack(
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long,
        val uri: String,
        val eraProfile: EraProfile
    )

    private enum class EraProfile {
        CORE_LOYAL,        // Played consistently every month
        RISING_STAR,       // Surges in the most recent 2 months
        FADING_FAVOURITE,  // Strong 5-10 months ago, quiet recently
        COMEBACK_GEM,      // Played 6+ months ago, silent for 4 months, returns this month
        NEW_DISCOVERY,     // First appears in the current month
        LATE_NIGHT_VIBES   // Heavily played after 22:00
    }

    private val catalog = listOf(
        // Core loyal artists
        DemoTrack("Midnight Telemetry", "Solstice Radio", "Neon Frequencies", 224_000L, "spotify:track:demo001", EraProfile.CORE_LOYAL),
        DemoTrack("Velvet Static", "Solstice Radio", "Neon Frequencies", 198_000L, "spotify:track:demo002", EraProfile.CORE_LOYAL),
        DemoTrack("Subway Daydream", "Solstice Radio", "After Hours Tape", 242_000L, "spotify:track:demo003", EraProfile.CORE_LOYAL),
        DemoTrack("Paper Satellites", "Kora Vance", "Glass Architecture", 215_000L, "spotify:track:demo004", EraProfile.CORE_LOYAL),
        DemoTrack("Amber Horizon", "Kora Vance", "Glass Architecture", 256_000L, "spotify:track:demo005", EraProfile.CORE_LOYAL),
        DemoTrack("Slow Motion Echoes", "Milo & The Kites", "Polaroid Summer", 204_000L, "spotify:track:demo006", EraProfile.CORE_LOYAL),
        DemoTrack("Harbour Lights", "Milo & The Kites", "Polaroid Summer", 189_000L, "spotify:track:demo007", EraProfile.CORE_LOYAL),

        // Rising artists (surging recently)
        DemoTrack("Hyperdrive Pulse", "Nadia K", "Chromatica Nights", 211_000L, "spotify:track:demo008", EraProfile.RISING_STAR),
        DemoTrack("Prism Runner", "Nadia K", "Chromatica Nights", 230_000L, "spotify:track:demo009", EraProfile.RISING_STAR),
        DemoTrack("Electric Monsoon", "Nadia K", "Chromatica Nights", 195_000L, "spotify:track:demo010", EraProfile.RISING_STAR),
        DemoTrack("Cobalt Skyline", "Vesper Club", "Terminal 4", 248_000L, "spotify:track:demo011", EraProfile.RISING_STAR),
        DemoTrack("Rain on Vinyl", "Vesper Club", "Terminal 4", 218_000L, "spotify:track:demo012", EraProfile.RISING_STAR),

        // Late night companions
        DemoTrack("3AM Cassette", "Nocturne Motel", "Sleepwalk Sessions", 268_000L, "spotify:track:demo013", EraProfile.LATE_NIGHT_VIBES),
        DemoTrack("Empty Freeway", "Nocturne Motel", "Sleepwalk Sessions", 290_000L, "spotify:track:demo014", EraProfile.LATE_NIGHT_VIBES),
        DemoTrack("Moonlit Signal", "Luma Drift", "Quiet Hours", 237_000L, "spotify:track:demo015", EraProfile.LATE_NIGHT_VIBES),

        // Fading artists (strong earlier in the year, gone recently)
        DemoTrack("Golden Hour Drive", "Cedar Avenue", "Westbound", 209_000L, "spotify:track:demo016", EraProfile.FADING_FAVOURITE),
        DemoTrack("Coastline Memories", "Cedar Avenue", "Westbound", 221_000L, "spotify:track:demo017", EraProfile.FADING_FAVOURITE),
        DemoTrack("Retrograde Heart", "Tamarind", "Analog Bloom", 196_000L, "spotify:track:demo018", EraProfile.FADING_FAVOURITE),

        // Comeback songs (absent for 3+ months, returning strongly now)
        DemoTrack("Cassette Rewind", "Juniper Haze", "Dust & Gold", 232_000L, "spotify:track:demo019", EraProfile.COMEBACK_GEM),
        DemoTrack("Silver Linings", "Juniper Haze", "Dust & Gold", 214_000L, "spotify:track:demo020", EraProfile.COMEBACK_GEM),

        // Brand-new discoveries in the current month
        DemoTrack("Tangerine Mirage", "Aurelia Sky", "Solaris EP", 207_000L, "spotify:track:demo021", EraProfile.NEW_DISCOVERY),
        DemoTrack("Starlight Overpass", "Aurelia Sky", "Solaris EP", 226_000L, "spotify:track:demo022", EraProfile.NEW_DISCOVERY),
        DemoTrack("Kinetix", "Zero Meridian", "Pulse Theory", 184_000L, "spotify:track:demo023", EraProfile.NEW_DISCOVERY),
        DemoTrack("Quartz Garden", "Sora & Ren", "Botanical Beats", 241_000L, "spotify:track:demo024", EraProfile.NEW_DISCOVERY)
    )

    fun generate(
        referenceDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<ListeningEvent> {
        val random = Random(20260412)
        val events = mutableListOf<ListeningEvent>()
        val currentYm = YearMonth.from(referenceDate)
        val startYm = currentYm.minusMonths(13)
        var syntheticId = 1L

        var cursorYm = startYm
        var monthIndex = 0 // 0..13 where 13 is currentYm
        while (!cursorYm.isAfter(currentYm)) {
            val isCurrentMonth = cursorYm == currentYm
            val maxDay = if (isCurrentMonth) referenceDate.dayOfMonth else cursorYm.lengthOfMonth()

            for (day in 1..maxDay) {
                val date = cursorYm.atDay(day)
                val isWeekend = date.dayOfWeek.value >= 6

                // Create a natural active streak leading up to today, with occasional rest days earlier
                val daysBeforeToday = referenceDate.toEpochDay() - date.toEpochDay()
                val shouldSkipDay = daysBeforeToday > 11 && random.nextDouble() < 0.14
                if (shouldSkipDay) continue

                val basePlays = if (isWeekend) random.nextInt(5, 11) else random.nextInt(3, 8)
                // Add an extra peak day mid-month for vivid charts & "Most Active Day" Wrapped slide
                val peakBoost = if (day == (maxDay / 2).coerceAtLeast(1)) 7 else 0
                val playCount = basePlays + peakBoost

                for (p in 0 until playCount) {
                    val track = pickTrackForMonth(monthIndex, random)
                    val hour = pickHourForTrack(track, isWeekend, random)
                    val minute = random.nextInt(0, 60)
                    val second = random.nextInt(0, 60)
                    val zoned = date.atTime(LocalTime.of(hour, minute, second)).atZone(zoneId)
                    val epochMs = zoned.toInstant().toEpochMilli()

                    // Last 2 days simulate fresh Spotify API sync (estimated duration); earlier is imported history (exact ms_played)
                    val isRecentApiSync = daysBeforeToday in 0..1 && p >= playCount - 2
                    val skipped = !isRecentApiSync && random.nextDouble() < 0.11
                    val exactMsPlayed = if (skipped) {
                        random.nextLong(9_000L, 26_000L)
                    } else {
                        (track.durationMs * random.nextDouble(0.82, 1.0)).toLong()
                    }

                    val trackKey = ListeningEvent.buildTrackKey(track.title, track.artist, track.uri)
                    val dedupeKey = ListeningEvent.buildDedupeKey(trackKey, epochMs)

                    events.add(
                        ListeningEvent(
                            id = syntheticId++,
                            dedupeKey = dedupeKey,
                            trackKey = trackKey,
                            artistKey = ListeningEvent.buildArtistKey(track.artist),
                            albumKey = ListeningEvent.buildAlbumKey(track.album, track.artist),
                            playedAtEpochMs = epochMs,
                            trackName = track.title,
                            artistName = track.artist,
                            albumName = track.album,
                            spotifyTrackUri = track.uri,
                            albumArtUrl = null,
                            msPlayed = if (isRecentApiSync) null else exactMsPlayed,
                            trackDurationMs = track.durationMs,
                            durationIsExact = !isRecentApiSync,
                            source = if (isRecentApiSync) EventSource.SPOTIFY_API else EventSource.IMPORTED_HISTORY,
                            reasonStart = if (isRecentApiSync) null else if (p == 0) "clickrow" else "trackdone",
                            reasonEnd = if (isRecentApiSync) null else if (skipped) "fwdbtn" else "trackdone",
                            skipped = if (isRecentApiSync) null else skipped,
                            importedBatchId = if (isRecentApiSync) null else "demo-archive-2026"
                        )
                    )
                }
            }
            cursorYm = cursorYm.plusMonths(1)
            monthIndex++
        }

        // Remove any rare timestamp collision within the synthetic dataset
        return events
            .distinctBy { it.dedupeKey }
            .sortedByDescending { it.playedAtEpochMs }
    }

    private fun pickTrackForMonth(monthIndex: Int, random: Random): DemoTrack {
        val weighted = mutableListOf<DemoTrack>()
        for (track in catalog) {
            val weight = when (track.eraProfile) {
                EraProfile.CORE_LOYAL -> if (track.title == "Midnight Telemetry") 9 else 5
                EraProfile.RISING_STAR -> when {
                    monthIndex >= 12 -> 10
                    monthIndex in 10..11 -> 3
                    else -> 0
                }
                EraProfile.LATE_NIGHT_VIBES -> 5
                EraProfile.FADING_FAVOURITE -> when {
                    monthIndex <= 8 -> 7
                    monthIndex in 9..10 -> 2
                    else -> 0
                }
                EraProfile.COMEBACK_GEM -> when {
                    monthIndex in 2..7 -> 5
                    monthIndex == 13 -> 8
                    else -> 0
                }
                EraProfile.NEW_DISCOVERY -> if (monthIndex == 13) 6 else 0
            }
            repeat(weight) { weighted.add(track) }
        }
        return weighted[random.nextInt(weighted.size)]
    }

    private fun pickHourForTrack(track: DemoTrack, isWeekend: Boolean, random: Random): Int {
        if (track.eraProfile == EraProfile.LATE_NIGHT_VIBES) {
            val lateHours = listOf(22, 23, 0, 1, 2)
            return lateHours[random.nextInt(lateHours.size)]
        }
        val roll = random.nextDouble()
        return when {
            roll < 0.18 -> random.nextInt(7, 11)   // Morning commute
            roll < 0.44 -> random.nextInt(12, 17)  // Afternoon focus
            roll < 0.78 -> random.nextInt(18, 22)  // Evening wind-down
            isWeekend -> random.nextInt(21, 24)
            else -> random.nextInt(22, 24)
        }
    }
}
