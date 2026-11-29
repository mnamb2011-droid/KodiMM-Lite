package com.tmmdroid.ultimate.core.scraper

import com.tmmdroid.ultimate.core.database.entity.ArtworkEntity
import com.tmmdroid.ultimate.core.database.entity.RatingEntity
import com.tmmdroid.ultimate.core.model.MediaEntityType
import com.tmmdroid.ultimate.core.model.MediaFileType
import com.tmmdroid.ultimate.core.model.ScraperSource
import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.*
import javax.inject.Inject
import javax.inject.Singleton

data class ScrapedMovieData(
    val title: String? = null,
    val originalTitle: String? = null,
    val tagline: String? = null,
    val plot: String? = null,
    val year: Int? = null,
    val releaseDate: String? = null,
    val runtimeMinutes: Int? = null,
    val certification: String? = null,
    val genres: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val tmdbId: Int? = null,
    val imdbId: String? = null,
    val collectionId: Int? = null,
    val collectionTitle: String? = null,
    val trailerUrl: String? = null,
    val ratings: List<RatingEntity> = emptyList(),
    val artworks: List<ArtworkEntity> = emptyList()
)

data class ScrapedCollectionPart(
    val tmdbId: Int,
    val title: String,
    val releaseDate: String?,
    val posterUrl: String?
)

data class ScrapedTvEpisodeData(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val absoluteNumber: Int? = null,
    val title: String,
    val plot: String = "",
    val airedDate: String? = null,
    val runtimeMinutes: Int? = null,
    val thumbUrl: String? = null
)

@Singleton
class TmdbScraper @Inject constructor(
    private val http: HttpClient,
    private val json: Json,
    private val rateLimiter: ScraperRateLimiter,
    private val cache: ScraperResponseCache
) {
    private val baseUrl = "https://api.themoviedb.org/3"
    private val imgBase = "https://image.tmdb.org/t/p/original"

    suspend fun searchAndScrapeMovie(
        query: String,
        year: Int?,
        apiKey: String,
        language: String = "ar-EG",
        ownerId: Long = 0L
    ): ScrapedMovieData? {
        if (apiKey.isBlank()) return null
        val cacheKey = "tmdb_movie_${query}_${year}_$language"
        val searchBody = cache.get(cacheKey) ?: rateLimiter.throttle("tmdb", 250L) {
            http.get("$baseUrl/search/movie") {
                parameter("api_key", apiKey)
                parameter("query", query)
                parameter("language", language)
                year?.let { parameter("year", it) }
            }.bodyAsText().also { cache.put(cacheKey, it) }
        }

        val results = json.parseToJsonElement(searchBody).jsonObject["results"]?.jsonArray ?: return null
        val firstId = results.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.intOrNull ?: return null

        val detailsBody = rateLimiter.throttle("tmdb", 250L) {
            http.get("$baseUrl/movie/$firstId") {
                parameter("api_key", apiKey)
                parameter("language", language)
                parameter("append_to_response", "external_ids,videos,images")
                parameter("include_image_language", "ar,en,null")
            }.bodyAsText()
        }
        val obj = json.parseToJsonElement(detailsBody).jsonObject
        val imdbId = obj["imdb_id"]?.jsonPrimitive?.contentOrNull
            ?: obj["external_ids"]?.jsonObject?.get("imdb_id")?.jsonPrimitive?.contentOrNull
        val collection = obj["belongs_to_collection"]?.jsonObject
        val trailerKey = obj["videos"]?.jsonObject?.get("results")?.jsonArray
            ?.firstOrNull { it.jsonObject["site"]?.jsonPrimitive?.contentOrNull == "YouTube" }
            ?.jsonObject?.get("key")?.jsonPrimitive?.contentOrNull

        val artworks = mutableListOf<ArtworkEntity>()
        obj["poster_path"]?.jsonPrimitive?.contentOrNull?.let { p ->
            artworks += ArtworkEntity(
                ownerType = MediaEntityType.MOVIE, ownerId = ownerId,
                artworkType = MediaFileType.POSTER, remoteUrl = "$imgBase$p",
                languageIso = language.substringBefore("-"), provider = ScraperSource.TMDB, isSelected = true
            )
        }
        obj["backdrop_path"]?.jsonPrimitive?.contentOrNull?.let { b ->
            artworks += ArtworkEntity(
                ownerType = MediaEntityType.MOVIE, ownerId = ownerId,
                artworkType = MediaFileType.FANART, remoteUrl = "$imgBase$b",
                provider = ScraperSource.TMDB, isSelected = true
            )
        }

        val voteAvg = obj["vote_average"]?.jsonPrimitive?.doubleOrNull
        val voteCount = obj["vote_count"]?.jsonPrimitive?.intOrNull ?: 0
        val ratings = if (voteAvg != null && voteAvg > 0) {
            listOf(RatingEntity(ownerType = MediaEntityType.MOVIE, ownerId = ownerId, source = "tmdb", value = voteAvg, maxValue = 10, votes = voteCount, isDefault = true))
        } else emptyList()

        return ScrapedMovieData(
            title = obj["title"]?.jsonPrimitive?.contentOrNull,
            originalTitle = obj["original_title"]?.jsonPrimitive?.contentOrNull,
            tagline = obj["tagline"]?.jsonPrimitive?.contentOrNull,
            plot = obj["overview"]?.jsonPrimitive?.contentOrNull,
            releaseDate = obj["release_date"]?.jsonPrimitive?.contentOrNull,
            year = obj["release_date"]?.jsonPrimitive?.contentOrNull?.take(4)?.toIntOrNull(),
            runtimeMinutes = obj["runtime"]?.jsonPrimitive?.intOrNull,
            genres = obj["genres"]?.jsonArray?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }.orEmpty(),
            studios = obj["production_companies"]?.jsonArray?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }.orEmpty(),
            tmdbId = firstId,
            imdbId = imdbId,
            collectionId = collection?.get("id")?.jsonPrimitive?.intOrNull,
            collectionTitle = collection?.get("name")?.jsonPrimitive?.contentOrNull,
            trailerUrl = trailerKey?.let { "https://www.youtube.com/watch?v=$it" },
            ratings = ratings,
            artworks = artworks
        )
    }

    suspend fun fetchCollectionParts(collectionId: Int, apiKey: String, language: String = "ar-EG"): List<ScrapedCollectionPart> {
        if (apiKey.isBlank()) return emptyList()
        val body = rateLimiter.throttle("tmdb", 250L) {
            http.get("$baseUrl/collection/$collectionId") {
                parameter("api_key", apiKey)
                parameter("language", language)
            }.bodyAsText()
        }
        val parts = json.parseToJsonElement(body).jsonObject["parts"]?.jsonArray ?: return emptyList()
        return parts.mapNotNull { elem ->
            val o = elem.jsonObject
            val id = o["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            ScrapedCollectionPart(
                tmdbId = id,
                title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                releaseDate = o["release_date"]?.jsonPrimitive?.contentOrNull,
                posterUrl = o["poster_path"]?.jsonPrimitive?.contentOrNull?.let { "$imgBase$it" }
            )
        }
    }
}

