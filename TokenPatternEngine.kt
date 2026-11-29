package com.tmmdroid.ultimate.core.renamer

import com.tmmdroid.ultimate.core.database.entity.MovieEntity
import com.tmmdroid.ultimate.core.database.entity.TvEpisodeEntity
import com.tmmdroid.ultimate.core.database.entity.TvShowEntity
import com.tmmdroid.ultimate.core.model.HdrFormat
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TokenPatternEngine @Inject constructor() {
    private val illegalFsChars = Regex("[\\\\/:*?\"<>|]")
    private val tokenRegex = Regex("\\$\\{([a-zA-Z0-9_]+)\\}")

    fun renderMoviePattern(pattern: String, movie: MovieEntity, tmdbId: String = "", imdbId: String = "", replacement: String = " "): String {
        val tokens = mapOf(
            "title" to movie.title,
            "originalTitle" to movie.originalTitle,
            "year" to (movie.year?.toString() ?: ""),
            "tmdbId" to tmdbId,
            "imdbId" to imdbId,
            "edition" to movie.edition,
            "videoFormat" to movie.primaryVideoFormat,
            "videoCodec" to movie.primaryVideoCodec,
            "hdrFormat" to if (movie.primaryHdrFormat == HdrFormat.NONE) "" else movie.primaryHdrFormat.name.replace("_", " "),
            "audioCodec" to movie.primaryAudioCodec,
            "audioChannels" to movie.primaryAudioChannels
        )
        return render(pattern, tokens, replacement)
    }

    fun renderEpisodePattern(pattern: String, show: TvShowEntity, episode: TvEpisodeEntity, replacement: String = " "): String {
        val tokens = mapOf(
            "showTitle" to show.title,
            "year" to (show.year?.toString() ?: ""),
            "title" to episode.title,
            "seasonNr" to episode.seasonNumber.toString(),
            "seasonNr2" to episode.seasonNumber.toString().padStart(2, '0'),
            "episodeNr" to episode.episodeNumber.toString(),
            "episodeNr2" to episode.episodeNumber.toString().padStart(2, '0'),
            "absoluteNr" to (episode.absoluteNumber?.toString() ?: ""),
            "videoFormat" to episode.primaryVideoFormat,
            "videoCodec" to episode.primaryVideoCodec,
            "audioCodec" to episode.primaryAudioCodec,
            "audioChannels" to episode.primaryAudioChannels
        )
        return render(pattern, tokens, replacement)
    }

    private fun render(pattern: String, tokens: Map<String, String>, replacement: String): String {
        val replaced = tokenRegex.replace(pattern) { match ->
            tokens[match.groupValues[1]].orEmpty()
        }
        return replaced
            .split("/")
            .joinToString("/") { segment ->
                segment
                    .replace(illegalFsChars, replacement)
                    .replace(Regex("\\[\\s*\\]"), "")
                    .replace(Regex("\\(\\s*\\)"), "")
                    .replace(Regex("\\{tmdb-\\}"), "")
                    .replace(Regex("\\s{2,}"), " ")
                    .trim()
            }
    }
}
