package com.example.data.cloud

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.model.EventSource
import com.example.data.model.ListeningEvent
import com.example.services.CurrentlyPlayingState
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Listener",
    val spotifyDisplayName: String = "",
    val spotifyUserId: String = "",
    val qualifiedPlayThresholdMs: Long = 30_000L,
    val lastSyncedAtMs: Long = 0L,
    val totalSyncedEvents: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreListeningEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackName: String = "",
    val artistName: String = "",
    val albumName: String = "",
    val spotifyTrackUri: String? = null,
    val albumArtUrl: String? = null,
    val playedAtEpochMs: Long = 0L,
    val exactDurationMs: Long = 0L,
    val estimatedDurationMs: Long = 0L,
    val durationIsExact: Boolean = false,
    val source: String = EventSource.SPOTIFY_API,
    val skipped: Boolean = false,
    val reasonStart: String? = null,
    val reasonEnd: String? = null,
    val dedupKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toLocalListeningEvent(): ListeningEvent {
        val computedTrackKey = ListeningEvent.buildTrackKey(trackName, artistName, spotifyTrackUri)
        val computedArtistKey = ListeningEvent.buildArtistKey(artistName)
        val computedAlbumKey = ListeningEvent.buildAlbumKey(albumName, artistName)
        val computedDedupeKey = dedupKey.ifBlank { ListeningEvent.buildDedupeKey(computedTrackKey, playedAtEpochMs) }
        return ListeningEvent(
            dedupeKey = computedDedupeKey,
            trackKey = computedTrackKey,
            artistKey = computedArtistKey,
            albumKey = computedAlbumKey,
            playedAtEpochMs = playedAtEpochMs,
            trackName = trackName,
            artistName = artistName,
            albumName = albumName,
            spotifyTrackUri = spotifyTrackUri,
            albumArtUrl = albumArtUrl,
            msPlayed = if (durationIsExact) exactDurationMs else null,
            trackDurationMs = if (!durationIsExact) estimatedDurationMs else estimatedDurationMs.takeIf { it > 0L },
            durationIsExact = durationIsExact,
            source = if (source == EventSource.IMPORTED_HISTORY) EventSource.IMPORTED_HISTORY else EventSource.SPOTIFY_API,
            reasonStart = reasonStart,
            reasonEnd = reasonEnd,
            skipped = skipped
        )
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreLivePlaybackState(
    @DocumentId val id: String = "",
    val userId: String = "",
    val playing: Boolean = false,
    val trackName: String = "",
    val artistName: String = "",
    val albumName: String = "",
    val albumArtUrl: String? = null,
    val spotifyTrackUri: String? = null,
    val progressMs: Long = 0L,
    val durationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCurrentlyPlayingState(): CurrentlyPlayingState = CurrentlyPlayingState(
        isPlaying = playing,
        trackName = trackName,
        artistName = artistName,
        albumName = albumName,
        albumArtUrl = albumArtUrl,
        spotifyTrackUri = spotifyTrackUri,
        progressMs = progressMs,
        durationMs = durationMs,
        fetchedAtMs = (updatedAt ?: createdAt)?.toDate()?.time ?: System.currentTimeMillis(),
        isDemo = false
    )
}

class ReplayFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUid != null) {
            check(uid == expectedUid) { "Signed-in user changed; refusing cross-user write." }
        }
        return uid
    }

    fun observeUserProfile(userId: String): Flow<FirestoreUserProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            FirestoreUserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeListeningEvents(userId: String): Flow<List<ListeningEvent>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/listening_events"
        emitAll(
            db.collection("users").document(uid).collection("listening_events")
                .orderBy("playedAtEpochMs", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreListeningEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toLocalListeningEvent() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeLivePlaybackState(userId: String): Flow<CurrentlyPlayingState?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/live_state/current"
        emitAll(
            db.collection("users").document(uid).collection("live_state").document("current")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            FirestoreLivePlaybackState::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.toCurrentlyPlayingState()
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertUserProfile(
        userId: String,
        displayName: String,
        spotifyDisplayName: String? = null,
        spotifyUserId: String? = null,
        qualifiedPlayThresholdMs: Long = 30_000L,
        lastSyncedAtMs: Long? = null,
        totalSyncedEvents: Long? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val safeName = displayName.trim().take(100).ifEmpty { "Listener" }
            val safeThreshold = qualifiedPlayThresholdMs.coerceIn(5_000L, 180_000L)
            val docRef = db.collection("users").document(uid)
            val exists = docRef.get().await().exists()

            if (!exists) {
                val createMap = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", safeName)
                    spotifyDisplayName?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        put("spotifyDisplayName", it.take(120))
                    }
                    spotifyUserId?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        put("spotifyUserId", it.take(120))
                    }
                    put("qualifiedPlayThresholdMs", safeThreshold)
                    if (lastSyncedAtMs != null && lastSyncedAtMs >= 0L) {
                        put("lastSyncedAtMs", lastSyncedAtMs)
                    }
                    if (totalSyncedEvents != null && totalSyncedEvents >= 0L) {
                        put("totalSyncedEvents", totalSyncedEvents)
                    }
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(createMap).await()
            } else {
                val updateMap = buildMap<String, Any> {
                    put("displayName", safeName)
                    spotifyDisplayName?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        put("spotifyDisplayName", it.take(120))
                    }
                    spotifyUserId?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        put("spotifyUserId", it.take(120))
                    }
                    put("qualifiedPlayThresholdMs", safeThreshold)
                    if (lastSyncedAtMs != null && lastSyncedAtMs >= 0L) {
                        put("lastSyncedAtMs", lastSyncedAtMs)
                    }
                    if (totalSyncedEvents != null && totalSyncedEvents >= 0L) {
                        put("totalSyncedEvents", totalSyncedEvents)
                    }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertLivePlaybackState(
        userId: String,
        state: CurrentlyPlayingState
    ): Result<Unit> {
        val path = "users/$userId/live_state/current"
        return try {
            val uid = requireUserId(userId)
            val safeTrack = state.trackName.trim().take(300).ifEmpty { return Result.success(Unit) }
            val safeArtist = state.artistName.trim().take(300).ifEmpty { return Result.success(Unit) }
            val safeAlbum = state.albumName.trim().take(300)
            val safeProgress = state.progressMs.coerceIn(0L, 86_400_000L)
            val safeDuration = state.durationMs.coerceIn(0L, 86_400_000L)

            val docRef = db.collection("users").document(uid)
                .collection("live_state").document("current")
            val exists = docRef.get().await().exists()

            if (!exists) {
                val createMap = buildMap<String, Any> {
                    put("userId", uid)
                    put("playing", state.isPlaying)
                    put("trackName", safeTrack)
                    put("artistName", safeArtist)
                    put("albumName", safeAlbum)
                    state.albumArtUrl?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        put("albumArtUrl", it.take(500))
                    }
                    state.spotifyTrackUri?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        put("spotifyTrackUri", it.take(200))
                    }
                    put("progressMs", safeProgress)
                    put("durationMs", safeDuration)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(createMap).await()
            } else {
                val updateMap = buildMap<String, Any> {
                    put("playing", state.isPlaying)
                    put("trackName", safeTrack)
                    put("artistName", safeArtist)
                    put("albumName", safeAlbum)
                    state.albumArtUrl?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        put("albumArtUrl", it.take(500))
                    }
                    state.spotifyTrackUri?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        put("spotifyTrackUri", it.take(200))
                    }
                    put("progressMs", safeProgress)
                    put("durationMs", safeDuration)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Persists deduplicated listening events to Firestore in safe chunks (max 400 per WriteBatch).
     * Existing documents are skipped or upgraded cleanly via update() to preserve immutable createdAt.
     */
    suspend fun syncListeningEvents(
        userId: String,
        events: List<ListeningEvent>,
        maxEventsToSync: Int = 500
    ): Result<Int> {
        val path = "users/$userId/listening_events"
        if (events.isEmpty()) return Result.success(0)
        return try {
            val uid = requireUserId(userId)
            val collection = db.collection("users").document(uid).collection("listening_events")
            val existingIds = collection.get().await().documents.associateBy { it.id }

            val candidates = events
                .sortedByDescending { it.playedAtEpochMs }
                .take(maxEventsToSync)

            var syncedCount = 0
            candidates.chunked(350).forEach { chunk ->
                val batch = db.batch()
                var batchOps = 0
                for (event in chunk) {
                    val safeTrack = event.trackName.trim().take(300)
                    val safeArtist = event.artistName.trim().take(300)
                    if (safeTrack.isEmpty() || safeArtist.isEmpty() || event.playedAtEpochMs <= 0L) continue

                    val docId = toSafeDocId(event.dedupeKey)
                    val docRef = collection.document(docId)
                    val existingDoc = existingIds[docId]
                    val validSource = if (event.source == EventSource.IMPORTED_HISTORY) {
                        EventSource.IMPORTED_HISTORY
                    } else {
                        EventSource.SPOTIFY_API
                    }

                    if (existingDoc == null) {
                        val createMap = buildMap<String, Any> {
                            put("userId", uid)
                            put("trackName", safeTrack)
                            put("artistName", safeArtist)
                            put("albumName", event.albumName.trim().take(300))
                            event.spotifyTrackUri?.trim()?.takeIf { it.isNotEmpty() }?.let {
                                put("spotifyTrackUri", it.take(200))
                            }
                            event.albumArtUrl?.trim()?.takeIf { it.isNotEmpty() }?.let {
                                put("albumArtUrl", it.take(500))
                            }
                            put("playedAtEpochMs", event.playedAtEpochMs)
                            put("exactDurationMs", event.exactDurationMs.coerceIn(0L, 86_400_000L))
                            put("estimatedDurationMs", event.estimatedDurationMs.coerceIn(0L, 86_400_000L))
                            put("durationIsExact", event.durationIsExact)
                            put("source", validSource)
                            put("skipped", event.skipped == true)
                            event.reasonStart?.trim()?.takeIf { it.isNotEmpty() }?.let {
                                put("reasonStart", it.take(100))
                            }
                            event.reasonEnd?.trim()?.takeIf { it.isNotEmpty() }?.let {
                                put("reasonEnd", it.take(100))
                            }
                            put("dedupKey", event.dedupeKey.trim().take(160).ifEmpty { docId })
                            put("createdAt", FieldValue.serverTimestamp())
                            put("updatedAt", FieldValue.serverTimestamp())
                        }
                        batch.set(docRef, createMap)
                        batchOps++
                        syncedCount++
                    } else {
                        val existingExact = existingDoc.getBoolean("durationIsExact") == true
                        if (!existingExact && event.durationIsExact) {
                            val updateMap = buildMap<String, Any> {
                                put("exactDurationMs", event.exactDurationMs.coerceIn(0L, 86_400_000L))
                                put("durationIsExact", true)
                                put("source", validSource)
                                put("skipped", event.skipped == true)
                                event.reasonStart?.trim()?.takeIf { it.isNotEmpty() }?.let {
                                    put("reasonStart", it.take(100))
                                }
                                event.reasonEnd?.trim()?.takeIf { it.isNotEmpty() }?.let {
                                    put("reasonEnd", it.take(100))
                                }
                                put("updatedAt", FieldValue.serverTimestamp())
                            }
                            batch.update(docRef, updateMap)
                            batchOps++
                            syncedCount++
                        }
                    }
                }
                if (batchOps > 0) {
                    batch.commit().await()
                }
            }
            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearCloudListeningEvents(userId: String, sourceFilter: String? = null): Result<Unit> {
        val path = "users/$userId/listening_events"
        return try {
            val uid = requireUserId(userId)
            val collection = db.collection("users").document(uid).collection("listening_events")
            val docs = if (sourceFilter != null) {
                collection.whereEqualTo("source", sourceFilter).get().await().documents
            } else {
                collection.get().await().documents
            }
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        fun toSafeDocId(rawKey: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(rawKey.toByteArray(Charsets.UTF_8))
            val hex = bytes.take(16).joinToString("") { "%02x".format(it) }
            return "ev_$hex"
        }
    }
}
