package com.example.data.local

import com.example.data.model.EventSource
import com.example.data.model.ListeningEvent
import com.example.data.model.MergeInsertResult
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs

/**
 * Storage abstraction layer isolating persistence implementation from services,
 * analytics, and UI so the storage backend remains swappable and easily testable.
 */
interface ListeningStorageAdapter {
    fun observeAllRealEvents(): Flow<List<ListeningEvent>>
    suspend fun getAllRealEventsSnapshot(): List<ListeningEvent>
    suspend fun mergeAndStoreEvents(incoming: List<ListeningEvent>): MergeInsertResult
    suspend fun removeImportedEvents(): Int
    suspend fun clearAllRealEvents(): Int
}

/**
 * Deterministic cross-source deduplication engine:
 * 1. Exact dedupeKey match -> skip duplicate (or upgrade API estimate if incoming has exact ms_played).
 * 2. Cross-source fuzzy match within +/- 90 seconds for the same track (by URI or normalized track+artist):
 *    - Imported history replaces API estimate with exact ms_played while preserving albumArtUrl if missing.
 *    - Incoming API event matching an existing Imported record is skipped to protect exact data.
 */
object EventDeduplicator {
    const val CROSS_SOURCE_WINDOW_MS = 90_000L

    data class DeduplicationPlan(
        val toInsert: List<ListeningEvent>,
        val toUpdate: List<ListeningEvent>,
        val duplicateCount: Int
    )

    fun planMerge(
        existing: List<ListeningEvent>,
        incoming: List<ListeningEvent>
    ): DeduplicationPlan {
        if (incoming.isEmpty()) return DeduplicationPlan(emptyList(), emptyList(), 0)

        val existingByKey = existing.associateBy { it.dedupeKey }.toMutableMap()
        val existingByNameArtist = existing.groupBy { nameArtistIdentity(it) }
            .mapValues { it.value.toMutableList() }
            .toMutableMap()
        val existingByUri = existing.filter { !it.spotifyTrackUri.isNullOrBlank() }
            .groupBy { it.spotifyTrackUri!!.lowercase() }
            .mapValues { it.value.toMutableList() }
            .toMutableMap()

        val seenIncomingKeys = HashSet<String>(incoming.size)
        val toInsert = mutableListOf<ListeningEvent>()
        val updatesById = LinkedHashMap<Long, ListeningEvent>()
        var duplicates = 0

        for (candidate in incoming) {
            // Deduplicate within the incoming batch itself
            if (!seenIncomingKeys.add(candidate.dedupeKey)) {
                duplicates++
                continue
            }

            // 1. Exact dedupeKey check
            val exactMatch = existingByKey[candidate.dedupeKey]
            if (exactMatch != null) {
                val upgraded = tryUpgrade(exactMatch, candidate)
                if (upgraded != null) {
                    updatesById[upgraded.id] = upgraded
                    existingByKey[candidate.dedupeKey] = upgraded
                } else {
                    duplicates++
                }
                continue
            }

            // 2. Cross-source proximity match (handles timestamp skew between Spotify API played_at and Extended History ts)
            val fuzzyMatch = findNearbyMatch(candidate, existingByUri, existingByNameArtist)
            if (fuzzyMatch != null) {
                val upgraded = tryUpgrade(fuzzyMatch, candidate)
                if (upgraded != null) {
                    updatesById[upgraded.id] = upgraded
                    existingByKey[upgraded.dedupeKey] = upgraded
                } else {
                    duplicates++
                }
                continue
            }

            // Brand new event
            toInsert.add(candidate)
            existingByKey[candidate.dedupeKey] = candidate
            existingByNameArtist.getOrPut(nameArtistIdentity(candidate)) { mutableListOf() }.add(candidate)
            candidate.spotifyTrackUri?.lowercase()?.takeIf { it.isNotBlank() }?.let { uri ->
                existingByUri.getOrPut(uri) { mutableListOf() }.add(candidate)
            }
        }

        return DeduplicationPlan(
            toInsert = toInsert,
            toUpdate = updatesById.values.toList(),
            duplicateCount = duplicates
        )
    }

