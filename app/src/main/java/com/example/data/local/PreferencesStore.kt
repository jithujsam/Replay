package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.model.AppPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.replayDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "replay_preferences"
)

class PreferencesStore(private val context: Context) {

    private val defaultBuildClientId: String
        get() = BuildConfig.SPOTIFY_CLIENT_ID
            .trim()
            .takeIf { it.isNotEmpty() && it != "YOUR_SPOTIFY_CLIENT_ID" }
            .orEmpty()

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val IS_DEMO_MODE = booleanPreferencesKey("is_demo_mode")
        val QUALIFIED_THRESHOLD_MS = longPreferencesKey("qualified_threshold_ms")
        val SPOTIFY_CLIENT_ID = stringPreferencesKey("spotify_client_id")
        val SPOTIFY_REDIRECT_URI = stringPreferencesKey("spotify_redirect_uri")
        val SPOTIFY_ACCESS_TOKEN = stringPreferencesKey("spotify_access_token")
        val SPOTIFY_REFRESH_TOKEN = stringPreferencesKey("spotify_refresh_token")
        val SPOTIFY_TOKEN_EXPIRES_AT = longPreferencesKey("spotify_token_expires_at")
        val SPOTIFY_USER_ID = stringPreferencesKey("spotify_user_id")
        val SPOTIFY_DISPLAY_NAME = stringPreferencesKey("spotify_display_name")
        val SPOTIFY_AVATAR_URL = stringPreferencesKey("spotify_avatar_url")
        val LAST_SYNCED_AT = longPreferencesKey("last_synced_at")
        val LAST_SYNC_CURSOR = longPreferencesKey("last_sync_cursor")
        val PKCE_CODE_VERIFIER = stringPreferencesKey("pkce_code_verifier")
        val PKCE_AUTH_STATE = stringPreferencesKey("pkce_auth_state")
    }

    val preferencesFlow: Flow<AppPreferences> = context.replayDataStore.data.map { prefs ->
        AppPreferences(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            isDemoMode = prefs[Keys.IS_DEMO_MODE] ?: false,
            qualifiedPlayThresholdMs = prefs[Keys.QUALIFIED_THRESHOLD_MS] ?: 30_000L,
            spotifyClientId = prefs[Keys.SPOTIFY_CLIENT_ID]
                ?.takeIf { it.isNotBlank() } ?: defaultBuildClientId,
            spotifyRedirectUri = prefs[Keys.SPOTIFY_REDIRECT_URI]
                ?.takeIf { it.isNotBlank() } ?: AppPreferences.DEFAULT_REDIRECT_URI,
            spotifyAccessToken = prefs[Keys.SPOTIFY_ACCESS_TOKEN] ?: "",
            spotifyRefreshToken = prefs[Keys.SPOTIFY_REFRESH_TOKEN] ?: "",
            spotifyTokenExpiresAtMs = prefs[Keys.SPOTIFY_TOKEN_EXPIRES_AT] ?: 0L,
            spotifyUserId = prefs[Keys.SPOTIFY_USER_ID] ?: "",
            spotifyDisplayName = prefs[Keys.SPOTIFY_DISPLAY_NAME] ?: "",
            spotifyAvatarUrl = prefs[Keys.SPOTIFY_AVATAR_URL] ?: "",
            lastSyncedAtMs = prefs[Keys.LAST_SYNCED_AT] ?: 0L,
            lastSyncCursorMs = prefs[Keys.LAST_SYNC_CURSOR] ?: 0L,
            pkceCodeVerifier = prefs[Keys.PKCE_CODE_VERIFIER] ?: "",
            pkceAuthState = prefs[Keys.PKCE_AUTH_STATE] ?: ""
        )
    }

    suspend fun current(): AppPreferences = preferencesFlow.first()

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.replayDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setDemoMode(enabled: Boolean) {
        context.replayDataStore.edit { it[Keys.IS_DEMO_MODE] = enabled }
    }

    suspend fun setQualifiedPlayThresholdMs(thresholdMs: Long) {
        context.replayDataStore.edit { it[Keys.QUALIFIED_THRESHOLD_MS] = thresholdMs.coerceIn(5_000L, 120_000L) }
    }

    suspend fun saveSpotifyConfig(clientId: String, redirectUri: String) {
        context.replayDataStore.edit {
            it[Keys.SPOTIFY_CLIENT_ID] = clientId.trim()
            it[Keys.SPOTIFY_REDIRECT_URI] = redirectUri.trim().ifBlank { AppPreferences.DEFAULT_REDIRECT_URI }
        }
    }

    suspend fun savePkceChallenge(verifier: String, state: String) {
        context.replayDataStore.edit {
            it[Keys.PKCE_CODE_VERIFIER] = verifier
            it[Keys.PKCE_AUTH_STATE] = state
        }
    }

    suspend fun saveSpotifyTokens(
        accessToken: String,
        refreshToken: String?,
        expiresAtMs: Long
    ) {
        context.replayDataStore.edit {
            it[Keys.SPOTIFY_ACCESS_TOKEN] = accessToken
            if (!refreshToken.isNullOrBlank()) {
                it[Keys.SPOTIFY_REFRESH_TOKEN] = refreshToken
            }
            it[Keys.SPOTIFY_TOKEN_EXPIRES_AT] = expiresAtMs
            it[Keys.PKCE_CODE_VERIFIER] = ""
            it[Keys.PKCE_AUTH_STATE] = ""
        }
    }

    suspend fun saveSpotifyProfile(userId: String, displayName: String, avatarUrl: String?) {
        context.replayDataStore.edit {
            it[Keys.SPOTIFY_USER_ID] = userId
            it[Keys.SPOTIFY_DISPLAY_NAME] = displayName
            it[Keys.SPOTIFY_AVATAR_URL] = avatarUrl ?: ""
        }
    }

    suspend fun saveSyncMetadata(lastSyncedAtMs: Long, lastSyncCursorMs: Long) {
        context.replayDataStore.edit {
            it[Keys.LAST_SYNCED_AT] = lastSyncedAtMs
            if (lastSyncCursorMs > 0L) {
                it[Keys.LAST_SYNC_CURSOR] = lastSyncCursorMs
            }
        }
    }

    suspend fun disconnectSpotify() {
        context.replayDataStore.edit {
            it[Keys.SPOTIFY_ACCESS_TOKEN] = ""
            it[Keys.SPOTIFY_REFRESH_TOKEN] = ""
            it[Keys.SPOTIFY_TOKEN_EXPIRES_AT] = 0L
            it[Keys.SPOTIFY_USER_ID] = ""
            it[Keys.SPOTIFY_DISPLAY_NAME] = ""
            it[Keys.SPOTIFY_AVATAR_URL] = ""
            it[Keys.LAST_SYNCED_AT] = 0L
            it[Keys.LAST_SYNC_CURSOR] = 0L
            it[Keys.PKCE_CODE_VERIFIER] = ""
            it[Keys.PKCE_AUTH_STATE] = ""
        }
    }

    suspend fun clearAllAppData() {
        context.replayDataStore.edit {
            it[Keys.IS_DEMO_MODE] = false
            it[Keys.LAST_SYNCED_AT] = 0L
            it[Keys.LAST_SYNC_CURSOR] = 0L
            it[Keys.QUALIFIED_THRESHOLD_MS] = 30_000L
        }
    }
}