@Singleton
class OmdbScraper @Inject constructor(
    private val http: HttpClient,
    private val json: Json,
    private val rateLimiter: ScraperRateLimiter,
    private val cache: ScraperResponseCache
) {
    suspend fun fetchRatingsAndCertification(imdbId: String, apiKey: String, ownerType: MediaEntityType, ownerId: Long): Pair<List<RatingEntity>, String?> {
        if (imdbId.isBlank() || apiKey.isBlank()) return emptyList<RatingEntity>() to null
        val cacheKey = "omdb_$imdbId"
        val body = cache.get(cacheKey) ?: rateLimiter.throttle("omdb", 350L) {
            http.get("https://www.omdbapi.com/") {
                parameter("i", imdbId)
                parameter("apikey", apiKey)
            }.bodyAsText().also { cache.put(cacheKey, it) }
        }
        val obj = json.parseToJsonElement(body).jsonObject
        if (obj["Response"]?.jsonPrimitive?.contentOrNull != "True") return emptyList<RatingEntity>() to null

        val ratings = mutableListOf<RatingEntity>()
        val imdbRating = obj["imdbRating"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
        val imdbVotes = obj["imdbVotes"]?.jsonPrimitive?.contentOrNull?.replace(",", "")?.toIntOrNull() ?: 0
        if (imdbRating != null) {
            ratings += RatingEntity(ownerType = ownerType, ownerId = ownerId, source = "imdb", value = imdbRating, maxValue = 10, votes = imdbVotes, isDefault = true)
        }
        obj["Ratings"]?.jsonArray?.forEach { r ->
            val src = r.jsonObject["Source"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val valStr = r.jsonObject["Value"]?.jsonPrimitive?.contentOrNull.orEmpty()
            when {
                src.contains("Rotten Tomatoes", true) -> {
                    valStr.removeSuffix("%").toDoubleOrNull()?.let {
                        ratings += RatingEntity(ownerType = ownerType, ownerId = ownerId, source = "rottentomatoes", value = it, maxValue = 100)
                    }
                }
                src.contains("Metacritic", true) -> {
                    valStr.substringBefore("/").toDoubleOrNull()?.let {
                        ratings += RatingEntity(ownerType = ownerType, ownerId = ownerId, source = "metacritic", value = it, maxValue = 100)
                    }
                }
            }
        }
        val cert = obj["Rated"]?.jsonPrimitive?.contentOrNull?.takeIf { it != "N/A" }
        return ratings to cert
    }
}

@Singleton
class FanartTvScraper @Inject constructor(
    private val http: HttpClient,
    private val json: Json,
    private val rateLimiter: ScraperRateLimiter
) {
    suspend fun fetchMovieArtworks(tmdbOrImdbId: String, apiKey: String, ownerId: Long): List<ArtworkEntity> {
        if (tmdbOrImdbId.isBlank() || apiKey.isBlank()) return emptyList()
        val body = rateLimiter.throttle("fanart", 300L) {
            http.get("https://webservice.fanart.tv/v3/movies/$tmdbOrImdbId") {
                parameter("api_key", apiKey)
            }.bodyAsText()
        }
        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val mapping = listOf(
            "hdmovielogo" to MediaFileType.CLEARLOGO,
            "hdmovieclearart" to MediaFileType.CLEARART,
            "moviedisc" to MediaFileType.DISCART,
            "moviebanner" to MediaFileType.BANNER,
            "movieposter" to MediaFileType.POSTER,
            "moviebackground" to MediaFileType.FANART,
            "moviethumb" to MediaFileType.THUMB
        )
        val result = mutableListOf<ArtworkEntity>()
        for ((key, type) in mapping) {
            obj[key]?.jsonArray?.take(5)?.forEachIndexed { idx, item ->
                val url = item.jsonObject["url"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                val lang = item.jsonObject["lang"]?.jsonPrimitive?.contentOrNull
                result += ArtworkEntity(
                    ownerType = MediaEntityType.MOVIE,
                    ownerId = ownerId,
                    artworkType = type,
                    remoteUrl = url,
                    languageIso = lang,
                    provider = ScraperSource.FANART_TV,
                    isSelected = idx == 0
                )
            }
        }
        return result
    }
}

@Singleton
class TvMazeScraper @Inject constructor(
    private val http: HttpClient,
    private val json: Json,
    private val rateLimiter: ScraperRateLimiter
) {
    suspend fun fetchShowEpisodes(showTitle: String): List<ScrapedTvEpisodeData> {
        val searchBody = rateLimiter.throttle("tvmaze", 350L) {
            http.get("https://api.tvmaze.com/singlesearch/shows") {
                parameter("q", showTitle)
                parameter("embed", "episodes")
            }.bodyAsText()
        }
        val obj = runCatching { json.parseToJsonElement(searchBody).jsonObject }.getOrNull() ?: return emptyList()
        val eps = obj["_embedded"]?.jsonObject?.get("episodes")?.jsonArray ?: return emptyList()
        return eps.mapIndexedNotNull { index, item ->
            val o = item.jsonObject
            val s = o["season"]?.jsonPrimitive?.intOrNull ?: return@mapIndexedNotNull null
            val e = o["number"]?.jsonPrimitive?.intOrNull ?: return@mapIndexedNotNull null
            ScrapedTvEpisodeData(
                seasonNumber = s,
                episodeNumber = e,
                absoluteNumber = index + 1,
                title = o["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                plot = o["summary"]?.jsonPrimitive?.contentOrNull.orEmpty().replace(Regex("<[^>]*>"), ""),
                airedDate = o["airdate"]?.jsonPrimitive?.contentOrNull,
                runtimeMinutes = o["runtime"]?.jsonPrimitive?.intOrNull,
                thumbUrl = o["image"]?.jsonObject?.get("original")?.jsonPrimitive?.contentOrNull
            )
        }
    }
}

@Singleton
class AnimeScrapers @Inject constructor(
    private val http: HttpClient,
    private val json: Json,
    private val rateLimiter: ScraperRateLimiter
) {
    // 100% Free Jikan API (MyAnimeList) — no API key required
    suspend fun searchJikanAnime(title: String): Pair<Int?, Double?> {
        val body = rateLimiter.throttle("jikan", 450L) {
            http.get("https://api.jikan.moe/v4/anime") {
                parameter("q", title)
                parameter("limit", 1)
            }.bodyAsText()
        }
        val first = runCatching {
            json.parseToJsonElement(body).jsonObject["data"]?.jsonArray?.firstOrNull()?.jsonObject
        }.getOrNull() ?: return null to null
        return first["mal_id"]?.jsonPrimitive?.intOrNull to first["score"]?.jsonPrimitive?.doubleOrNull
    }

    // 100% Free AniList GraphQL API — no API key required
    suspend fun searchAniListAnime(title: String): Triple<Int?, String?, Int?> {
        val gql = """
            {"query":"query (${'$'}s: String) { Media(search: ${'$'}s, type: ANIME) { id episodes description(asHtml: false) } }","variables":{"s":${Json.encodeToString(JsonPrimitive.serializer(), JsonPrimitive(title))}}}
        """.trimIndent()
        val body = rateLimiter.throttle("anilist", 400L) {
            http.post("https://graphql.anilist.co") {
                contentType(ContentType.Application.Json)
                setBody(gql)
            }.bodyAsText()
        }
        val media = runCatching {
            json.parseToJsonElement(body).jsonObject["data"]?.jsonObject?.get("Media")?.jsonObject
        }.getOrNull() ?: return Triple(null, null, null)
        return Triple(
            media["id"]?.jsonPrimitive?.intOrNull,
            media["description"]?.jsonPrimitive?.contentOrNull,
            media["episodes"]?.jsonPrimitive?.intOrNull
        )
    }
}
