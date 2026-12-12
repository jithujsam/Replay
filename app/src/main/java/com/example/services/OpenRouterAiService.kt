package com.example.services

import com.example.BuildConfig
import com.example.analytics.ListeningIntelligenceReport
import com.example.analytics.MonthlyDashboardStats
import com.example.analytics.TodayListeningStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

enum class AiInsightMode(val label: String, val promptDirective: String) {
    LINER_NOTES(
        label = "Editorial Liner Notes",
        promptDirective = "Write a vivid, magazine-style 3-paragraph music journal review of this listener's month—covering their signature sound, daily cadence, notable shifts, and listening personality. Cite their exact numbers naturally."
    ),
    RECOMMENDATIONS(
        label = "Next-Listen Picks",
        promptDirective = "Recommend 5 specific real songs/albums they haven't played in the provided top list that match their artist palette, time-of-day habits, and diversity profile. For each pick, explain in one crisp sentence why it fits their stats."
    ),
    HABIT_COACH(
        label = "Deep Pattern Audit",
        promptDirective = "Analyze their listening behaviour (streaks, weekday vs weekend, hourly peaks, repeat rate, loyalty vs discovery). Surface 3 sharp, non-obvious observations and 1 fun listening challenge for next month."
    )
}

data class AiInsightResponse(
    val title: String,
    val content: String,
    val modelUsed: String,
    val generatedAtMs: Long
)

/**
 * OpenRouter REST API client powered by `openai/gpt-5-nano`.
 * API key is injected securely at build time via BuildConfig.OPENROUTER_API_KEY (AI Studio Secrets panel).
 */
