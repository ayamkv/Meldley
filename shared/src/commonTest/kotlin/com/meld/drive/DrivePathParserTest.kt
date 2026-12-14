package com.meld.drive

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DrivePathParserTest {

    @Test
    fun parsesArtistAlbumAndTrackNumberFromFolderHierarchy() {
        val parsed = DrivePathParser.parse("04 - 24 Jam Di Fatmawati.flac", "Music/Rekah/Kiamat")
        assertEquals("24 Jam Di Fatmawati", parsed.title)
        assertEquals("Rekah", parsed.artist)
        assertEquals("Kiamat", parsed.album)
    }

    @Test
    fun parsesArtistAndTitleFromFlatFilename() {
        val parsed = DrivePathParser.parse("Rekah - Lusa Kiamat.mp3", "My Drive/Lossless")
        assertEquals("Lusa Kiamat", parsed.title)
        assertEquals("Rekah", parsed.artist)
        assertNull(parsed.album)
    }

    @Test
    fun recognizesAudioByMimeOrExtension() {
        assertTrue(DrivePathParser.isAudioFile("track.bin", "audio/flac"))
        assertTrue(DrivePathParser.isAudioFile("track.flac", "application/octet-stream"))
        assertTrue(DrivePathParser.isAudioFile("track.m4a", "application/octet-stream"))
        assertFalse(DrivePathParser.isAudioFile("cover.jpg", "image/jpeg"))
    }

    @Test
    fun extractsDriveFileIdFromPrefixedSongId() {
        assertEquals("1AbC_dEf", driveFileId("gdrive_1AbC_dEf"))
        assertNull(driveFileId("gdrive_"))
        assertNull(driveFileId("local_42"))
        assertNull(driveFileId("dQw4w9WgXcQ"))
    }

    @Test
    fun buildsOfflineReadonlyOAuthConsentUrl() {
        val url =
            DriveAuth.buildAuthUrl(
                clientId = "test-client.apps.googleusercontent.com",
                redirectUri = "http://127.0.0.1:41234/callback",
                state = "abc123",
            )
        assertTrue(url.startsWith(DriveAuth.AUTH_URL))
        assertTrue(url.contains("client_id=test-client.apps.googleusercontent.com"))
        assertTrue(url.contains("access_type=offline"))
        assertTrue(url.contains("prompt=consent"))
        assertTrue(url.contains("state=abc123"))
        assertTrue(url.contains("drive.readonly"))
    }
}
