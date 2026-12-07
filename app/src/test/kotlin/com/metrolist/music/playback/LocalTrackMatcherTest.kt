package com.metrolist.music.playback

import com.metrolist.spotify.models.SpotifySimpleAlbum
import com.metrolist.spotify.models.SpotifySimpleArtist
import com.metrolist.spotify.models.SpotifyTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LocalTrackMatcherTest {

    private fun localTrack(
        title: String,
        artist: String = "Rekah",
        album: String = "Kiamat",
        durationSec: Int = 435,
    ) = SpotifyTrack(
        id = "spotify:local:$artist:$album:$title:$durationSec",
        name = title,
        artists = if (artist.isNotBlank()) listOf(SpotifySimpleArtist(id = "", name = artist)) else emptyList(),
        album = if (album.isNotBlank()) SpotifySimpleAlbum(id = "", name = album) else null,
        durationMs = durationSec * 1000,
        uri = "spotify:local:$artist:$album:$title:$durationSec",
        isLocal = true,
    )

    @Test
    fun `matches exact local file by title artist album and duration`() {
        val track = localTrack("24 Jam Di Fatmawati", "Rekah", "Kiamat", 435)
        val candidates = listOf(
            LocalTrackMatcher.Candidate("local:1", "Lusa Kiamat", "Rekah", "Kiamat", 269),
            LocalTrackMatcher.Candidate("local:2", "24 Jam Di Fatmawati", "Rekah", "Kiamat", 435),
        )

        val match = LocalTrackMatcher.findBestCandidate(track, candidates)
        assertNotNull(match)
        assertEquals("local:2", match!!.item.id)
    }

    @Test
    fun `uses duration and album to disambiguate versions of same song`() {
        val track = localTrack("Kabar Dari Dasar Botol", "Rekah", "Kiamat", 276)
        val candidates = listOf(
            LocalTrackMatcher.Candidate("local:single", "Kabar Dari Dasar Botol", "Rekah", "Single", 206),
            LocalTrackMatcher.Candidate("local:album", "Kabar Dari Dasar Botol", "Rekah", "Kiamat", 276),
        )

        val match = LocalTrackMatcher.findBestCandidate(track, candidates)
        assertNotNull(match)
        assertEquals("local:album", match!!.item.id)
    }

    @Test
    fun `matches untagged filename with track number and extension`() {
        val track = localTrack("24 Jam Di Fatmawati", "Rekah", "Kiamat", 435)
        val candidates = listOf(
            LocalTrackMatcher.Candidate("local:10", "04 - 24 Jam Di Fatmawati.flac", "", "", 435),
        )

        val match = LocalTrackMatcher.findBestCandidate(track, candidates)
        assertNotNull(match)
        assertEquals("local:10", match!!.item.id)
    }

    @Test
    fun `matches untagged Artist - Title filename`() {
        val track = localTrack("24 Jam Di Fatmawati", "Rekah", "Kiamat", 435)
        val candidates = listOf(
            LocalTrackMatcher.Candidate("local:11", "Rekah - 24 Jam Di Fatmawati.mp3", "", "", 435),
        )

        val match = LocalTrackMatcher.findBestCandidate(track, candidates)
        assertNotNull(match)
        assertEquals("local:11", match!!.item.id)
    }

    @Test
    fun `returns null when no local file matches the title`() {
        val track = localTrack("24 Jam Di Fatmawati", "Rekah", "Kiamat", 435)
        val candidates = listOf(
            LocalTrackMatcher.Candidate("local:1", "Lusa Kiamat", "Rekah", "Kiamat", 269),
            LocalTrackMatcher.Candidate("local:2", "Bursa Arwah", "Rekah", "Kiamat", 250),
        )

        val match = LocalTrackMatcher.findBestCandidate(track, candidates)
        assertNull(match)
    }
}
