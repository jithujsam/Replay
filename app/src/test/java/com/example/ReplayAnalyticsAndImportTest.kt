package com.example

import com.example.analytics.DataConfidence
import com.example.analytics.ReplayAnalyticsEngine
import com.example.analytics.WrappedEngine
import com.example.data.local.EventDeduplicator
import com.example.data.model.EventSource
import com.example.data.model.ListeningEvent
import com.example.services.HistoryImportService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class ReplayAnalyticsAndImportTest {

    private fun makeEvent(
        id: Long = 0L,
        isoUtc: String,
        track: String = "Midnight Telemetry",
        artist: String = "Solstice Radio",
        album: String = "Neon Frequencies",
        uri: String? = "spotify:track:test1",
        msPlayed: Long? = 180_000L,
        trackDurationMs: Long? = 200_000L,
        exact: Boolean = true,
        source: String = EventSource.IMPORTED_HISTORY
    ): ListeningEvent {
        val epoch = Instant.parse(isoUtc).toEpochMilli()
        val trackKey = ListeningEvent.buildTrackKey(track, artist, uri)
        return ListeningEvent(
            id = id,
            dedupeKey = ListeningEvent.buildDedupeKey(trackKey, epoch),
            trackKey = trackKey,
            artistKey = ListeningEvent.buildArtistKey(artist),
            albumKey = ListeningEvent.buildAlbumKey(album, artist),
            playedAtEpochMs = epoch,
            trackName = track,
            artistName = artist,
            albumName = album,
            spotifyTrackUri = uri,
            msPlayed = if (exact) msPlayed else null,
            trackDurationMs = trackDurationMs,
            durationIsExact = exact,
            source = source
        )
    }

    @Test
    fun duplicateDetection_skipsExactDuplicatesAndUpgradesApiEstimateWithImportedExact() {
        val existingApi = makeEvent(
            id = 10L,
            isoUtc = "2026-05-10T14:00:00Z",
            msPlayed = null,
            trackDurationMs = 210_000L,
            exact = false,
            source = EventSource.SPOTIFY_API
        )
        // Incoming imported record 35 seconds skew from API timestamp for same track -> should upgrade, not duplicate
        val incomingImportedMatching = makeEvent(
            isoUtc = "2026-05-10T14:00:35Z",
            msPlayed = 195_000L,
            exact = true,
            source = EventSource.IMPORTED_HISTORY
        )
        // Exact duplicate inside incoming batch
        val incomingExactDup = makeEvent(
            isoUtc = "2026-05-10T14:00:35Z",
            msPlayed = 195_000L,
            exact = true,
            source = EventSource.IMPORTED_HISTORY
        )
        // Brand new play
        val incomingNew = makeEvent(
            isoUtc = "2026-05-10T15:00:00Z",
            track = "Velvet Static",
            uri = "spotify:track:test2",
            msPlayed = 160_000L
        )

        val plan = EventDeduplicator.planMerge(
            existing = listOf(existingApi),
            incoming = listOf(incomingImportedMatching, incomingExactDup, incomingNew)
        )

        assertEquals(1, plan.toInsert.size)
        assertEquals("Velvet Static", plan.toInsert.first().trackName)
        assertEquals(1, plan.toUpdate.size)
        assertTrue(plan.toUpdate.first().durationIsExact)
        assertEquals(195_000L, plan.toUpdate.first().msPlayed)
        assertEquals(EventSource.IMPORTED_HISTORY, plan.toUpdate.first().source)
        assertEquals(1, plan.duplicateCount)
    }

    @Test
    fun listeningTimeCalculation_separatesExactAndEstimatedAndRespectsQualifiedThreshold() {
        val events = listOf(
            makeEvent(isoUtc = "2026-05-01T10:00:00Z", msPlayed = 120_000L, exact = true), // 2 min exact, qualified
            makeEvent(isoUtc = "2026-05-01T10:05:00Z", msPlayed = 15_000L, exact = true),  // 15s exact, NOT qualified at 30s
            makeEvent(
                isoUtc = "2026-05-01T10:10:00Z",
                msPlayed = null,
                trackDurationMs = 180_000L,
                exact = false,
                source = EventSource.SPOTIFY_API
            ) // 3 min estimated
        )

        val breakdown = ReplayAnalyticsEngine.computeDurationBreakdown(events)
        assertEquals(135_000L, breakdown.exactMs)
        assertEquals(180_000L, breakdown.estimatedMs)
        assertEquals(315_000L, breakdown.totalMs)
        assertEquals(DataConfidence.MIXED, breakdown.confidence)

        val qualifiedAt30s = events.count { it.isQualifiedPlay(30_000L) }
        val qualifiedAt10s = events.count { it.isQualifiedPlay(10_000L) }
        assertEquals(2, qualifiedAt30s)
        assertEquals(3, qualifiedAt10s)
    }

    @Test
    fun timezoneBoundary_assignsUtcEventToCorrectLocalMonthAndDay() {
        // 2026-03-31 23:30 UTC is:
        //  - April 1, 2026 08:30 in Asia/Tokyo (+09:00)
        //  - March 31, 2026 16:30 in America/Los_Angeles (-07:00)
        val boundaryEvent = makeEvent(isoUtc = "2026-03-31T23:30:00Z")

        val tokyoZone = ZoneId.of("Asia/Tokyo")
        val laZone = ZoneId.of("America/Los_Angeles")

        assertEquals(YearMonth.of(2026, 4), ReplayAnalyticsEngine.eventYearMonth(boundaryEvent, tokyoZone))
        assertEquals(LocalDate.of(2026, 4, 1), ReplayAnalyticsEngine.eventLocalDate(boundaryEvent, tokyoZone))
        assertEquals(YearMonth.of(2026, 3), ReplayAnalyticsEngine.eventYearMonth(boundaryEvent, laZone))
        assertEquals(LocalDate.of(2026, 3, 31), ReplayAnalyticsEngine.eventLocalDate(boundaryEvent, laZone))

        val tokyoApril = ReplayAnalyticsEngine.filterByMonth(listOf(boundaryEvent), YearMonth.of(2026, 4), tokyoZone)
        val laApril = ReplayAnalyticsEngine.filterByMonth(listOf(boundaryEvent), YearMonth.of(2026, 4), laZone)
        assertEquals(1, tokyoApril.size)
        assertEquals(0, laApril.size)
    }

    @Test
    fun monthlyAggregationAndStreaks_computeAccurateKpisAndConsecutiveDays() {
        val utc = ZoneId.of("UTC")
        val events = listOf(
            makeEvent(isoUtc = "2026-06-01T08:00:00Z", track = "Song A", artist = "Artist 1", album = "Alb 1", uri = "u1", msPlayed = 180_000L),
            makeEvent(isoUtc = "2026-06-02T09:00:00Z", track = "Song A", artist = "Artist 1", album = "Alb 1", uri = "u1", msPlayed = 180_000L),
            makeEvent(isoUtc = "2026-06-03T10:00:00Z", track = "Song B", artist = "Artist 2", album = "Alb 2", uri = "u2", msPlayed = 240_000L),
            // Gap on June 4
            makeEvent(isoUtc = "2026-06-05T11:00:00Z", track = "Song A", artist = "Artist 1", album = "Alb 1", uri = "u1", msPlayed = 180_000L),
            makeEvent(isoUtc = "2026-06-06T12:00:00Z", track = "Song C", artist = "Artist 2", album = "Alb 2", uri = "u3", msPlayed = 60_000L)
        )

        val stats = ReplayAnalyticsEngine.computeMonthlyDashboard(
            allEvents = events,
            yearMonth = YearMonth.of(2026, 6),
            thresholdMs = 30_000L,
            zoneId = utc,
            referenceDate = LocalDate.of(2026, 6, 6)
        )

        assertEquals(5, stats.totalPlayEvents)
        assertEquals(5, stats.qualifiedPlays)
        assertEquals(3, stats.uniqueTracks)
        assertEquals(2, stats.uniqueArtists)
        assertEquals(2, stats.uniqueAlbums)
        assertEquals(14.0, stats.duration.totalMinutes, 0.01)
        assertEquals(2, stats.streaks.currentStreakDays)
        assertEquals(3, stats.streaks.longestStreakDays)
    }

    @Test
    fun historicalImport_parsesExtendedAndLegacyFormatsSkipsPodcastsAndLogsMalformed() {
        val sampleJson = """
            [
              {
                "ts": "2026-04-12T18:20:00Z",
                "ms_played": 214500,
                "master_metadata_track_name": "Paper Satellites",
                "master_metadata_album_artist_name": "Kora Vance",
                "master_metadata_album_album_name": "Glass Architecture",
                "spotify_track_uri": "spotify:track:abc123",
                "reason_start": "clickrow",
                "reason_end": "trackdone",
                "skipped": false
              },
              {
                "endTime": "2026-04-12 19:05",
                "artistName": "Solstice Radio",
                "trackName": "Midnight Telemetry",
                "msPlayed": 190000
              },
              {
                "ts": "2026-04-12T20:00:00Z",
                "ms_played": 600000,
                "master_metadata_track_name": null,
                "episode_name": "Tech Podcast Ep 42"
              },
              {
                "ts": "not-a-date",
                "ms_played": 50000,
                "master_metadata_track_name": "Broken Timestamp Song"
              }
            ]
        """.trimIndent()

        val batch = HistoryImportService.parseJsonStream(
            inputStream = ByteArrayInputStream(sampleJson.toByteArray(Charsets.UTF_8)),
            fileName = "Streaming_History_Audio_2026.json"
        )

        assertEquals(4, batch.totalRecordsRead)
        assertEquals(2, batch.events.size)
        assertEquals(1, batch.skippedNonMusicCount)
        assertEquals(1, batch.failedRecords.size)
        assertTrue(batch.events[0].durationIsExact)
        assertEquals(214_500L, batch.events[0].msPlayed)
        assertEquals("Paper Satellites", batch.events[0].trackName)
        assertEquals("Solstice Radio", batch.events[1].artistName)
        assertFalse(batch.events[0].skipped ?: true)
    }

    @Test
    fun rankingsDiscoveriesAndWrapped_calculateOrderComebacksAndTwelveSlidesNineAwards() {
        val utc = ZoneId.of("UTC")
        val events = listOf(
            // Earlier play > 3 months ago for comeback detection
            makeEvent(isoUtc = "2026-01-10T10:00:00Z", track = "Old Gem", artist = "Juniper Haze", album = "Dust", uri = "u_old", msPlayed = 200_000L),
            // Current month (May 2026) plays
            makeEvent(isoUtc = "2026-05-05T23:10:00Z", track = "Old Gem", artist = "Juniper Haze", album = "Dust", uri = "u_old", msPlayed = 200_000L),
            makeEvent(isoUtc = "2026-05-06T14:00:00Z", track = "Anthem", artist = "Nadia K", album = "Pulse", uri = "u_top", msPlayed = 240_000L),
            makeEvent(isoUtc = "2026-05-06T14:05:00Z", track = "Anthem", artist = "Nadia K", album = "Pulse", uri = "u_top", msPlayed = 240_000L),
            makeEvent(isoUtc = "2026-05-06T16:00:00Z", track = "Anthem", artist = "Nadia K", album = "Pulse", uri = "u_top", msPlayed = 240_000L)
        )

        val mayEvents = ReplayAnalyticsEngine.filterByMonth(events, YearMonth.of(2026, 5), utc)
        val topTracks = ReplayAnalyticsEngine.computeTrackRankings(mayEvents, 30_000L, utc)
        val topArtists = ReplayAnalyticsEngine.computeArtistRankings(mayEvents, events, 30_000L, utc)
        val topAlbums = ReplayAnalyticsEngine.computeAlbumRankings(mayEvents)
        val mayStart = YearMonth.of(2026, 5).atDay(1).atStartOfDay(utc).toInstant().toEpochMilli()
        val discoveries = ReplayAnalyticsEngine.computeDiscoveries(events, mayEvents, mayStart, utc)

        assertEquals("Anthem", topTracks.first().trackName)
        assertEquals(3, topTracks.first().playCount)
        assertEquals("Nadia K", topArtists.first().artistName)
        // Pulse had 2 plays at 14:00 & 14:05 (session 1) and 1 play at 16:00 (session 2, >30 min gap)
        assertEquals(2, topAlbums.first { it.albumName == "Pulse" }.listeningSessionsCount)
        assertEquals(1, discoveries.newArtists.size)
        assertEquals("Nadia K", discoveries.newArtists.first().title)
        assertEquals(1, discoveries.dormantReturningSongs.size)
        assertEquals("Old Gem", discoveries.dormantReturningSongs.first().title)

        val monthlyDeck = WrappedEngine.buildMonthlyWrapped(events, YearMonth.of(2026, 5), 30_000L, utc)
        val yearlyDeck = WrappedEngine.buildYearlyWrapped(events, 2026, 30_000L, utc)
        assertEquals(12, monthlyDeck.slides.size)
        assertEquals(9, monthlyDeck.awards.size)
        assertEquals(12, yearlyDeck.slides.size)
        assertEquals(9, yearlyDeck.awards.size)
        assertNotNull(monthlyDeck.awards.find { it.id == "late_night_companion" })
    }

    @Test
    fun todayListening_filtersOnlyCurrentLocalDayAndComputesTopTrack() {
        val utc = ZoneId.of("UTC")
        val events = listOf(
            makeEvent(isoUtc = "2026-12-11T23:55:00Z", track = "Yesterday Track", uri = "u_y", msPlayed = 180_000L),
            makeEvent(isoUtc = "2026-12-12T08:15:00Z", track = "Morning Anthem", artist = "Solstice Radio", uri = "u_m", msPlayed = 200_000L),
            makeEvent(isoUtc = "2026-12-12T12:30:00Z", track = "Morning Anthem", artist = "Solstice Radio", uri = "u_m", msPlayed = 220_000L),
            makeEvent(isoUtc = "2026-12-12T18:00:00Z", track = "Evening Echo", artist = "Nadia K", uri = "u_e", msPlayed = 15_000L)
        )

        val today = ReplayAnalyticsEngine.computeTodayListening(
            allEvents = events,
            thresholdMs = 30_000L,
            zoneId = utc,
            today = LocalDate.of(2026, 12, 12)
        )

        assertEquals(3, today.playCount)
        assertEquals(2, today.qualifiedPlays)
        assertEquals(2, today.uniqueTracks)
        assertEquals(2, today.uniqueArtists)
        assertEquals("Morning Anthem", today.topTrackName)
        assertEquals("Solstice Radio", today.topArtistName)
    }
}

