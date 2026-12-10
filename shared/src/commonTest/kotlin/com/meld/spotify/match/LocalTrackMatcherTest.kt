package com.meld.spotify.match

import com.meld.spotify.SpotifyAlbum
import com.meld.spotify.SpotifyArtist
import com.meld.spotify.SpotifyTrack
import com.meld.spotify.parseLocalTrack
import com.metrolist.shared.model.AlbumTiny
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.SongItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalTrackMatcherTest {

    private fun spotifyLocal(
        title: String,
        artist: String = "Rekah",
        album: String = "Kiamat",
        durationSec: Long = 435L,
    ) = SpotifyTrack(
        id = "spotify:local:$artist:$album:$title:$durationSec",
        uri = "spotify:local:$artist:$album:$title:$durationSec",
        name = title,
        artists = if (artist.isNotBlank()) listOf(SpotifyArtist("", "", artist)) else emptyList(),
        album = if (album.isNotBlank()) SpotifyAlbum("", "", album) else null,
        durationMs = durationSec * 1000L,
        explicit = false,
        playable = true,
        isLocal = true,
    )

    private fun deviceSong(
        id: String,
        title: String,
        artist: String? = null,
        album: String? = null,
        durationSec: Long? = null,
    ) = SongItem(
        id = id,
        title = title,
        thumbnail = null,
        artists = listOfNotNull(artist?.let { ArtistTiny(id = null, name = it) }),
        album = album?.let { AlbumTiny(id = null, name = it) },
        duration = durationSec,
        isLocal = true,
    )

    @Test
    fun parsesRealLocalTrackGqlPayloadAndUrlEncodedUri() {
        val raw =
            """
            {
              "__typename": "LocalTrack",
              "albumName": "Kiamat",
              "artistName": "Rekah",
              "localTrackDuration": { "totalMilliseconds": 435000 },
              "name": "24 Jam Di Fatmawati",
              "uri": "spotify:local:Rekah:Kiamat:24+Jam+Di+Fatmawati:435"
            }
            """.trimIndent()
        val parsed = assertNotNull(parseLocalTrack(Json.parseToJsonElement(raw).jsonObject))
        assertTrue(parsed.isLocal)
        assertEquals("spotify:local:Rekah:Kiamat:24+Jam+Di+Fatmawati:435", parsed.id)
        assertEquals("24 Jam Di Fatmawati", parsed.name)
        assertEquals(listOf("Rekah"), parsed.artists.map { it.name })
        assertEquals("Kiamat", parsed.album?.name)
        assertEquals(435_000L, parsed.durationMs)

        val fallbackRaw =
            """
            {
              "__typename": "LocalTrack",
              "uri": "spotify:local:Rekah:Kiamat:Makar%2FPenghabisan:520"
            }
            """.trimIndent()
        val fallback = assertNotNull(parseLocalTrack(Json.parseToJsonElement(fallbackRaw).jsonObject))
        assertEquals("Makar/Penghabisan", fallback.name)
        assertEquals(listOf("Rekah"), fallback.artists.map { it.name })
        assertEquals("Kiamat", fallback.album?.name)
        assertEquals(520_000L, fallback.durationMs)
    }

    @Test
    fun matchesExactAndDisambiguatesByDurationAndAlbum() {
        val track = spotifyLocal("Kabar Dari Dasar Botol", "Rekah", "Kiamat", 276)
        val songs =
            listOf(
                deviceSong("local_1", "Kabar Dari Dasar Botol", "Rekah", "Single", 206),
                deviceSong("local_2", "Kabar Dari Dasar Botol", "Rekah", "Kiamat", 276),
            )
        val matched = assertNotNull(LocalTrackMatcher.match(track, songs))
        assertEquals("local_2", matched.song.id)
    }

    @Test
    fun matchesUntaggedFilenamePatterns() {
        val track = spotifyLocal("24 Jam Di Fatmawati", "Rekah", "Kiamat", 435)
        val numbered = LocalTrackMatcher.match(track, listOf(deviceSong("local_10", "04 - 24 Jam Di Fatmawati.flac", durationSec = 435)))
        assertEquals("local_10", assertNotNull(numbered).song.id)

        val artistTitle = LocalTrackMatcher.match(track, listOf(deviceSong("local_11", "Rekah - 24 Jam Di Fatmawati.mp3", durationSec = 435)))
        assertEquals("local_11", assertNotNull(artistTitle).song.id)
    }

    @Test
    fun rejectsUnrelatedTrackOnSameAlbum() {
        val track = spotifyLocal("24 Jam Di Fatmawati", "Rekah", "Kiamat", 435)
        val songs =
            listOf(
                deviceSong("local_1", "Lusa Kiamat", "Rekah", "Kiamat", 269),
                deviceSong("local_2", "Bursa Arwah", "Rekah", "Kiamat", 250),
            )
        assertNull(LocalTrackMatcher.match(track, songs))
    }
}
