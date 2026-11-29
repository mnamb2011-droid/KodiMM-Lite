package com.tmmdroid.ultimate.core.model

import kotlinx.serialization.Serializable

@Serializable
data class MovieFilterCriteria(
    val searchQuery: String = "",
    val videoFormat: String? = null,
    val videoCodec: String? = null,
    val hdrFormat: HdrFormat? = null,
    val audioCodec: String? = null,
    val minYear: Int? = null,
    val maxYear: Int? = null,
    val minRating: Double? = null,
    val genre: String? = null,
    val studio: String? = null,
    val actor: String? = null,
    val watched: Boolean? = null,
    val missingNfoOnly: Boolean = false,
    val missingPosterOnly: Boolean = false,
    val missingClearlogoOnly: Boolean = false,
    val missingSubtitleOnly: Boolean = false,
    val missingTrailerOnly: Boolean = false,
    val duplicatesOnly: Boolean = false
)

@Serializable
data class ScraperMixConfig(
    val language: String = "ar-EG",
    val fallbackLanguage: String = "en-US",
    val titleSource: ScraperSource = ScraperSource.TMDB,
    val plotSource: ScraperSource = ScraperSource.TMDB,
    val ratingsSource: ScraperSource = ScraperSource.OMDB,
    val artworkSource: ScraperSource = ScraperSource.FANART_TV,
    val tvEpisodeSource: ScraperSource = ScraperSource.TMDB,
    val animeSource: ScraperSource = ScraperSource.ANILIST,
    val tmdbApiKey: String = "",
    val omdbApiKey: String = "",
    val fanartApiKey: String = "",
    val subdlApiKey: String = "",
    val openSubtitlesApiKey: String = "",
    val traktClientId: String = "",
    val traktAccessToken: String = ""
)

@Serializable
data class RenamerTemplateConfig(
    val movieFolderPattern: String = "\${title} (\${year}) {tmdb-\${tmdbId}}",
    val movieFilePattern: String = "\${title} (\${year}) [\${videoFormat} \${videoCodec} \${hdrFormat} \${audioCodec} \${audioChannels}]",
    val tvShowFolderPattern: String = "\${showTitle} (\${year})",
    val tvEpisodePattern: String = "Season \${seasonNr2}/\${showTitle} - S\${seasonNr2}E\${episodeNr2} - \${title}",
    val moveStandaloneToFolder: Boolean = true,
    val cleanupJunkExtensions: List<String> = listOf("txt", "url", "nfo.bak", "exe"),
    val deleteSampleFiles: Boolean = true,
    val replaceIllegalCharsWith: String = " "
)

@Serializable
data class ConsoleLogEntry(
    val timestampMs: Long = System.currentTimeMillis(),
    val level: String = "INFO",
    val tag: String = "TMM",
    val message: String
)
