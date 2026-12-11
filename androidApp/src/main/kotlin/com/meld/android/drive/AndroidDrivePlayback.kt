package com.meld.android.drive

import com.meld.drive.DriveApi
import com.meld.drive.DriveAuth
import com.meld.drive.driveFileId
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.youtube.playback.PlaybackResource
import org.koin.mp.KoinPlatform
import kotlin.time.Instant

/**
 * Resolves an indexed Google Drive song (`gdrive_<fileId>`) into an authenticated
 * [PlaybackResource] for ExoPlayer.
 */
internal suspend fun driveFileResource(song: SongItem): PlaybackResource? {
    val fileId = driveFileId(song.id) ?: return null
    val auth = KoinPlatform.getKoin().getOrNull<DriveAuth>() ?: return null
    val token = auth.validAccessToken() ?: return null
    return PlaybackResource(
        videoId = song.id,
        url = DriveApi.mediaUrl(fileId),
        headers = mapOf("Authorization" to "Bearer ${token.accessToken}"),
        loudnessDb = null,
        expiresAt = Instant.fromEpochMilliseconds(token.expiresAtMs),
        clientName = "gdrive",
        profileId = "gdrive",
        requireBoundedRange = false,
        allowPlaybackTrackingFallback = false,
    )
}
