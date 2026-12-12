package com.example.services

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.ListeningStorageAdapter
import com.example.data.model.EventSource
import com.example.data.model.ListeningEvent
import com.squareup.moshi.JsonReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.buffer
import okio.source
import java.io.InputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

data class ImportProgress(
    val currentFileIndex: Int,
    val totalFiles: Int,
    val currentFileName: String,
    val parsedRecords: Int,
    val failedRecords: Int,
    val isCommitting: Boolean = false
)

data class FailedRecordInfo(
    val fileName: String,
    val recordIndex: Int,
    val reason: String
)

data class ImportSummary(
    val filesProcessed: Int,
    val totalRecordsRead: Int,
    val insertedCount: Int,
    val upgradedCount: Int,
    val duplicateCount: Int,
    val skippedNonMusicCount: Int,
    val failedRecords: List<FailedRecordInfo>
)

data class ParsedStreamBatch(
    val events: List<ListeningEvent>,
    val totalRecordsRead: Int,
    val skippedNonMusicCount: Int,
    val failedRecords: List<FailedRecordInfo>
)

/**
 * Streaming, tolerant Spotify Listening History JSON importer.
 * Supports:
 *  - Spotify Extended Streaming History (`ts`, `ms_played`, `master_metadata_*`, `spotify_track_uri`, `reason_start`, `reason_end`, `skipped`)
 *  - Legacy Spotify Account Data (`endTime`, `artistName`, `trackName`, `msPlayed`)
 *  - REPLAY exported JSON backups
 */
