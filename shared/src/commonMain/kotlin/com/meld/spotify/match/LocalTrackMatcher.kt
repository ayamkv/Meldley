package com.meld.spotify.match

import com.meld.spotify.SpotifyTrack
import com.meld.spotify.playback.toMatchQuery
import com.metrolist.shared.model.SongItem
import kotlin.math.abs
import kotlin.math.exp

/**
 * Matches Spotify `spotify:local:` playlist entries against locally scanned
 * device [SongItem]s using title, artist, album, and duration similarity,
 * including untagged filename patterns like `04 - Title.flac` or `Artist - Title.mp3`.
 */
object LocalTrackMatcher {

    data class Result(
        val song: SongItem,
        val lowConfidence: Boolean,
    )

    private val FILE_EXTENSION_REGEX =
        Regex("\\.(mp3|flac|m4a|aac|ogg|opus|wav|alac|wma|aiff)$", RegexOption.IGNORE_CASE)
    private val LEADING_TRACK_NUM_REGEX = Regex("^\\d{1,3}\\s*[-._)]\\s*")

    private const val NO_ARTIST_TITLE_MIN = 0.80
    private const val NO_ARTIST_TOTAL_MIN = 0.80
    private const val DURATION_SCALE_MS = 12_000.0

    fun match(
        track: SpotifyTrack,
        localSongs: List<SongItem>,
    ): Result? {
        if (localSongs.isEmpty() || track.name.isBlank()) return null

        val query = track.toMatchQuery()
        val byId = localSongs.associateBy { it.id }

        // 1. Try TrackMatcher directly on cleaned candidates (handles artist + title + duration + album).
        val candidates =
            localSongs.flatMap { song ->
                val cleaned = cleanLocalTitle(song.title)
                val base =
                    MatchCandidate(
                        id = song.id,
                        title = cleaned,
                        artists = song.artists.map { it.name },
                        album = song.album?.name,
                        durationMs = song.duration?.takeIf { it > 0 }?.let { it * 1000L },
                        explicit = null,
                        kind = CandidateKind.SONG,
                    )
                val split =
                    if (song.artists.isEmpty() && cleaned.contains(" - ")) {
                        val idx = cleaned.indexOf(" - ")
                        val inferredArtist = cleaned.substring(0, idx).trim()
                        val inferredTitle = cleaned.substring(idx + 3).trim()
                        if (inferredArtist.isNotEmpty() && inferredTitle.isNotEmpty()) {
                            base.copy(title = inferredTitle, artists = listOf(inferredArtist))
                        } else {
                            null
                        }
                    } else {
                        null
                    }
                listOfNotNull(base, split)
            }

        TrackMatcher.best(query, candidates)?.let { best ->
            val song = byId[best.candidate.id]
            if (song != null) {
                return Result(song = song, lowConfidence = best.score.confidence == MatchConfidence.LOW)
            }
        }

        // 2. Fallback for untagged local files that have no artist metadata:
        // require a strong title match + compatible duration.
        val normSpotifyTitle = parseTitle(track.name).primary
        if (normSpotifyTitle.isEmpty()) return null
        val spotifyAlbum = track.album?.name?.let { parseTitle(it).primary }.orEmpty()

        var bestSong: SongItem? = null
        var bestScore = Double.NEGATIVE_INFINITY

        for (song in localSongs) {
            if (song.artists.isNotEmpty() && track.artists.isNotEmpty()) continue
            val candTitle = parseTitle(cleanLocalTitle(song.title)).primary
            val titleScore = similarity(normSpotifyTitle, candTitle)
            if (titleScore < NO_ARTIST_TITLE_MIN) continue

            val candDurationSec = song.duration
            val durationScore =
                if (track.durationMs > 0 && candDurationSec != null && candDurationSec > 0) {
                    val deltaMs = abs(track.durationMs - candDurationSec * 1000L)
                    exp(-(deltaMs / DURATION_SCALE_MS) * (deltaMs / DURATION_SCALE_MS))
                } else {
                    0.5
                }
            val albumScore =
                song.album
                    ?.name
                    ?.let { parseTitle(it).primary }
                    ?.takeIf { spotifyAlbum.isNotEmpty() && it.isNotEmpty() }
                    ?.let { similarity(spotifyAlbum, it) }
                    ?: 0.5
            val total = titleScore * 0.70 + durationScore * 0.25 + albumScore * 0.05
            if (total >= NO_ARTIST_TOTAL_MIN && total > bestScore) {
                bestScore = total
                bestSong = song
            }
        }

        return bestSong?.let { Result(song = it, lowConfidence = bestScore < 0.90) }
    }

    internal fun cleanLocalTitle(rawTitle: String): String {
        val withoutExt = rawTitle.trim().replace(FILE_EXTENSION_REGEX, "")
        return withoutExt.replace(LEADING_TRACK_NUM_REGEX, "").trim()
    }
}
