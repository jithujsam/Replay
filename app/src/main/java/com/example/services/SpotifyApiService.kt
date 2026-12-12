package com.example.services

import com.example.data.local.ListeningStorageAdapter
import com.example.data.local.PreferencesStore
import com.example.data.model.EventSource
import com.example.data.model.ListeningEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.TimeUnit

data class SpotifyProfile(
    val userId: String,
    val displayName: String,
    val avatarUrl: String?
)

data class SpotifySyncResult(
    val fetchedCount: Int,
    val insertedCount: Int,
    val duplicateCount: Int,
    val upgradedCount: Int,
    val syncedAtMs: Long,
    val note: String
)

data class CurrentlyPlayingState(
    val isPlaying: Boolean,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val albumArtUrl: String?,
    val spotifyTrackUri: String?,
    val progressMs: Long,
    val durationMs: Long,
    val fetchedAtMs: Long,
    val isDemo: Boolean = false
)

data class SpotifyTopEntry(
    val rank: Int,
    val name: String,
    val subtitle: String,
    val imageUrl: String?
)

data class SpotifyHistoricalTopSnapshot(
    val timeRange: String, // short_term, medium_term, long_term
    val label: String,
    val topTracks: List<SpotifyTopEntry>,
    val topArtists: List<SpotifyTopEntry>,
    val fetchedAtMs: Long
)

/**
 * Spotify Web API client implementing:
 * - Current user profile (/v1/me)
 * - Recently played tracks (/v1/me/player/recently-played) with cursor pagination
 * - Incremental sync using stored cursor
 * - Token expiration refresh, HTTP 429 Retry-After rate-limit handling, and 5xx retry backoff
 * - Strict provenance labelling: API events have durationIsExact = false (track duration estimate only)
 */
