package com.meld.desktop.drive

import com.meld.drive.DriveApi
import com.meld.drive.DriveAuth
import com.meld.drive.driveFileId
import com.metrolist.shared.youtube.playback.PlaybackResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.koin.mp.KoinPlatform
import kotlin.time.Instant

internal fun desktopDriveResource(videoId: String): PlaybackResource? {
    val fileId = driveFileId(videoId) ?: return null
    val auth = KoinPlatform.getKoin().getOrNull<DriveAuth>() ?: return null
    val token = runBlocking(Dispatchers.IO) { auth.validAccessToken() } ?: return null
    return PlaybackResource(
        videoId = videoId,
        url = DriveApi.mediaUrl(fileId),
        headers = mapOf("Authorization" to "Bearer ${token.accessToken}"),
        loudnessDb = null,
        expiresAt = Instant.fromEpochMilliseconds(token.expiresAtMs),
        clientName = "gdrive",
        profileId = "gdrive",
    )
}
