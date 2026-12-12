package com.example.services

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.analytics.ReplayAnalyticsEngine
import com.example.analytics.WrappedSlide
import com.example.data.model.ListeningEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Handles JSON listening history export, CSV analytics export, and high-resolution
 * Wrapped PNG story card rendering (Save to Gallery + Android Share Sheet).
 */
object ExportService {

    private val isoFmt = DateTimeFormatter.ISO_INSTANT

    fun buildHistoryJson(events: List<ListeningEvent>): String {
        val root = JSONObject()
        root.put("app", "REPLAY")
        root.put("exportedAt", isoFmt.format(Instant.now()))
        root.put("recordCount", events.size)
        val array = JSONArray()
        for (e in events) {
            val obj = JSONObject()
            obj.put("ts", isoFmt.format(Instant.ofEpochMilli(e.playedAtEpochMs)))
            obj.put("playedAtEpochMs", e.playedAtEpochMs)
            obj.put("master_metadata_track_name", e.trackName)
            obj.put("master_metadata_album_artist_name", e.artistName)
            obj.put("master_metadata_album_album_name", e.albumName)
            if (e.spotifyTrackUri != null) obj.put("spotify_track_uri", e.spotifyTrackUri)
            if (e.msPlayed != null) obj.put("ms_played", e.msPlayed)
            if (e.trackDurationMs != null) obj.put("trackDurationMs", e.trackDurationMs)
            obj.put("durationIsExact", e.durationIsExact)
            obj.put("source", e.source)
            if (e.reasonStart != null) obj.put("reason_start", e.reasonStart)
            if (e.reasonEnd != null) obj.put("reason_end", e.reasonEnd)
            if (e.skipped != null) obj.put("skipped", e.skipped)
            array.put(obj)
        }
        root.put("events", array)
        return root.toString(2)
    }

    fun buildAnalyticsCsv(
        events: List<ListeningEvent>,
        thresholdMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val sb = StringBuilder()
        sb.appendLine("# REPLAY Personal Analytics Export")
        sb.appendLine("# Monthly Summary")
        sb.appendLine("month,play_events,qualified_plays,exact_minutes,estimated_minutes,total_minutes,unique_tracks,unique_artists,top_artist,top_song")
        val months = ReplayAnalyticsEngine.availableMonths(events, zoneId).sorted()
        for (ym in months) {
            val mEvents = ReplayAnalyticsEngine.filterByMonth(events, ym, zoneId)
            val dur = ReplayAnalyticsEngine.computeDurationBreakdown(mEvents)
            val qualified = mEvents.count { it.isQualifiedPlay(thresholdMs) }
            val topArtist = ReplayAnalyticsEngine.computeArtistRankings(mEvents, events, thresholdMs, zoneId, 1).firstOrNull()?.artistName.orEmpty()
            val topSong = ReplayAnalyticsEngine.computeTrackRankings(mEvents, thresholdMs, zoneId, 1).firstOrNull()?.trackName.orEmpty()
            sb.appendLine(
                listOf(
                    ym.toString(),
                    mEvents.size.toString(),
                    qualified.toString(),
                    String.format("%.2f", dur.exactMinutes),
                    String.format("%.2f", dur.estimatedMinutes),
                    String.format("%.2f", dur.totalMinutes),
                    mEvents.map { it.trackKey }.distinct().size.toString(),
                    mEvents.map { it.artistKey }.distinct().size.toString(),
                    csvEscape(topArtist),
                    csvEscape(topSong)
                ).joinToString(",")
            )
        }
        sb.appendLine()
        sb.appendLine("# Top 50 Songs (All-Time)")
        sb.appendLine("rank,track,artist,album,play_events,qualified_plays,exact_minutes,estimated_minutes,confidence")
        val topTracks = ReplayAnalyticsEngine.computeTrackRankings(events, thresholdMs, zoneId, 50)
        for (t in topTracks) {
            sb.appendLine(
                listOf(
                    t.rank.toString(),
                    csvEscape(t.trackName),
                    csvEscape(t.artistName),
                    csvEscape(t.albumName),
                    t.playCount.toString(),
                    t.qualifiedPlays.toString(),
                    String.format("%.2f", t.duration.exactMinutes),
                    String.format("%.2f", t.duration.estimatedMinutes),
                    t.duration.confidenceBadge
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    suspend fun writeTextToUri(context: Context, uri: Uri, content: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open destination file.")
            }
        }

    /**
     * Renders an editorial 1080x1920 PNG poster for any Wrapped story slide.
     */
    fun renderWrappedSlideBitmap(slide: WrappedSlide, periodLabel: String): Bitmap {
        val width = 1080
        val height = 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val accentColor = when (slide.accentIndex % 4) {
            0 -> Color.parseColor("#22E57A")
            1 -> Color.parseColor("#A855F7")
            2 -> Color.parseColor("#FF7A2F")
            else -> Color.parseColor("#38BDF8")
        }
        val secondaryGlow = when (slide.accentIndex % 4) {
            0 -> Color.parseColor("#38BDF8")
            1 -> Color.parseColor("#22E57A")
            2 -> Color.parseColor("#A855F7")
            else -> Color.parseColor("#22E57A")
        }

        // Deep charcoal gradient background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(
                    Color.parseColor("#08090B"),
                    Color.parseColor("#111319"),
                    Color.parseColor("#0A0C10")
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Subtle luminous accent glow orbs
        val orbPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 46
        }
        canvas.drawCircle(width * 0.86f, height * 0.16f, 410f, orbPaint1)

        val orbPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryGlow
            alpha = 34
        }
        canvas.drawCircle(width * 0.14f, height * 0.82f, 380f, orbPaint2)

        // Top editorial frame bar & wordmark
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4F4F6")
            textSize = 42f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.22f
        }
        canvas.drawText("REPLAY", 84f, 132f, brandPaint)

        val periodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 30f
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(periodLabel.uppercase(), width - 84f, 128f, periodPaint)

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#262A32")
            strokeWidth = 3f
        }
        canvas.drawLine(84f, 174f, width - 84f, 174f, dividerPaint)