class SpotifyApiService(
    private val authService: SpotifyPkceAuthService,
    private val preferencesStore: PreferencesStore,
    private val storageAdapter: ListeningStorageAdapter,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private const val API_BASE = "https://api.spotify.com/v1"
        private const val MAX_RETRIES = 3
        private const val MAX_PAGES_PER_SYNC = 4 // Spotify caps recently-played to 50 total items
    }

    suspend fun fetchCurrentProfile(): Result<SpotifyProfile> = withContext(Dispatchers.IO) {
        executeAuthorizedGet("$API_BASE/me").mapCatching { body ->
            val json = JSONObject(body)
            val id = json.optString("id")
            val displayName = json.optString("display_name").ifBlank { id.ifBlank { "Spotify Listener" } }
            val images = json.optJSONArray("images")
            val avatarUrl = if (images != null && images.length() > 0) {
                images.optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() }
            } else null

            preferencesStore.saveSpotifyProfile(id, displayName, avatarUrl)
            SpotifyProfile(id, displayName, avatarUrl)
        }
    }

    suspend fun syncRecentlyPlayed(): Result<SpotifySyncResult> = withContext(Dispatchers.IO) {
        try {
            val prefs = preferencesStore.current()
            if (!prefs.isSpotifyConnected) {
                return@withContext Result.failure(IllegalStateException("Connect your Spotify account first to sync."))
            }

            // Refresh profile silently if missing
            if (prefs.spotifyDisplayName.isBlank()) {
                fetchCurrentProfile()
            }

            val collected = mutableListOf<ListeningEvent>()
            var newestTimestampMs = prefs.lastSyncCursorMs
            var nextUrl: String? = buildRecentlyPlayedUrl(afterCursorMs = prefs.lastSyncCursorMs)
            var pagesFetched = 0

            while (nextUrl != null && pagesFetched < MAX_PAGES_PER_SYNC) {
                val pageResult = executeAuthorizedGet(nextUrl)
                if (pageResult.isFailure) {
                    if (collected.isNotEmpty()) break
                    return@withContext Result.failure(pageResult.exceptionOrNull()!!)
                }

                val json = JSONObject(pageResult.getOrThrow())
                val items = json.optJSONArray("items")
                if (items == null || items.length() == 0) break

                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val event = parseRecentlyPlayedItem(item) ?: continue
                    collected.add(event)
                    if (event.playedAtEpochMs > newestTimestampMs) {
                        newestTimestampMs = event.playedAtEpochMs
                    }
                }

                pagesFetched++
                // Follow Spotify's next cursor link if provided
                val nextHref = json.optString("next").takeIf { it.isNotBlank() && it != "null" }
                nextUrl = nextHref
            }

            val merge = storageAdapter.mergeAndStoreEvents(collected)
            val nowMs = System.currentTimeMillis()
            preferencesStore.saveSyncMetadata(lastSyncedAtMs = nowMs, lastSyncCursorMs = newestTimestampMs)

            val note = if (collected.isEmpty()) {
                "Up to date — no new recently played tracks since last sync."
            } else {
                "Synced ${merge.insertedCount} new plays (${merge.duplicateCount} duplicates skipped). Spotify API returns up to 50 recent items with track-length estimates."
            }

            Result.success(
                SpotifySyncResult(
                    fetchedCount = collected.size,
                    insertedCount = merge.insertedCount,
                    duplicateCount = merge.duplicateCount,
                    upgradedCount = merge.upgradedCount,
                    syncedAtMs = nowMs,
                    note = note
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildRecentlyPlayedUrl(afterCursorMs: Long): String {
        val builder = "$API_BASE/me/player/recently-played".toHttpUrl().newBuilder()
            .addQueryParameter("limit", "50")
        if (afterCursorMs > 0L) {
            builder.addQueryParameter("after", afterCursorMs.toString())
        }
        return builder.build().toString()
    }

    private fun parseRecentlyPlayedItem(item: JSONObject): ListeningEvent? {
        val playedAtRaw = item.optString("played_at").takeIf { it.isNotBlank() } ?: return null
        val playedAtMs = runCatching { Instant.parse(playedAtRaw).toEpochMilli() }.getOrNull() ?: return null
        val track = item.optJSONObject("track") ?: return null
        val trackName = track.optString("name").takeIf { it.isNotBlank() } ?: return null
        val uri = track.optString("uri").takeIf { it.isNotBlank() }
        val durationMs = track.optLong("duration_ms", 0L).takeIf { it > 0L }

        val artistsArray = track.optJSONArray("artists")
        val artistName = buildString {
            if (artistsArray != null && artistsArray.length() > 0) {
                for (i in 0 until artistsArray.length()) {
                    val name = artistsArray.optJSONObject(i)?.optString("name").orEmpty()
                    if (name.isNotBlank()) {
                        if (isNotEmpty()) append(", ")
                        append(name)
                    }
                }
            }
        }.ifBlank { "Unknown Artist" }

        val albumObj = track.optJSONObject("album")
        val albumName = albumObj?.optString("name").orEmpty()
        val albumImages = albumObj?.optJSONArray("images")
        val albumArtUrl = if (albumImages != null && albumImages.length() > 0) {
            albumImages.optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() }
        } else null

        val trackKey = ListeningEvent.buildTrackKey(trackName, artistName, uri)
        return ListeningEvent(
            dedupeKey = ListeningEvent.buildDedupeKey(trackKey, playedAtMs),
            trackKey = trackKey,
            artistKey = ListeningEvent.buildArtistKey(artistName),
            albumKey = ListeningEvent.buildAlbumKey(albumName, artistName),
            playedAtEpochMs = playedAtMs,
            trackName = trackName,
            artistName = artistName,
            albumName = albumName,
            spotifyTrackUri = uri,
            albumArtUrl = albumArtUrl,
            msPlayed = null, // Never fabricate exact ms_played for Spotify API events
            trackDurationMs = durationMs,
            durationIsExact = false,
            source = EventSource.SPOTIFY_API
        )
    }

    suspend fun fetchCurrentlyPlaying(): Result<CurrentlyPlayingState?> = withContext(Dispatchers.IO) {
        val prefs = preferencesStore.current()
        if (!prefs.isSpotifyConnected) {
            return@withContext Result.success(null)
        }
        executeAuthorizedGet("$API_BASE/me/player/currently-playing", allowNoContent = true).mapCatching { body ->
            if (body.isBlank()) return@mapCatching null
            val json = JSONObject(body)
            val item = json.optJSONObject("item") ?: return@mapCatching null
            val trackName = item.optString("name").takeIf { it.isNotBlank() } ?: return@mapCatching null
            val isPlaying = json.optBoolean("is_playing", false)
            val progressMs = json.optLong("progress_ms", 0L).coerceAtLeast(0L)
            val durationMs = item.optLong("duration_ms", 0L).coerceAtLeast(0L)
            val uri = item.optString("uri").takeIf { it.isNotBlank() }

            val artistsArray = item.optJSONArray("artists")
            val artistName = buildString {
                if (artistsArray != null) {
                    for (i in 0 until artistsArray.length()) {
                        val n = artistsArray.optJSONObject(i)?.optString("name").orEmpty()
                        if (n.isNotBlank()) {
                            if (isNotEmpty()) append(", ")
                            append(n)
                        }
                    }
                }
            }.ifBlank { "Unknown Artist" }

            val albumObj = item.optJSONObject("album")
            val albumName = albumObj?.optString("name").orEmpty()
            val images = albumObj?.optJSONArray("images")
            val artUrl = if (images != null && images.length() > 0) {
                images.optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() }
            } else null

            CurrentlyPlayingState(
                isPlaying = isPlaying,
                trackName = trackName,
                artistName = artistName,
                albumName = albumName,
                albumArtUrl = artUrl,
                spotifyTrackUri = uri,
                progressMs = progressMs,
                durationMs = durationMs,
                fetchedAtMs = System.currentTimeMillis()
            )
        }
    }

    suspend fun fetchHistoricalTopSnapshot(timeRange: String): Result<SpotifyHistoricalTopSnapshot> =
        withContext(Dispatchers.IO) {
            val prefs = preferencesStore.current()
            if (!prefs.isSpotifyConnected) {
                return@withContext Result.failure(IllegalStateException("Connect Spotify first to fetch Spotify Top snapshots."))
            }
            val label = when (timeRange) {
                "short_term" -> "Last 4 Weeks"
                "medium_term" -> "Last 6 Months"
                else -> "Long-Term (All-Time)"
            }
            val tracksRes = executeAuthorizedGet("$API_BASE/me/top/tracks?time_range=$timeRange&limit=10")
            if (tracksRes.isFailure) return@withContext Result.failure(tracksRes.exceptionOrNull()!!)

            val artistsRes = executeAuthorizedGet("$API_BASE/me/top/artists?time_range=$timeRange&limit=10")
            if (artistsRes.isFailure) return@withContext Result.failure(artistsRes.exceptionOrNull()!!)

            runCatching {
                val tracksItems = JSONObject(tracksRes.getOrThrow()).optJSONArray("items")
                val topTracks = mutableListOf<SpotifyTopEntry>()
                if (tracksItems != null) {
                    for (i in 0 until tracksItems.length()) {
                        val t = tracksItems.optJSONObject(i) ?: continue
                        val name = t.optString("name").ifBlank { continue }
                        val artistsArr = t.optJSONArray("artists")
                        val artist = artistsArr?.optJSONObject(0)?.optString("name").orEmpty()
                        val art = t.optJSONObject("album")?.optJSONArray("images")
                            ?.optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() }
                        topTracks.add(SpotifyTopEntry(i + 1, name, artist, art))
                    }
                }

                val artistsItems = JSONObject(artistsRes.getOrThrow()).optJSONArray("items")
                val topArtists = mutableListOf<SpotifyTopEntry>()
                if (artistsItems != null) {
                    for (i in 0 until artistsItems.length()) {
                        val a = artistsItems.optJSONObject(i) ?: continue
                        val name = a.optString("name").ifBlank { continue }
                        val genresArr = a.optJSONArray("genres")
                        val genre = if (genresArr != null && genresArr.length() > 0) {
                            genresArr.optString(0)
                        } else "Spotify Top Artist"
                        val img = a.optJSONArray("images")?.optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() }
                        topArtists.add(SpotifyTopEntry(i + 1, name, genre, img))
                    }
                }

                SpotifyHistoricalTopSnapshot(
                    timeRange = timeRange,
                    label = label,
                    topTracks = topTracks,
                    topArtists = topArtists,
                    fetchedAtMs = System.currentTimeMillis()
                )
            }
        }

    private suspend fun executeAuthorizedGet(
        url: String,
        allowNoContent: Boolean = false
    ): Result<String> {
        var attempt = 0
        var forceRefresh = false
        var lastError: Throwable = IllegalStateException("Spotify API request failed.")

        while (attempt < MAX_RETRIES) {
            attempt++
            val tokenResult = authService.refreshAccessTokenIfNeeded(forceRefresh = forceRefresh)
            forceRefresh = false
            if (tokenResult.isFailure) {
                return Result.failure(tokenResult.exceptionOrNull()!!)
            }

            val request = Request.Builder()
                .url(url)
                .get()
                .header("Authorization", "Bearer ${tokenResult.getOrThrow()}")
                .build()

            try {
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    when {
                        allowNoContent && response.code == 204 -> return Result.success("")
                        response.isSuccessful -> return Result.success(body)
                        response.code == 401 -> {
                            forceRefresh = true
                            lastError = IllegalStateException("Spotify access token expired (401).")
                        }
                        response.code == 403 -> {
                            return Result.failure(
                                IllegalStateException("Spotify permission missing (403). Reconnect Spotify in Settings to grant the new playback/top-history permissions.")
                            )
                        }
                        response.code == 429 -> {
                            val retryAfterSec = response.header("Retry-After")?.toLongOrNull() ?: 2L
                            delay((retryAfterSec.coerceIn(1L, 15L)) * 1000L)
                            lastError = IllegalStateException("Spotify API rate limit reached (429).")
                        }
                        response.code in 500..599 -> {
                            delay(500L * attempt)
                            lastError = IllegalStateException("Spotify server error (${response.code}).")
                        }
                        else -> {
                            return Result.failure(
                                IllegalStateException("Spotify API error (${response.code}): ${body.take(180)}")
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                lastError = e
                delay(400L * attempt)
            }
        }

        return Result.failure(lastError)
    }
}