class HistoryImportService(
    private val storageAdapter: ListeningStorageAdapter
) {
    companion object {
        private val legacyDateTimeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        private val legacyDateTimeSecFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

        /**
         * Pure streaming parser callable directly from JVM unit tests as well as Android ContentResolver.
         */
        fun parseJsonStream(
            inputStream: InputStream,
            fileName: String,
            batchId: String = UUID.randomUUID().toString(),
            legacyZoneId: ZoneId = ZoneOffset.UTC,
            onRecordProgress: ((parsed: Int, failed: Int) -> Unit)? = null
        ): ParsedStreamBatch {
            val events = mutableListOf<ListeningEvent>()
            val failures = mutableListOf<FailedRecordInfo>()
            var totalRead = 0
            var nonMusicSkipped = 0

            val reader = JsonReader.of(inputStream.source().buffer())
            reader.isLenient = true

            val rootToken = reader.peek()
            when (rootToken) {
                JsonReader.Token.BEGIN_ARRAY -> {
                    parseArray(
                        reader = reader,
                        fileName = fileName,
                        batchId = batchId,
                        legacyZoneId = legacyZoneId,
                        events = events,
                        failures = failures,
                        onCounters = { read, nonMusic ->
                            totalRead = read
                            nonMusicSkipped = nonMusic
                            if (read % 200 == 0) onRecordProgress?.invoke(events.size, failures.size)
                        }
                    )
                }
                JsonReader.Token.BEGIN_OBJECT -> {
                    // Support wrapped JSON exports like { "events": [ ... ] }
                    reader.beginObject()
                    var foundArray = false
                    while (reader.hasNext()) {
                        val key = reader.nextName()
                        if ((key == "events" || key == "items" || key == "history") &&
                            reader.peek() == JsonReader.Token.BEGIN_ARRAY
                        ) {
                            foundArray = true
                            parseArray(
                                reader = reader,
                                fileName = fileName,
                                batchId = batchId,
                                legacyZoneId = legacyZoneId,
                                events = events,
                                failures = failures,
                                onCounters = { read, nonMusic ->
                                    totalRead = read
                                    nonMusicSkipped = nonMusic
                                    if (read % 200 == 0) onRecordProgress?.invoke(events.size, failures.size)
                                }
                            )
                        } else {
                            reader.skipValue()
                        }
                    }
                    reader.endObject()
                    if (!foundArray) {
                        failures.add(FailedRecordInfo(fileName, 0, "JSON object did not contain an events/items array."))
                    }
                }
                else -> {
                    failures.add(FailedRecordInfo(fileName, 0, "Root JSON must be an array of listening records."))
                }
            }

            onRecordProgress?.invoke(events.size, failures.size)
            return ParsedStreamBatch(
                events = events,
                totalRecordsRead = totalRead,
                skippedNonMusicCount = nonMusicSkipped,
                failedRecords = failures
            )
        }

        private fun parseArray(
            reader: JsonReader,
            fileName: String,
            batchId: String,
            legacyZoneId: ZoneId,
            events: MutableList<ListeningEvent>,
            failures: MutableList<FailedRecordInfo>,
            onCounters: (read: Int, nonMusic: Int) -> Unit
        ) {
            var index = 0
            var nonMusic = 0
            reader.beginArray()
            while (reader.hasNext()) {
                index++
                if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) {
                    reader.skipValue()
                    failures.add(FailedRecordInfo(fileName, index, "Expected JSON object at entry #$index"))
                    onCounters(index, nonMusic)
                    continue
                }
                try {
                    val map = readFlatObject(reader)
                    when (val outcome = mapRecordToEvent(map, batchId, legacyZoneId)) {
                        is RecordOutcome.Valid -> events.add(outcome.event)
                        is RecordOutcome.NonMusic -> nonMusic++
                        is RecordOutcome.Invalid -> {
                            if (failures.size < 200) {
                                failures.add(FailedRecordInfo(fileName, index, outcome.reason))
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (failures.size < 200) {
                        failures.add(FailedRecordInfo(fileName, index, e.message ?: "Malformed JSON entry"))
                    }
                }
                onCounters(index, nonMusic)
            }
            reader.endArray()
        }

        private fun readFlatObject(reader: JsonReader): Map<String, Any?> {
            val result = HashMap<String, Any?>(16)
            reader.beginObject()
            while (reader.hasNext()) {
                val name = reader.nextName()
                when (reader.peek()) {
                    JsonReader.Token.STRING -> result[name] = reader.nextString()
                    JsonReader.Token.NUMBER -> result[name] = reader.nextString()
                    JsonReader.Token.BOOLEAN -> result[name] = reader.nextBoolean()
                    JsonReader.Token.NULL -> {
                        reader.nextNull<Unit>()
                        result[name] = null
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            return result
        }

        private sealed class RecordOutcome {
            data class Valid(val event: ListeningEvent) : RecordOutcome()
            data object NonMusic : RecordOutcome()
            data class Invalid(val reason: String) : RecordOutcome()
        }

        private fun mapRecordToEvent(
            map: Map<String, Any?>,
            batchId: String,
            legacyZoneId: ZoneId
        ): RecordOutcome {
            // Detect non-music podcast/audiobook entries cleanly (Spotify Extended Streaming History puts track_name=null and episode_name/audiobook_title non-null)
            val episodeName = stringField(map, "episode_name")
            val audiobookTitle = stringField(map, "audiobook_title")

            val trackName = stringField(map, "master_metadata_track_name")
                ?: stringField(map, "trackName")
                ?: stringField(map, "track_name")
                ?: stringField(map, "track")

            if (trackName.isNullOrBlank()) {
                return if (!episodeName.isNullOrBlank() || !audiobookTitle.isNullOrBlank()) {
                    RecordOutcome.NonMusic
                } else {
                    RecordOutcome.Invalid("Missing track name")
                }
            }

            val artistName = stringField(map, "master_metadata_album_artist_name")
                ?: stringField(map, "artistName")
                ?: stringField(map, "artist_name")
                ?: stringField(map, "artist")
                ?: "Unknown Artist"

            val albumName = stringField(map, "master_metadata_album_album_name")
                ?: stringField(map, "albumName")
                ?: stringField(map, "album_name")
                ?: ""

            val uri = stringField(map, "spotify_track_uri")
                ?: stringField(map, "spotifyTrackUri")

            val msPlayed = longField(map, "ms_played")
                ?: longField(map, "msPlayed")

            val timestampMs = parseTimestamp(
                ts = stringField(map, "ts") ?: stringField(map, "played_at"),
                endTime = stringField(map, "endTime"),
                epochMs = longField(map, "playedAtEpochMs"),
                legacyZoneId = legacyZoneId
            ) ?: return RecordOutcome.Invalid("Missing or invalid timestamp (ts / endTime)")

            val exactDuration = msPlayed != null && msPlayed >= 0L
            val fallbackTrackDur = longField(map, "trackDurationMs")
            val source = stringField(map, "source")?.takeIf {
                it == EventSource.IMPORTED_HISTORY || it == EventSource.SPOTIFY_API
            } ?: EventSource.IMPORTED_HISTORY

            val trackKey = ListeningEvent.buildTrackKey(trackName, artistName, uri)
            val event = ListeningEvent(
                dedupeKey = ListeningEvent.buildDedupeKey(trackKey, timestampMs),
                trackKey = trackKey,
                artistKey = ListeningEvent.buildArtistKey(artistName),
                albumKey = ListeningEvent.buildAlbumKey(albumName, artistName),
                playedAtEpochMs = timestampMs,
                trackName = trackName.trim(),
                artistName = artistName.trim(),
                albumName = albumName.trim(),
                spotifyTrackUri = uri,
                albumArtUrl = stringField(map, "albumArtUrl"),
                msPlayed = if (exactDuration) msPlayed else null,
                trackDurationMs = fallbackTrackDur,
                durationIsExact = exactDuration,
                source = source,
                reasonStart = stringField(map, "reason_start") ?: stringField(map, "reasonStart"),
                reasonEnd = stringField(map, "reason_end") ?: stringField(map, "reasonEnd"),
                skipped = boolField(map, "skipped"),
                importedBatchId = batchId
            )
            return RecordOutcome.Valid(event)
        }

        private fun parseTimestamp(
            ts: String?,
            endTime: String?,
            epochMs: Long?,
            legacyZoneId: ZoneId
        ): Long? {
            if (epochMs != null && epochMs > 0L) return epochMs
            if (!ts.isNullOrBlank()) {
                runCatching { return Instant.parse(ts.trim()).toEpochMilli() }
                // Handle ISO strings without trailing Z
                runCatching {
                    return LocalDateTime.parse(ts.trim().replace(" ", "T"))
                        .atZone(legacyZoneId)
                        .toInstant()
                        .toEpochMilli()
                }
            }
            if (!endTime.isNullOrBlank()) {
                val trimmed = endTime.trim()
                runCatching {
                    return LocalDateTime.parse(trimmed, legacyDateTimeFmt)
                        .atZone(legacyZoneId)
                        .toInstant()
                        .toEpochMilli()
                }
                runCatching {
                    return LocalDateTime.parse(trimmed, legacyDateTimeSecFmt)
                        .atZone(legacyZoneId)
                        .toInstant()
                        .toEpochMilli()
                }
            }
            return null
        }

        private fun stringField(map: Map<String, Any?>, key: String): String? =
            (map[key] as? String)?.trim()?.takeIf { it.isNotEmpty() }

        private fun longField(map: Map<String, Any?>, key: String): Long? {
            val v = map[key] ?: return null
            return when (v) {
                is Number -> v.toLong()
                is String -> v.trim().toDoubleOrNull()?.toLong()
                else -> null
            }
        }

        private fun boolField(map: Map<String, Any?>, key: String): Boolean? {
            val v = map[key] ?: return null
            return when (v) {
                is Boolean -> v
                is String -> when (v.lowercase()) {
                    "true" -> true
                    "false" -> false
                    else -> null
                }
                else -> null
            }
        }
    }

    suspend fun importUris(
        context: Context,
        uris: List<Uri>,
        onProgress: (ImportProgress) -> Unit
    ): ImportSummary = withContext(Dispatchers.IO) {
        val batchId = "import-${System.currentTimeMillis()}"
        val allParsed = mutableListOf<ListeningEvent>()
        val allFailures = mutableListOf<FailedRecordInfo>()
        var totalRead = 0
        var nonMusicSkipped = 0

        uris.forEachIndexed { idx, uri ->
            val fileName = resolveFileName(context, uri)
            onProgress(
                ImportProgress(
                    currentFileIndex = idx + 1,
                    totalFiles = uris.size,
                    currentFileName = fileName,
                    parsedRecords = allParsed.size,
                    failedRecords = allFailures.size
                )
            )

            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val batch = parseJsonStream(
                        inputStream = stream,
                        fileName = fileName,
                        batchId = batchId,
                        onRecordProgress = { parsedInFile, failedInFile ->
                            onProgress(
                                ImportProgress(
                                    currentFileIndex = idx + 1,
                                    totalFiles = uris.size,
                                    currentFileName = fileName,
                                    parsedRecords = allParsed.size + parsedInFile,
                                    failedRecords = allFailures.size + failedInFile
                                )
                            )
                        }
                    )
                    allParsed.addAll(batch.events)
                    allFailures.addAll(batch.failedRecords)
                    totalRead += batch.totalRecordsRead
                    nonMusicSkipped += batch.skippedNonMusicCount
                } ?: allFailures.add(FailedRecordInfo(fileName, 0, "Could not open file stream."))
            } catch (e: Exception) {
                allFailures.add(FailedRecordInfo(fileName, 0, e.message ?: "Failed reading JSON file."))
            }
        }

        onProgress(
            ImportProgress(
                currentFileIndex = uris.size,
                totalFiles = uris.size,
                currentFileName = "Deduplicating & saving to local database...",
                parsedRecords = allParsed.size,
                failedRecords = allFailures.size,
                isCommitting = true
            )
        )

        val merge = storageAdapter.mergeAndStoreEvents(allParsed)
        ImportSummary(
            filesProcessed = uris.size,
            totalRecordsRead = totalRead,
            insertedCount = merge.insertedCount,
            upgradedCount = merge.upgradedCount,
            duplicateCount = merge.duplicateCount,
            skippedNonMusicCount = nonMusicSkipped,
            failedRecords = allFailures
        )
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
        return uri.lastPathSegment ?: "history.json"
    }
}