class OpenRouterAiService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        const val ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
        const val MODEL_ID = "openai/gpt-5-nano"
        private const val PLACEHOLDER_KEY = "YOUR_OPENROUTER_API_KEY"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    fun isConfigured(): Boolean {
        val key = BuildConfig.OPENROUTER_API_KEY.trim()
        return key.isNotEmpty() && key != PLACEHOLDER_KEY
    }

    suspend fun generateListeningInsight(
        mode: AiInsightMode,
        monthly: MonthlyDashboardStats,
        today: TodayListeningStats,
        intelligence: ListeningIntelligenceReport,
        customQuestion: String? = null
    ): Result<AiInsightResponse> = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.OPENROUTER_API_KEY.trim()
        if (apiKey.isEmpty() || apiKey == PLACEHOLDER_KEY) {
            return@withContext Result.failure(
                IllegalStateException(
                    "OpenRouter API key is missing. Add OPENROUTER_API_KEY in the AI Studio Secrets panel and rebuild."
                )
            )
        }

        val statsContext = buildStatsSummaryPrompt(monthly, today, intelligence)
        val userPrompt = if (!customQuestion.isNullOrBlank()) {
            "Listener question: ${customQuestion.trim()}\n\nAnswer directly, concisely, and insightfully using ONLY the personal listening telemetry below (mentioning exact vs. estimated duration honesty when relevant).\n\n$statsContext"
        } else {
            "${mode.promptDirective}\n\nKeep the formatting clean (short paragraphs or bullet points, no markdown tables). Be grounded strictly in this telemetry:\n\n$statsContext"
        }

        val messages = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("role", "system")
                    put(
                        "content",
                        "You are REPLAY's personal music critic and listening data analyst. Write with the voice of an insightful indie music magazine editor—sharp, warm, concise, and grounded strictly in the provided listening statistics. Never claim to be official Spotify analytics."
                    )
                }
            )
            put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                }
            )
        }

        val payload = JSONObject().apply {
            put("model", MODEL_ID)
            put("messages", messages)
            put("max_tokens", 700)
        }

        val request = Request.Builder()
            .url(ENDPOINT)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .header("HTTP-Referer", "https://replay.personal.app")
            .header("X-Title", "REPLAY Personal Music Analytics")
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errMsg = runCatching {
                        val json = JSONObject(rawBody)
                        json.optJSONObject("error")?.optString("message")
                            ?: json.optString("message")
                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP ${response.code}"
                    return@withContext Result.failure(
                        IllegalStateException("OpenRouter API error: $errMsg")
                    )
                }

                val json = JSONObject(rawBody)
                val choices = json.optJSONArray("choices")
                val messageText = choices
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                    .orEmpty()

                if (messageText.isBlank()) {
                    return@withContext Result.failure(
                        IllegalStateException("OpenRouter returned an empty response. Please try again.")
                    )
                }

                val returnedModel = json.optString("model").ifBlank { MODEL_ID }
                val title = if (!customQuestion.isNullOrBlank()) {
                    "Answer • ${customQuestion.trim().take(42)}"
                } else {
                    "${mode.label} • ${monthly.yearMonth}"
                }

                Result.success(
                    AiInsightResponse(
                        title = title,
                        content = messageText,
                        modelUsed = returnedModel,
                        generatedAtMs = System.currentTimeMillis()
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Could not reach OpenRouter: ${e.message ?: "network error"}", e))
        }
    }

    private fun buildStatsSummaryPrompt(
        monthly: MonthlyDashboardStats,
        today: TodayListeningStats,
        intelligence: ListeningIntelligenceReport
    ): String = buildString {
        appendLine("Selected Month: ${monthly.yearMonth}")
        appendLine("Total Play Events: ${monthly.totalPlayEvents} (Qualified plays: ${monthly.qualifiedPlays})")
        appendLine(
            "Total Listening Time: ${String.format("%.1f", monthly.duration.totalHours)} hours " +
                "(${monthly.duration.totalMinutes.roundToInt()} min; exact=${monthly.duration.exactMinutes.roundToInt()}m, " +
                "estimated=${monthly.duration.estimatedMinutes.roundToInt()}m, precision=${monthly.duration.confidenceBadge})"
        )
        appendLine("Unique Tracks: ${monthly.uniqueTracks}, Unique Artists: ${monthly.uniqueArtists}, Unique Albums: ${monthly.uniqueAlbums}")
        appendLine("Current Streak: ${monthly.streaks.currentStreakDays} days, Longest Streak: ${monthly.streaks.longestStreakDays} days")
        appendLine("Today (${today.date}): ${today.playCount} plays, ${today.duration.totalMinutes.roundToInt()} min, top track today: ${today.topTrackName ?: "none"}")
        appendLine("Top 5 Artists: ${monthly.topFiveArtists.joinToString { "${it.artistName} (${it.duration.totalMinutes.roundToInt()}m, ${String.format("%.1f", it.shareOfListeningPercent)}%)" }}")
        appendLine("Top 5 Songs: ${monthly.topFiveSongs.joinToString { "${it.trackName} by ${it.artistName} (${it.playCount} plays)" }}")
        appendLine("Personality: ${intelligence.personality.label} — ${intelligence.personality.tagline}")
        appendLine(
            "Identity Metrics: Artist Loyalty=${intelligence.identity.artistLoyaltyPercent.roundToInt()}%, " +
                "Discovery Rate=${intelligence.identity.musicDiscoveryRatePercent.roundToInt()}%, " +
                "Repeat Rate=${intelligence.identity.repeatListeningPercent.roundToInt()}%, " +
                "Diversity=${intelligence.identity.musicalDiversityScore}/100"
        )
        val tod = intelligence.behaviour.timeOfDay
        appendLine(
            "Time of Day (min): Morning=${tod.morningMinutes.roundToInt()}, Afternoon=${tod.afternoonMinutes.roundToInt()}, " +
                "Evening=${tod.eveningMinutes.roundToInt()}, Night=${tod.nightMinutes.roundToInt()}"
        )
        appendLine("Rising Artists: ${intelligence.trends.risingArtists.joinToString { it.artistName }.ifBlank { "none" }}")
        appendLine("Fading Artists: ${intelligence.trends.fadingArtists.joinToString { it.artistName }.ifBlank { "none" }}")
    }
}
