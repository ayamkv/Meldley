package com.meld.drive

import com.meld.db.DriveTrackDao
import com.meld.db.DriveTrackEntity
import com.metrolist.shared.model.SongItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * Owns selected Google Drive folders and syncs their audio files into [DriveTrackDao].
 */
class DriveLibraryStore(
    private val auth: DriveAuth,
    private val api: DriveApi,
    private val dao: DriveTrackDao,
    private val scope: CoroutineScope,
    private val loadSelectedFolders: () -> String,
    private val saveSelectedFolders: (String) -> Unit,
    private val loadLastSyncedAt: () -> Long,
    private val saveLastSyncedAt: (Long) -> Unit,
    private val now: () -> Long,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    private val mutableSelectedFolders = MutableStateFlow(decodeFolders(loadSelectedFolders()))
    val selectedFolders: StateFlow<List<DriveFolder>> = mutableSelectedFolders.asStateFlow()

    private val syncing = MutableStateFlow(false)
    private val lastSyncedAt = MutableStateFlow(loadLastSyncedAt())
    private val lastError = MutableStateFlow<String?>(null)
    private var syncJob: Job? = null

    val syncState: StateFlow<DriveSyncState> =
        combine(syncing, dao.countFlow(), lastSyncedAt, lastError) { isSyncing, count, syncedAt, err ->
            DriveSyncState(
                syncing = isSyncing,
                indexedCount = count,
                lastSyncedAtMs = syncedAt,
                error = err,
            )
        }.stateIn(
            scope,
            SharingStarted.Eagerly,
            DriveSyncState(lastSyncedAtMs = loadLastSyncedAt()),
        )

    suspend fun songs(): List<SongItem> = dao.all().map(DriveTrackEntity::toSong)

    suspend fun listFolders(parentId: String = "root"): Result<List<DriveFolder>> =
        runCatching {
            val token = auth.validAccessToken() ?: error("Not signed in to Google Drive")
            api.listFolders(token.accessToken, parentId)
        }

    fun toggleFolder(folder: DriveFolder) {
        val current = mutableSelectedFolders.value
        val updated =
            if (current.any { it.id == folder.id }) {
                current.filterNot { it.id == folder.id }
            } else {
                current + folder
            }
        mutableSelectedFolders.value = updated
        saveSelectedFolders(json.encodeToString(updated))
    }

    fun syncNow() {
        if (syncJob?.isActive == true) return
        syncJob =
            scope.launch {
                syncing.value = true
                lastError.value = null
                try {
                    val token = auth.validAccessToken() ?: error("Not signed in to Google Drive")
                    val folders = mutableSelectedFolders.value
                    if (folders.isEmpty()) {
                        dao.clearAll()
                        val ts = now()
                        lastSyncedAt.value = ts
                        saveLastSyncedAt(ts)
                        return@launch
                    }
                    val indexedAt = now()
                    val allTracks = LinkedHashMap<String, DriveTrackEntity>()
                    for (folder in folders) {
                        val files = api.listAudioFilesRecursive(token.accessToken, folder)
                        for (file in files) {
                            val parsed = DrivePathParser.parse(file.name, file.folderPath)
                            allTracks[file.id] =
                                DriveTrackEntity(
                                    fileId = file.id,
                                    name = file.name,
                                    title = parsed.title,
                                    artist = parsed.artist,
                                    album = parsed.album,
                                    folderPath = file.folderPath,
                                    mimeType = file.mimeType,
                                    sizeBytes = file.sizeBytes,
                                    durationSeconds = null,
                                    modifiedTime = file.modifiedTime,
                                    indexedAt = indexedAt,
                                )
                        }
                    }
                    dao.clearAll()
                    if (allTracks.isNotEmpty()) {
                        dao.upsertAll(allTracks.values.toList())
                    }
                    lastSyncedAt.value = indexedAt
                    saveLastSyncedAt(indexedAt)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError.value = e.message ?: "Sync failed"
                } finally {
                    syncing.value = false
                }
            }
    }

    fun clearAll() {
        syncJob?.cancel()
        mutableSelectedFolders.value = emptyList()
        saveSelectedFolders("[]")
        lastSyncedAt.value = 0L
        saveLastSyncedAt(0L)
        lastError.value = null
        scope.launch { dao.clearAll() }
    }

    private fun decodeFolders(raw: String): List<DriveFolder> =
        runCatching { json.decodeFromString<List<DriveFolder>>(raw) }.getOrDefault(emptyList())
}
