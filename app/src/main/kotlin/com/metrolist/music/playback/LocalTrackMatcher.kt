package com.metrolist.music.playback

import com.metrolist.music.db.entities.Song
import com.metrolist.spotify.SpotifyMapper
import com.metrolist.spotify.models.SpotifyTrack

/**
 * Matches Spotify `spotify:local:` playlist entries against locally scanned
 * audio files using title, artist, album, and duration similarity.
 */
object LocalTrackMatcher {

    data class Candidate(
        val id: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationSec: Int?,
    )

    data class Match<T>(
        val item: T,
        val score: Double,
    )

    private val FILE_EXTENSION_REGEX =
        Regex("\\.(mp3|flac|m4a|aac|ogg|opus|wav|alac|wma|aiff)$", RegexOption.IGNORE_CASE)
    private val LEADING_TRACK_NUM_REGEX = Regex("^\\d{1,3}\\s*[-._)]\\s*")

    private const val MIN_SCORE_WITH_ARTIST = 0.72
    private const val MIN_TITLE_WITH_ARTIST = 0.60
    private const val MIN_SCORE_NO_ARTIST = 0.80
    private const val MIN_TITLE_NO_ARTIST = 0.80

    fun findBestMatch(
        track: SpotifyTrack,
        songs: List<Song>,
    ): Match<Song>? {
        if (songs.isEmpty()) return null
        val candidates = songs.map { song ->
            Candidate(
                id = song.song.id,
                title = song.song.title,
                artist = song.artists.joinToString(", ") { it.name },
                album = song.song.albumName.orEmpty(),
                durationSec = song.song.duration.takeIf { it > 0 },
            )
        }
        val best = findBestCandidate(track, candidates) ?: return null
        val song = songs.firstOrNull { it.song.id == best.item.id } ?: return null
        return Match(item = song, score = best.score)
    }

    fun findBestCandidate(
        track: SpotifyTrack,
        candidates: List<Candidate>,
    ): Match<Candidate>? {
        if (candidates.isEmpty() || track.name.isBlank()) return null

        val spotifyTitle = track.name
        val spotifyArtist = track.artists.joinToString(", ") { it.name }.trim()
        val spotifyAlbum = track.album?.name?.trim().orEmpty()
        val spotifyDurationMs = track.durationMs

        var bestCandidate: Candidate? = null
        var bestScore = Double.NEGATIVE_INFINITY

        for (candidate in candidates) {
            val score = scoreCandidate(
                spotifyTitle = spotifyTitle,
                spotifyArtist = spotifyArtist,
                spotifyAlbum = spotifyAlbum,
                spotifyDurationMs = spotifyDurationMs,
                candidate = candidate,
            ) ?: continue

            if (score > bestScore) {
                bestScore = score
                bestCandidate = candidate
            }
        }

        return bestCandidate?.let { Match(item = it, score = bestScore) }
    }

    private fun scoreCandidate(
        spotifyTitle: String,
        spotifyArtist: String,
        spotifyAlbum: String,
        spotifyDurationMs: Int,
        candidate: Candidate,
    ): Double? {
        val cleanedTitle = cleanLocalTitle(candidate.title)
        val directScore = scorePair(
            spotifyTitle = spotifyTitle,
            spotifyArtist = spotifyArtist,
            spotifyAlbum = spotifyAlbum,
            spotifyDurationMs = spotifyDurationMs,
            candidateTitle = cleanedTitle,
            candidateArtist = candidate.artist.trim(),
            candidateAlbum = candidate.album.trim(),
            candidateDurationSec = candidate.durationSec,
        )

        // Untagged files often encode "Artist - Title" in the filename/title.
        if (candidate.artist.isBlank() && cleanedTitle.contains(" - ")) {
            val splitIndex = cleanedTitle.indexOf(" - ")
            val inferredArtist = cleanedTitle.substring(0, splitIndex).trim()
            val inferredTitle = cleanedTitle.substring(splitIndex + 3).trim()
            if (inferredArtist.isNotEmpty() && inferredTitle.isNotEmpty()) {
                val splitScore = scorePair(
                    spotifyTitle = spotifyTitle,
                    spotifyArtist = spotifyArtist,
                    spotifyAlbum = spotifyAlbum,
                    spotifyDurationMs = spotifyDurationMs,
                    candidateTitle = inferredTitle,
                    candidateArtist = inferredArtist,
                    candidateAlbum = candidate.album.trim(),
                    candidateDurationSec = candidate.durationSec,
                )
                return listOfNotNull(directScore, splitScore).maxOrNull()
            }
        }

        return directScore
    }

    private fun scorePair(
        spotifyTitle: String,
        spotifyArtist: String,
        spotifyAlbum: String,
        spotifyDurationMs: Int,
        candidateTitle: String,
        candidateArtist: String,
        candidateAlbum: String,
        candidateDurationSec: Int?,
    ): Double? {
        val titleScore = SpotifyMapper.stringSimilarity(spotifyTitle, candidateTitle)
        val durationScore = SpotifyMapper.durationSimilarity(spotifyDurationMs, candidateDurationSec)
        val albumScore =
            if (spotifyAlbum.isNotBlank() && candidateAlbum.isNotBlank()) {
                SpotifyMapper.stringSimilarity(spotifyAlbum, candidateAlbum)
            } else {
                0.5
            }

        return if (spotifyArtist.isNotBlank() && candidateArtist.isNotBlank()) {
            if (titleScore < MIN_TITLE_WITH_ARTIST) return null
            val artistScore = SpotifyMapper.stringSimilarity(spotifyArtist, candidateArtist)
            val total = titleScore * 0.50 + artistScore * 0.30 + durationScore * 0.15 + albumScore * 0.05
            total.takeIf { it >= MIN_SCORE_WITH_ARTIST }
        } else {
            if (titleScore < MIN_TITLE_NO_ARTIST) return null
            val total = titleScore * 0.70 + durationScore * 0.25 + albumScore * 0.05
            total.takeIf { it >= MIN_SCORE_NO_ARTIST }
        }
    }

    internal fun cleanLocalTitle(rawTitle: String): String {
        val withoutExt = rawTitle.trim().replace(FILE_EXTENSION_REGEX, "")
        return withoutExt.replace(LEADING_TRACK_NUM_REGEX, "").trim()
    }
}
