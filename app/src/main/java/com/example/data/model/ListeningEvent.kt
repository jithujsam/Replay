package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object EventSource {
    const val IMPORTED_HISTORY = "IMPORTED_HISTORY"
    const val SPOTIFY_API = "SPOTIFY_API"
}

@Entity(
    tableName = "listening_events",
    indices = [
        Index(value = ["dedupeKey"], unique = true),
        Index(value = ["playedAtEpochMs"]),
        Index(value = ["trackKey"]),
        Index(value = ["artistKey"]),
        Index(value = ["source"])
    ]
)
data class ListeningEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dedupeKey: String,
    val trackKey: String,
    val artistKey: String,
    val albumKey: String,
    val playedAtEpochMs: Long,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val spotifyTrackUri: String? = null,
    val albumArtUrl: String? = null,
    /** Exact milliseconds listened from Spotify Extended/Account history exports. Null for API events. */
    val msPlayed: Long? = null,
    /** Full track duration from Spotify Web API (estimate only, never exact listened ms). */
    val trackDurationMs: Long? = null,
    /** True only when duration reflects exact listened time (ms_played). */
    val durationIsExact: Boolean,
    /** EventSource.IMPORTED_HISTORY or EventSource.SPOTIFY_API */
    val source: String,
    val reasonStart: String? = null,
    val reasonEnd: String? = null,
    val skipped: Boolean? = null,
    val importedBatchId: String? = null
) {
    val exactDurationMs: Long
        get() = if (durationIsExact) (msPlayed ?: 0L).coerceAtLeast(0L) else 0L

    val estimatedDurationMs: Long
        get() = if (!durationIsExact) (trackDurationMs ?: 0L).coerceAtLeast(0L) else 0L

    val displayDurationMs: Long
        get() = if (durationIsExact) exactDurationMs else estimatedDurationMs

    fun isQualifiedPlay(thresholdMs: Long): Boolean {
        return if (durationIsExact) {
            (msPlayed ?: 0L) >= thresholdMs
        } else {
            // Spotify recently-played only logs completed/qualified plays; track duration is an estimate.
            (trackDurationMs ?: thresholdMs) >= thresholdMs
        }
    }

    companion object {
        fun buildTrackKey(trackName: String, artistName: String, spotifyTrackUri: String?): String {
            val cleanUri = spotifyTrackUri?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            if (cleanUri != null) return cleanUri
            return "${normalizeText(trackName)}|${normalizeText(artistName)}"
        }

        fun buildArtistKey(artistName: String): String = normalizeText(artistName)

        fun buildAlbumKey(albumName: String, artistName: String): String =
            "${normalizeText(albumName)}|${normalizeText(artistName)}"

        fun buildDedupeKey(trackKey: String, playedAtEpochMs: Long): String {
            val epochSeconds = playedAtEpochMs / 1000L
            return "$trackKey@$epochSeconds"
        }

        fun normalizeText(input: String): String =
            input.trim().lowercase().replace(Regex("\\s+"), " ")
    }
}

data class AppPreferences(
    val onboardingCompleted: Boolean = false,
    val isDemoMode: Boolean = false,
    val qualifiedPlayThresholdMs: Long = 30_000L,
    val spotifyClientId: String = "",
    val spotifyRedirectUri: String = DEFAULT_REDIRECT_URI,
    val spotifyAccessToken: String = "",
    val spotifyRefreshToken: String = "",
    val spotifyTokenExpiresAtMs: Long = 0L,
    val spotifyUserId: String = "",
    val spotifyDisplayName: String = "",
    val spotifyAvatarUrl: String = "",
    val lastSyncedAtMs: Long = 0L,
    val lastSyncCursorMs: Long = 0L,
    val pkceCodeVerifier: String = "",
    val pkceAuthState: String = ""
) {
    val isSpotifyConnected: Boolean
        get() = spotifyAccessToken.isNotBlank() && spotifyClientId.isNotBlank()

    companion object {
        const val DEFAULT_REDIRECT_URI = "replay://callback"
    }
}

data class MergeInsertResult(
    val insertedCount: Int,
    val upgradedCount: Int,
    val duplicateCount: Int
)
