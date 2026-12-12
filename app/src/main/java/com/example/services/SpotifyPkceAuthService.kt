package com.example.services

import android.net.Uri
import android.util.Base64
import com.example.data.local.PreferencesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class SpotifyTokenResult(
    val accessToken: String,
    val refreshToken: String?,
    val expiresInSeconds: Long
)

/**
 * Implements Spotify OAuth 2.0 Authorization Code Flow with PKCE (S256).
 * Never uses or requests a Spotify client secret.
 */
class SpotifyPkceAuthService(
    private val preferencesStore: PreferencesStore,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        const val AUTHORIZE_ENDPOINT = "https://accounts.spotify.com/authorize"
        const val TOKEN_ENDPOINT = "https://accounts.spotify.com/api/token"
        // Least-privilege read scopes: profile, recently played, live currently playing, and historical top snapshots.
        const val SCOPES = "user-read-private user-read-recently-played user-read-currently-playing user-top-read"

        fun generateCodeVerifier(): String {
            val bytes = ByteArray(64)
            SecureRandom().nextBytes(bytes)
            return base64UrlEncode(bytes)
        }

        fun generateState(): String {
            val bytes = ByteArray(24)
            SecureRandom().nextBytes(bytes)
            return base64UrlEncode(bytes)
        }

        fun computeCodeChallengeS256(verifier: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(verifier.toByteArray(Charsets.US_ASCII))
            return base64UrlEncode(digest)
        }

        private fun base64UrlEncode(bytes: ByteArray): String =
            Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    suspend fun prepareAuthorizationUri(clientId: String, redirectUri: String): Result<Uri> {
        val cleanClientId = clientId.trim()
        val cleanRedirect = redirectUri.trim()
        if (cleanClientId.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter your Spotify Client ID before connecting."))
        }
        if (cleanRedirect.isEmpty() || !cleanRedirect.contains("://")) {
            return Result.failure(IllegalArgumentException("Enter a valid Redirect URI (e.g., replay://callback)."))
        }

        val verifier = generateCodeVerifier()
        val state = generateState()
        val challenge = computeCodeChallengeS256(verifier)

        preferencesStore.saveSpotifyConfig(cleanClientId, cleanRedirect)
        preferencesStore.savePkceChallenge(verifier, state)

        val uri = Uri.parse(AUTHORIZE_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", cleanClientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", cleanRedirect)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("state", state)
            .appendQueryParameter("scope", SCOPES)
            .build()

        return Result.success(uri)
    }

    suspend fun handleAuthCallback(callbackUri: Uri): Result<SpotifyTokenResult> = withContext(Dispatchers.IO) {
        val error = callbackUri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("Spotify authorization denied: $error"))
        }

        val code = callbackUri.getQueryParameter("code")
        val returnedState = callbackUri.getQueryParameter("state")
        if (code.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("Missing authorization code in Spotify callback."))
        }

        val prefs = preferencesStore.current()
        if (prefs.pkceAuthState.isNotBlank() && returnedState != prefs.pkceAuthState) {
            return@withContext Result.failure(SecurityException("OAuth state mismatch. Please retry connecting Spotify."))
        }
        if (prefs.pkceCodeVerifier.isBlank() || prefs.spotifyClientId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("PKCE session expired. Please initiate Spotify login again."))
        }

        val form = FormBody.Builder()
            .add("client_id", prefs.spotifyClientId)
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", prefs.spotifyRedirectUri)
            .add("code_verifier", prefs.pkceCodeVerifier)
            .build()

        exchangeToken(form)
    }

    suspend fun refreshAccessTokenIfNeeded(forceRefresh: Boolean = false): Result<String> = withContext(Dispatchers.IO) {
        val prefs = preferencesStore.current()
        if (prefs.spotifyAccessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Spotify is not connected."))
        }
        val now = System.currentTimeMillis()
        val isExpiringSoon = prefs.spotifyTokenExpiresAtMs > 0L && now >= (prefs.spotifyTokenExpiresAtMs - 60_000L)
        if (!forceRefresh && !isExpiringSoon) {
            return@withContext Result.success(prefs.spotifyAccessToken)
        }
        if (prefs.spotifyRefreshToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Spotify session expired. Please reconnect your account."))
        }

        val form = FormBody.Builder()
            .add("client_id", prefs.spotifyClientId)
            .add("grant_type", "refresh_token")
            .add("refresh_token", prefs.spotifyRefreshToken)
            .build()

        exchangeToken(form).map { it.accessToken }
    }

    private suspend fun exchangeToken(formBody: FormBody): Result<SpotifyTokenResult> {
        return try {
            val request = Request.Builder()
                .url(TOKEN_ENDPOINT)
                .post(formBody)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .build()

            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = runCatching {
                        val json = JSONObject(body)
                        json.optString("error_description").ifBlank { json.optString("error") }
                    }.getOrDefault("HTTP ${response.code}")
                    return Result.failure(IllegalStateException("Spotify token exchange failed: $detail"))
                }

                val json = JSONObject(body)
                val accessToken = json.optString("access_token")
                if (accessToken.isBlank()) {
                    return Result.failure(IllegalStateException("Spotify returned an empty access token."))
                }
                val refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() }
                val expiresIn = json.optLong("expires_in", 3600L)
                val expiresAtMs = System.currentTimeMillis() + (expiresIn * 1000L)

                preferencesStore.saveSpotifyTokens(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresAtMs = expiresAtMs
                )

                Result.success(
                    SpotifyTokenResult(
                        accessToken = accessToken,
                        refreshToken = refreshToken,
                        expiresInSeconds = expiresIn
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
