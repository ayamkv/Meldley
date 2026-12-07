package com.metrolist.spotify

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyLocalTrackParsingTest {

    @Test
    fun `parses LocalTrackResponseWrapper from fetchPlaylist payload`() {
        val raw = """
            {
              "uid": "d41eec5ced8e6494",
              "itemV2": {
                "__typename": "LocalTrackResponseWrapper",
                "data": {
                  "__typename": "LocalTrack",
                  "albumName": "Kiamat",
                  "artistName": "Rekah",
                  "localTrackDuration": {
                    "totalMilliseconds": 435000
                  },
                  "name": "24 Jam Di Fatmawati",
                  "uri": "spotify:local:Rekah:Kiamat:24+Jam+Di+Fatmawati:435"
                }
              }
            }
        """.trimIndent()

        val item = Spotify.parseGqlPlaylistItem(Json.parseToJsonElement(raw).jsonObject)
        assertNotNull(item)
        item!!

        assertTrue(item.isLocal)
        assertEquals("d41eec5ced8e6494", item.uid)

        val track = item.track
        assertNotNull(track)
        track!!

        assertTrue(track.isLocal)
        assertEquals("spotify:local:Rekah:Kiamat:24+Jam+Di+Fatmawati:435", track.id)
        assertEquals("spotify:local:Rekah:Kiamat:24+Jam+Di+Fatmawati:435", track.uri)
        assertEquals("24 Jam Di Fatmawati", track.name)
        assertEquals(listOf("Rekah"), track.artists.map { it.name })
        assertEquals("Kiamat", track.album?.name)
        assertEquals(435_000, track.durationMs)
    }

    @Test
    fun `falls back to URL-decoded spotify local URI when fields are missing`() {
        val raw = """
            {
              "uid": "f964136f9ecb4e7b",
              "itemV2": {
                "__typename": "LocalTrackResponseWrapper",
                "data": {
                  "__typename": "LocalTrack",
                  "uri": "spotify:local:Rekah:Kiamat:Makar%2FPenghabisan:520"
                }
              }
            }
        """.trimIndent()

        val item = Spotify.parseGqlPlaylistItem(Json.parseToJsonElement(raw).jsonObject)
        assertNotNull(item)
        val track = item!!.track!!

        assertTrue(track.isLocal)
        assertEquals("Makar/Penghabisan", track.name)
        assertEquals(listOf("Rekah"), track.artists.map { it.name })
        assertEquals("Kiamat", track.album?.name)
        assertEquals(520_000, track.durationMs)
    }

    @Test
    fun `regular TrackResponseWrapper remains non-local`() {
        val raw = """
            {
              "uid": "28b8ba22ea00c3b4",
              "itemV2": {
                "__typename": "TrackResponseWrapper",
                "data": {
                  "__typename": "Track",
                  "uri": "spotify:track:3T6m1GwmDJRr9RthfZSxxc",
                  "name": "Melukis Memar Di Langit Ibu",
                  "trackDuration": { "totalMilliseconds": 310133 },
                  "duration": { "totalMilliseconds": 310133 },
                  "artists": {
                    "items": [
                      { "uri": "spotify:artist:123", "profile": { "name": "Rekah" } }
                    ]
                  },
                  "albumOfTrack": {
                    "uri": "spotify:album:456",
                    "name": "Single"
                  }
                }
              }
            }
        """.trimIndent()

        val item = Spotify.parseGqlPlaylistItem(Json.parseToJsonElement(raw).jsonObject)
        assertNotNull(item)
        assertFalse(item!!.isLocal)
        val track = item.track!!
        assertFalse(track.isLocal)
        assertEquals("3T6m1GwmDJRr9RthfZSxxc", track.id)
        assertEquals("Melukis Memar Di Langit Ibu", track.name)
    }
}