        // Eyebrow pill
        val eyebrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 32f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.12f
        }
        canvas.drawText(slide.eyebrow.take(44), 84f, 290f, eyebrowPaint)

        // Headline (wrapped safely)
        var cursorY = 330f
        cursorY = drawWrappedText(
            canvas = canvas,
            text = slide.headline,
            x = 84f,
            y = cursorY,
            maxWidth = width - 168,
            textSize = 84f,
            color = Color.parseColor("#F4F4F6"),
            bold = true
        ) + 42f

        // Hero Stat callout
        val heroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 132f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(slide.heroStat.take(18), 84f, cursorY + 112f, heroPaint)
        cursorY += 168f

        // Subheadline
        cursorY = drawWrappedText(
            canvas = canvas,
            text = slide.subheadline,
            x = 84f,
            y = cursorY,
            maxWidth = width - 168,
            textSize = 40f,
            color = Color.parseColor("#B4BAC6"),
            bold = false
        ) + 56f

        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#161920")
        }
        val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A2F3A")
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }

        // Ranked Top 5 list if present
        if (slide.rankedList.isNotEmpty()) {
            for (item in slide.rankedList.take(5)) {
                val rect = RectF(84f, cursorY, width - 84f, cursorY + 132f)
                canvas.drawRoundRect(rect, 28f, 28f, cardBgPaint)
                canvas.drawRoundRect(rect, 28f, 28f, cardBorderPaint)

                val rankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentColor
                    textSize = 44f
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
                canvas.drawText("#${item.rank}", 120f, cursorY + 80f, rankPaint)

                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#F4F4F6")
                    textSize = 38f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                canvas.drawText(item.title.take(26), 212f, cursorY + 60f, titlePaint)

                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#9CA3AF")
                    textSize = 28f
                    typeface = Typeface.SANS_SERIF
                }
                canvas.drawText(item.subtitle.take(36), 212f, cursorY + 104f, subPaint)

                val metricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentColor
                    textSize = 34f
                    typeface = Typeface.MONOSPACE
                    textAlign = Paint.Align.RIGHT
                }
                canvas.drawText(item.metric, width - 120f, cursorY + 78f, metricPaint)

                cursorY += 152f
            }
        } else if (slide.highlights.isNotEmpty()) {
            for ((label, value) in slide.highlights.take(4)) {
                val rect = RectF(84f, cursorY, width - 84f, cursorY + 124f)
                canvas.drawRoundRect(rect, 28f, 28f, cardBgPaint)
                canvas.drawRoundRect(rect, 28f, 28f, cardBorderPaint)

                val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#9CA3AF")
                    textSize = 32f
                    typeface = Typeface.SANS_SERIF
                }
                canvas.drawText(label, 124f, cursorY + 74f, labelPaint)

                val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#F4F4F6")
                    textSize = 38f
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    textAlign = Paint.Align.RIGHT
                }
                canvas.drawText(value.take(22), width - 124f, cursorY + 76f, valPaint)

                cursorY += 144f
            }
        }

        // Footer disclaimer
        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 26f
            typeface = Typeface.MONOSPACE
        }
        val footnote = slide.ruleFootnote ?: "Personal analytics generated locally on device by REPLAY."
        drawWrappedText(
            canvas = canvas,
            text = footnote,
            x = 84f,
            y = height - 180f,
            maxWidth = width - 168,
            textSize = 26f,
            color = Color.parseColor("#7A8291"),
            bold = false
        )
        canvas.drawText(
            "SLIDE ${slide.slideNumber}/${slide.totalSlides}  •  NOT AFFILIATED WITH SPOTIFY",
            84f,
            height - 64f,
            footPaint
        )

        return bitmap
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxWidth: Int,
        textSize: Float,
        color: Int,
        bold: Boolean
    ): Float {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = textSize
            typeface = if (bold) Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) else Typeface.SANS_SERIF
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(8f, 1.0f)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return y + layout.height
    }

    suspend fun saveWrappedSlideToGallery(
        context: Context,
        slide: WrappedSlide,
        periodLabel: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderWrappedSlideBitmap(slide, periodLabel)
            val safeName = "REPLAY_${periodLabel.replace(Regex("[^A-Za-z0-9]"), "_")}_slide_${slide.slideNumber}.png"
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/REPLAY")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("Could not create MediaStore image entry.")
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    "Saved $safeName to Pictures/REPLAY"
                } else {
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "REPLAY")
                    dir.mkdirs()
                    val file = File(dir, safeName)
                    FileOutputStream(file).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    "Saved $safeName"
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    suspend fun createShareableWrappedSlideUri(
        context: Context,
        slide: WrappedSlide,
        periodLabel: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderWrappedSlideBitmap(slide, periodLabel)
            try {
                val exportDir = File(context.cacheDir, "wrapped_exports").apply { mkdirs() }
                val file = File(exportDir, "replay_wrapped_${slide.slideNumber}_${System.currentTimeMillis()}.png")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun csvEscape(raw: String): String {
        val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n')
        return if (needsQuotes) "\"${raw.replace("\"", "\"\"")}\"" else raw
    }
}
