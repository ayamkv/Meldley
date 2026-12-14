package com.meld.drive

import com.meld.db.DriveTrackEntity
import com.metrolist.shared.model.AlbumTiny
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.SongItem
import kotlinx.serialization.Serializable

const val DRIVE_SONG_PREFIX = "gdrive_"

fun driveFileId(songId: String): String? =
    songId
        .takeIf { it.startsWith(DRIVE_SONG_PREFIX) }
        ?.removePrefix(DRIVE_SONG_PREFIX)
        ?.takeIf(String::isNotBlank)

@Serializable
data class DriveFolder(
    val id: String,
    val name: String,
)

data class DriveRemoteFile(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val folderPath: String,
    val modifiedTime: String?,
)

data class DriveAccessToken(
    val accessToken: String,
    val expiresAtMs: Long,
)

sealed interface DriveConnectionState {
    data object Disconnected : DriveConnectionState

    data object Connecting : DriveConnectionState

    data class Connected(
        val email: String?,
    ) : DriveConnectionState

    data class Failed(
        val message: String,
    ) : DriveConnectionState
}

data class DriveSyncState(
    val syncing: Boolean = false,
    val indexedCount: Int = 0,
    val lastSyncedAtMs: Long = 0L,
    val error: String? = null,
)

fun DriveTrackEntity.toSong(): SongItem =
    SongItem(
        id = DRIVE_SONG_PREFIX + fileId,
        title = title,
        thumbnail = null,
        artists = listOfNotNull(artist?.takeIf(String::isNotBlank)?.let { ArtistTiny(id = null, name = it) }),
        album = album?.takeIf(String::isNotBlank)?.let { AlbumTiny(id = null, name = it) },
        duration = durationSeconds?.takeIf { it > 0 },
        isLocal = true,
    )

data class ParsedDriveMetadata(
    val title: String,
    val artist: String?,
    val album: String?,
)

/**
 * Extracts title, artist, and album from a Google Drive audio filename and its
 * relative folder path (e.g. `Music/Rekah/Kiamat/04 - 24 Jam Di Fatmawati.flac`).
 */
object DrivePathParser {
    private val AUDIO_EXT_REGEX =
        Regex("\\.(mp3|flac|m4a|aac|ogg|opus|wav|alac|wma|aiff)$", RegexOption.IGNORE_CASE)
    private val LEADING_TRACK_NUM_REGEX = Regex("^(\\d{1,2}-)?\\d{1,3}\\s*[-._)]\\s*")
    private val GENERIC_FOLDER_NAMES =
        setOf("music", "audio", "my drive", "songs", "tracks", "lossless", "flac", "mp3", "downloads", "library", "albums")

    private val AUDIO_EXTENSIONS =
        setOf("mp3", "flac", "m4a", "aac", "ogg", "opus", "wav", "alac", "wma", "aiff")

    fun isAudioFile(
        name: String,
        mimeType: String,
    ): Boolean {
        if (mimeType.startsWith("audio/", ignoreCase = true)) return true
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in AUDIO_EXTENSIONS
    }

    fun parse(
        fileName: String,
        folderPath: String,
    ): ParsedDriveMetadata {
        val base = fileName.trim().replace(AUDIO_EXT_REGEX, "").trim()
        val cleaned = base.replace(LEADING_TRACK_NUM_REGEX, "").trim().ifEmpty { base }

        var title = cleaned
        var artist: String? = null
        var album: String? = null

        // Filename pattern: "Artist - Title"
        if (cleaned.contains(" - ")) {
            val idx = cleaned.indexOf(" - ")
            val left = cleaned.substring(0, idx).trim()
            val right = cleaned.substring(idx + 3).trim()
            if (left.isNotEmpty() && right.isNotEmpty()) {
                artist = left
                title = right
            }
        }

        // Folder path pattern: ".../Artist/Album" or ".../Artist"
        val segments =
            folderPath
                .split('/')
                .map { it.trim() }
                .filter { it.isNotEmpty() && it.lowercase() !in GENERIC_FOLDER_NAMES }

        if (segments.size >= 2) {
            if (album == null) album = segments.last()
            if (artist == null) artist = segments[segments.size - 2]
        } else if (segments.size == 1) {
            if (artist == null) {
                artist = segments.single()
            } else if (album == null && !segments.single().equals(artist, ignoreCase = true)) {
                album = segments.single()
            }
        }

        return ParsedDriveMetadata(
            title = title.ifBlank { fileName },
            artist = artist?.takeIf(String::isNotBlank),
            album = album?.takeIf(String::isNotBlank),
        )
    }
}
