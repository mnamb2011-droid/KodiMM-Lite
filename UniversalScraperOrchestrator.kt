package com.tmmdroid.ultimate.core.scraper

import com.tmmdroid.ultimate.core.database.dao.MetadataSupportDao
import com.tmmdroid.ultimate.core.database.dao.MovieDao
import com.tmmdroid.ultimate.core.database.dao.MovieSetDao
import com.tmmdroid.ultimate.core.database.entity.*
import com.tmmdroid.ultimate.core.model.MediaEntityType
import com.tmmdroid.ultimate.core.model.ScraperMixConfig
import com.tmmdroid.ultimate.core.model.ScraperSource
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UniversalScraperOrchestrator @Inject constructor(
    private val tmdbScraper: TmdbScraper,
    private val omdbScraper: OmdbScraper,
    private val fanartTvScraper: FanartTvScraper,
    private val tvMazeScraper: TvMazeScraper,
    private val animeScrapers: AnimeScrapers,
    private val movieDao: MovieDao,
    private val movieSetDao: MovieSetDao,
    private val metadataSupportDao: MetadataSupportDao
) {
    /**
     * Mix & Match Universal Scraper with Field Locking enforcement.
     */
    suspend fun scrapeMovie(movie: MovieEntity, config: ScraperMixConfig): MovieEntity {
        val locked = metadataSupportDao.getLockedFieldKeys(MediaEntityType.MOVIE, movie.id).toSet()

        val tmdbData = tmdbScraper.searchAndScrapeMovie(
            query = movie.title,
            year = movie.year,
            apiKey = config.tmdbApiKey,
            language = config.language,
            ownerId = movie.id
        ) ?: return movie

        val allRatings = tmdbData.ratings.toMutableList()
        var certification = tmdbData.certification.orEmpty()

        // Mix & Match: Pull IMDb, Rotten Tomatoes, Metacritic from OMDb
        if (config.ratingsSource == ScraperSource.OMDB && !tmdbData.imdbId.isNullOrBlank()) {
            val (omdbRatings, omdbCert) = omdbScraper.fetchRatingsAndCertification(
                imdbId = tmdbData.imdbId,
                apiKey = config.omdbApiKey,
                ownerType = MediaEntityType.MOVIE,
                ownerId = movie.id
            )
            allRatings.addAll(omdbRatings)
            if (!omdbCert.isNullOrBlank()) certification = omdbCert
        }

        // Mix & Match: Pull Clearlogo/Clearart/Discart/Banner from Fanart.tv
        val allArtworks = tmdbData.artworks.toMutableList()
        if (config.artworkSource == ScraperSource.FANART_TV && tmdbData.tmdbId != null) {
            allArtworks.addAll(
                fanartTvScraper.fetchMovieArtworks(
                    tmdbOrImdbId = tmdbData.tmdbId.toString(),
                    apiKey = config.fanartApiKey,
                    ownerId = movie.id
                )
            )
        }

        // Movie Set / Collection + Missing Movies in Set detection
        var setId = movie.movieSetId
        if (tmdbData.collectionId != null) {
            val existingSet = movieSetDao.getByTmdbCollectionId(tmdbData.collectionId)
            val parts = tmdbScraper.fetchCollectionParts(tmdbData.collectionId, config.tmdbApiKey, config.language)
            val setEntity = (existingSet ?: MovieSetEntity(
                tmdbCollectionId = tmdbData.collectionId,
                title = tmdbData.collectionTitle.orEmpty(),
                sortTitle = tmdbData.collectionTitle.orEmpty(),
                totalMoviesInCollection = parts.size,
                scrapedWith = ScraperSource.TMDB
            )).copy(totalMoviesInCollection = parts.size, updatedAt = System.currentTimeMillis())
            setId = movieSetDao.upsert(setEntity).let { if (it == -1L) existingSet!!.id else it }

            // Insert dimmed Missing Movies placeholders for parts not in local library
            val ownedMovies = movieDao.getAllOwnedMovies()
            parts.filter { it.tmdbId != tmdbData.tmdbId }.forEach { part ->
                val alreadyOwned = ownedMovies.any { it.title.equals(part.title, ignoreCase = true) }
                if (!alreadyOwned) {
                    movieDao.upsert(
                        MovieEntity(
                            movieSetId = setId,
                            isMissingInSet = true,
                            title = part.title,
                            sortTitle = part.title,
                            releaseDate = part.releaseDate,
                            year = part.releaseDate?.take(4)?.toIntOrNull(),
                            scrapedWith = ScraperSource.TMDB
                        )
                    )
                }
            }
        }

        // Respect Field Locking before applying updates
        val updated = movie.copy(
            movieSetId = setId,
            title = if ("title" in locked) movie.title else (tmdbData.title ?: movie.title),
            originalTitle = if ("originalTitle" in locked) movie.originalTitle else (tmdbData.originalTitle ?: movie.originalTitle),
            tagline = if ("tagline" in locked) movie.tagline else (tmdbData.tagline ?: movie.tagline),
            plot = if ("plot" in locked) movie.plot else (tmdbData.plot ?: movie.plot),
            year = if ("year" in locked) movie.year else (tmdbData.year ?: movie.year),
            releaseDate = if ("releaseDate" in locked) movie.releaseDate else (tmdbData.releaseDate ?: movie.releaseDate),
            runtimeMinutes = tmdbData.runtimeMinutes ?: movie.runtimeMinutes,
            certification = if ("certification" in locked) movie.certification else certification,
            genres = if ("genres" in locked) movie.genres else tmdbData.genres,
            studios = if ("studios" in locked) movie.studios else tmdbData.studios,
            trailerUrl = tmdbData.trailerUrl ?: movie.trailerUrl,
            primaryRating = allRatings.firstOrNull { it.source == "imdb" }?.value
                ?: allRatings.firstOrNull()?.value ?: movie.primaryRating,
            scrapedWith = ScraperSource.TMDB,
            updatedAt = System.currentTimeMillis()
        )
        movieDao.upsert(updated)

        val extIds = buildList {
            tmdbData.tmdbId?.let { add(ExternalIdEntity(ownerType = MediaEntityType.MOVIE, ownerId = movie.id, provider = "tmdb", externalId = it.toString())) }
            tmdbData.imdbId?.let { add(ExternalIdEntity(ownerType = MediaEntityType.MOVIE, ownerId = movie.id, provider = "imdb", externalId = it)) }
        }
        if (extIds.isNotEmpty()) metadataSupportDao.upsertExternalIds(extIds)
        if ("ratings" !in locked && allRatings.isNotEmpty()) metadataSupportDao.upsertRatings(allRatings)
        if ("artwork" !in locked && allArtworks.isNotEmpty()) metadataSupportDao.upsertArtworks(allArtworks)

        return updated
    }
}
