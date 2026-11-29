package com.tmmdroid.ultimate.core.database.dao

import androidx.room.*
import com.tmmdroid.ultimate.core.database.entity.*
import com.tmmdroid.ultimate.core.database.relation.*
import com.tmmdroid.ultimate.core.model.HdrFormat
import com.tmmdroid.ultimate.core.model.MediaEntityType
import com.tmmdroid.ultimate.core.model.TaskStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface DataSourceDao {
    @Query("SELECT * FROM data_sources ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DataSourceEntity>>

    @Query("SELECT * FROM data_sources WHERE isEnabled = 1")
    suspend fun getEnabledSources(): List<DataSourceEntity>

    @Query("SELECT * FROM data_sources WHERE id = :id")
    suspend fun getById(id: Long): DataSourceEntity?

    @Upsert
    suspend fun upsert(source: DataSourceEntity): Long

    @Delete
    suspend fun delete(source: DataSourceEntity)
}

@Dao
interface MovieDao {
    @Query("SELECT * FROM movies WHERE isMissingInSet = 0 ORDER BY sortTitle ASC")
    fun observeOwnedMovies(): Flow<List<MovieEntity>>

    @Query("SELECT * FROM movies WHERE isMissingInSet = 0")
    suspend fun getAllOwnedMovies(): List<MovieEntity>

    @Query("SELECT * FROM movies WHERE folderVfsUri = :folderUri LIMIT 1")
    suspend fun getByFolderUri(folderUri: String): MovieEntity?

    @Query("""
        SELECT movies.* FROM movies
        JOIN movies_fts ON movies.id = movies_fts.rowid
        WHERE movies_fts MATCH :ftsQuery AND movies.isMissingInSet = 0
        ORDER BY movies.sortTitle ASC
    """)
    fun searchMoviesFts(ftsQuery: String): Flow<List<MovieEntity>>

    @Query("""
        SELECT * FROM movies
        WHERE isMissingInSet = 0
          AND (:videoFormat IS NULL OR primaryVideoFormat = :videoFormat)
          AND (:videoCodec IS NULL OR primaryVideoCodec = :videoCodec)
          AND (:hdrFormat IS NULL OR primaryHdrFormat = :hdrFormat)
          AND (:audioCodec IS NULL OR primaryAudioCodec = :audioCodec)
          AND (:minYear IS NULL OR year >= :minYear)
          AND (:maxYear IS NULL OR year <= :maxYear)
          AND (:minRating IS NULL OR primaryRating >= :minRating)
          AND (:watched IS NULL OR watched = :watched)
          AND (:missingNfoOnly = 0 OR hasNfo = 0)
          AND (:missingPosterOnly = 0 OR hasPoster = 0)
          AND (:missingClearlogoOnly = 0 OR hasClearlogo = 0)
          AND (:missingSubtitleOnly = 0 OR hasSubtitle = 0)
          AND (:missingTrailerOnly = 0 OR hasTrailer = 0)
        ORDER BY sortTitle ASC
    """)
    fun filterMovies(
        videoFormat: String? = null,
        videoCodec: String? = null,
        hdrFormat: HdrFormat? = null,
        audioCodec: String? = null,
        minYear: Int? = null,
        maxYear: Int? = null,
        minRating: Double? = null,
        watched: Boolean? = null,
        missingNfoOnly: Boolean = false,
        missingPosterOnly: Boolean = false,
        missingClearlogoOnly: Boolean = false,
        missingSubtitleOnly: Boolean = false,
        missingTrailerOnly: Boolean = false
    ): Flow<List<MovieEntity>>

    @Query("""
        SELECT e.provider, e.externalId, COUNT(e.ownerId) as duplicateCount
        FROM external_ids e
        INNER JOIN movies m ON m.id = e.ownerId
        WHERE e.ownerType = 'MOVIE'
          AND m.isMissingInSet = 0
          AND e.provider IN ('imdb', 'tmdb')
        GROUP BY e.provider, e.externalId
        HAVING COUNT(e.ownerId) > 1
    """)
    fun observeDuplicateMovies(): Flow<List<DuplicateGroupResult>>

    @Query("SELECT * FROM movies WHERE id = :movieId")
    suspend fun getById(movieId: Long): MovieEntity?

    @Upsert
    suspend fun upsert(movie: MovieEntity): Long

    @Query("UPDATE movies SET watched = :watched, updatedAt = :timestamp WHERE id IN (:movieIds)")
    suspend fun bulkUpdateWatched(movieIds: List<Long>, watched: Boolean, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM movies WHERE id IN (:movieIds)")
    suspend fun deleteByIds(movieIds: List<Long>)
}

@Dao
interface MovieSetDao {
    @Transaction
    @Query("SELECT * FROM movie_sets ORDER BY sortTitle ASC")
    fun observeAllSetsWithMovies(): Flow<List<MovieSetWithMovies>>

    @Transaction
    @Query("SELECT * FROM movie_sets WHERE id = :setId")
    fun observeSetWithMovies(setId: Long): Flow<MovieSetWithMovies?>

    @Query("SELECT * FROM movie_sets WHERE tmdbCollectionId = :tmdbCollectionId")
    suspend fun getByTmdbCollectionId(tmdbCollectionId: Int): MovieSetEntity?

    @Upsert
    suspend fun upsert(movieSet: MovieSetEntity): Long
}

@Dao
interface TvShowDao {
    @Query("SELECT * FROM tv_shows ORDER BY sortTitle ASC")
    fun observeAllShows(): Flow<List<TvShowEntity>>

    @Query("SELECT * FROM tv_shows")
    suspend fun getAllShows(): List<TvShowEntity>

    @Query("SELECT * FROM tv_shows WHERE folderVfsUri = :folderUri LIMIT 1")
    suspend fun getByFolderUri(folderUri: String): TvShowEntity?

    @Query("""
        SELECT tv_shows.* FROM tv_shows
        JOIN tv_shows_fts ON tv_shows.id = tv_shows_fts.rowid
        WHERE tv_shows_fts MATCH :ftsQuery
        ORDER BY tv_shows.sortTitle ASC
    """)
    fun searchShowsFts(ftsQuery: String): Flow<List<TvShowEntity>>

    @Transaction
    @Query("SELECT * FROM tv_shows WHERE id = :showId")
    fun observeShowHierarchy(showId: Long): Flow<TvShowWithSeasonsAndEpisodes?>

    @Query("SELECT * FROM tv_seasons WHERE tvShowId = :showId AND seasonNumber = :seasonNumber LIMIT 1")
    suspend fun getSeason(showId: Long, seasonNumber: Int): TvSeasonEntity?

    @Query("SELECT * FROM tv_episodes WHERE tvShowId = :showId AND seasonNumber = :seasonNumber AND episodeNumber = :episodeNumber LIMIT 1")
    suspend fun getEpisode(showId: Long, seasonNumber: Int, episodeNumber: Int): TvEpisodeEntity?

    @Query("""
        SELECT * FROM tv_episodes
        WHERE tvShowId = :showId AND isMissing = 1
        ORDER BY seasonNumber ASC, episodeNumber ASC
    """)
    fun observeMissingEpisodes(showId: Long): Flow<List<TvEpisodeEntity>>

    @Upsert
    suspend fun upsertShow(show: TvShowEntity): Long

    @Upsert
    suspend fun upsertSeason(season: TvSeasonEntity): Long

    @Upsert
    suspend fun upsertEpisode(episode: TvEpisodeEntity): Long
}

@Dao
interface MediaInfoDao {
    @Transaction
    @Query("SELECT * FROM media_files WHERE ownerType = :ownerType AND ownerId = :ownerId")
    fun observeMediaFilesWithStreams(ownerType: MediaEntityType, ownerId: Long): Flow<List<MediaFileWithStreams>>

    @Transaction
    @Query("SELECT * FROM media_files WHERE ownerType = :ownerType AND ownerId = :ownerId")
    suspend fun getMediaFilesWithStreams(ownerType: MediaEntityType, ownerId: Long): List<MediaFileWithStreams>

    @Query("SELECT * FROM media_files WHERE vfsUri = :vfsUri LIMIT 1")
    suspend fun getMediaFileByUri(vfsUri: String): MediaFileEntity?

    @Upsert
    suspend fun upsertMediaFile(file: MediaFileEntity): Long

    @Query("DELETE FROM media_video_streams WHERE mediaFileId = :mediaFileId")
    suspend fun clearVideoStreams(mediaFileId: Long)

    @Query("DELETE FROM media_audio_streams WHERE mediaFileId = :mediaFileId")
    suspend fun clearAudioStreams(mediaFileId: Long)

    @Query("DELETE FROM media_subtitle_streams WHERE mediaFileId = :mediaFileId")
    suspend fun clearSubtitleStreams(mediaFileId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideoStreams(streams: List<MediaVideoStreamEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAudioStreams(streams: List<MediaAudioStreamEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtitleStreams(streams: List<MediaSubtitleStreamEntity>)

    @Transaction
    suspend fun replaceStreamsForFile(
        mediaFileId: Long,
        videos: List<MediaVideoStreamEntity>,
        audios: List<MediaAudioStreamEntity>,
        subtitles: List<MediaSubtitleStreamEntity>
    ) {
        clearVideoStreams(mediaFileId)
        clearAudioStreams(mediaFileId)
        clearSubtitleStreams(mediaFileId)
        if (videos.isNotEmpty()) insertVideoStreams(videos)
        if (audios.isNotEmpty()) insertAudioStreams(audios)
        if (subtitles.isNotEmpty()) insertSubtitleStreams(subtitles)
    }
}

@Dao
interface MetadataSupportDao {
    @Query("SELECT * FROM external_ids WHERE ownerType = :ownerType AND ownerId = :ownerId")
    suspend fun getExternalIds(ownerType: MediaEntityType, ownerId: Long): List<ExternalIdEntity>

    @Upsert
    suspend fun upsertExternalIds(ids: List<ExternalIdEntity>)

    @Query("SELECT * FROM ratings WHERE ownerType = :ownerType AND ownerId = :ownerId")
    fun observeRatings(ownerType: MediaEntityType, ownerId: Long): Flow<List<RatingEntity>>

    @Query("SELECT * FROM ratings WHERE ownerType = :ownerType AND ownerId = :ownerId")
    suspend fun getRatings(ownerType: MediaEntityType, ownerId: Long): List<RatingEntity>

    @Upsert
    suspend fun upsertRatings(ratings: List<RatingEntity>)

    @Query("SELECT * FROM artworks WHERE ownerType = :ownerType AND ownerId = :ownerId")
    fun observeArtworks(ownerType: MediaEntityType, ownerId: Long): Flow<List<ArtworkEntity>>

    @Upsert
    suspend fun upsertArtworks(artworks: List<ArtworkEntity>)

    @Transaction
    @Query("SELECT * FROM media_credits WHERE ownerType = :ownerType AND ownerId = :ownerId ORDER BY billingOrder ASC")
    fun observeCredits(ownerType: MediaEntityType, ownerId: Long): Flow<List<CreditWithPerson>>

    @Transaction
    @Query("SELECT * FROM media_credits WHERE ownerType = :ownerType AND ownerId = :ownerId ORDER BY billingOrder ASC")
    suspend fun getCredits(ownerType: MediaEntityType, ownerId: Long): List<CreditWithPerson>

    @Upsert
    suspend fun upsertPerson(person: PersonEntity): Long

    @Upsert
    suspend fun upsertCredits(credits: List<MediaCreditEntity>)

    @Query("SELECT fieldKey FROM locked_fields WHERE ownerType = :ownerType AND ownerId = :ownerId")
    suspend fun getLockedFieldKeys(ownerType: MediaEntityType, ownerId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun lockField(lock: LockedFieldEntity)

    @Query("DELETE FROM locked_fields WHERE ownerType = :ownerType AND ownerId = :ownerId AND fieldKey = :fieldKey")
    suspend fun unlockField(ownerType: MediaEntityType, ownerId: Long, fieldKey: String)
}

@Dao
interface OperationsDao {
    @Insert
    suspend fun insertRenameHistory(entries: List<RenameHistoryEntity>)

    @Query("SELECT DISTINCT batchId FROM rename_history WHERE isRolledBack = 0 ORDER BY executedAt DESC LIMIT 1")
    suspend fun getLatestActiveBatchId(): String?

    @Query("SELECT * FROM rename_history WHERE batchId = :batchId AND isRolledBack = 0 ORDER BY id DESC")
    suspend fun getBatchForRollback(batchId: String): List<RenameHistoryEntity>

    @Query("UPDATE rename_history SET isRolledBack = 1 WHERE batchId = :batchId")
    suspend fun markBatchRolledBack(batchId: String)

    @Query("SELECT * FROM task_queue ORDER BY createdAt DESC")
    fun observeTaskQueue(): Flow<List<TaskQueueEntity>>

    @Upsert
    suspend fun upsertTask(task: TaskQueueEntity): Long

    @Query("""
        UPDATE task_queue
        SET status = :status, progressCurrent = :current, progressTotal = :total,
            currentItemLabel = :label, updatedAt = :timestamp
        WHERE id = :taskId
    """)
    suspend fun updateTaskProgress(
        taskId: Long,
        status: TaskStatus,
        current: Int,
        total: Int,
        label: String,
        timestamp: Long = System.currentTimeMillis()
    )
}