    private fun findNearbyMatch(
        candidate: ListeningEvent,
        byUri: Map<String, List<ListeningEvent>>,
        byNameArtist: Map<String, List<ListeningEvent>>
    ): ListeningEvent? {
        val uriCandidates = candidate.spotifyTrackUri?.lowercase()?.let { byUri[it] }.orEmpty()
        val nameCandidates = byNameArtist[nameArtistIdentity(candidate)].orEmpty()
        val pool = if (uriCandidates.isNotEmpty()) uriCandidates else nameCandidates
        return pool.firstOrNull { existing ->
            abs(existing.playedAtEpochMs - candidate.playedAtEpochMs) <= CROSS_SOURCE_WINDOW_MS
        }
    }

    private fun tryUpgrade(existing: ListeningEvent, incoming: ListeningEvent): ListeningEvent? {
        // Only upgrade an existing persisted Room row (id > 0) when incoming provides exact duration or missing metadata
        if (existing.id == 0L) return null
        val canUpgradeToExact = !existing.durationIsExact && incoming.durationIsExact && incoming.msPlayed != null
        val canEnrichArtwork = existing.albumArtUrl.isNullOrBlank() && !incoming.albumArtUrl.isNullOrBlank()
        val canEnrichUri = existing.spotifyTrackUri.isNullOrBlank() && !incoming.spotifyTrackUri.isNullOrBlank()
        val canEnrichAlbum = existing.albumName.isBlank() && incoming.albumName.isNotBlank()

        if (!canUpgradeToExact && !canEnrichArtwork && !canEnrichUri && !canEnrichAlbum) {
            return null
        }
        return existing.copy(
            msPlayed = if (canUpgradeToExact) incoming.msPlayed else existing.msPlayed,
            durationIsExact = if (canUpgradeToExact) true else existing.durationIsExact,
            source = if (canUpgradeToExact) EventSource.IMPORTED_HISTORY else existing.source,
            reasonStart = incoming.reasonStart ?: existing.reasonStart,
            reasonEnd = incoming.reasonEnd ?: existing.reasonEnd,
            skipped = incoming.skipped ?: existing.skipped,
            albumArtUrl = existing.albumArtUrl ?: incoming.albumArtUrl,
            spotifyTrackUri = existing.spotifyTrackUri ?: incoming.spotifyTrackUri,
            albumName = existing.albumName.ifBlank { incoming.albumName },
            importedBatchId = incoming.importedBatchId ?: existing.importedBatchId
        )
    }

    private fun nameArtistIdentity(event: ListeningEvent): String =
        "${ListeningEvent.normalizeText(event.trackName)}|${ListeningEvent.normalizeText(event.artistName)}"
}

class RoomListeningStorageAdapter(
    private val dao: ListeningEventDao
) : ListeningStorageAdapter {

    override fun observeAllRealEvents(): Flow<List<ListeningEvent>> = dao.observeAllEvents()

    override suspend fun getAllRealEventsSnapshot(): List<ListeningEvent> = dao.getAllEventsSnapshot()

    override suspend fun mergeAndStoreEvents(incoming: List<ListeningEvent>): MergeInsertResult {
        if (incoming.isEmpty()) return MergeInsertResult(0, 0, 0)
        val existing = dao.getAllEventsSnapshot()
        val plan = EventDeduplicator.planMerge(existing, incoming)

        var inserted = 0
        if (plan.toInsert.isNotEmpty()) {
            plan.toInsert.chunked(500).forEach { batch ->
                val rowIds = dao.insertAllIgnore(batch)
                inserted += rowIds.count { it != -1L }
            }
        }
        if (plan.toUpdate.isNotEmpty()) {
            plan.toUpdate.chunked(500).forEach { batch ->
                dao.updateEvents(batch)
            }
        }

        val skippedDueToDbConstraint = (plan.toInsert.size - inserted).coerceAtLeast(0)
        return MergeInsertResult(
            insertedCount = inserted,
            upgradedCount = plan.toUpdate.size,
            duplicateCount = plan.duplicateCount + skippedDueToDbConstraint
        )
    }

    override suspend fun removeImportedEvents(): Int = dao.deleteBySource(EventSource.IMPORTED_HISTORY)

    override suspend fun clearAllRealEvents(): Int = dao.deleteAll()
}
