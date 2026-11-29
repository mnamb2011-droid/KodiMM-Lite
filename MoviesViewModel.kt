package com.tmmdroid.ultimate.feature.movies

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tmmdroid.ultimate.core.database.dao.MediaInfoDao
import com.tmmdroid.ultimate.core.database.dao.MetadataSupportDao
import com.tmmdroid.ultimate.core.database.dao.MovieDao
import com.tmmdroid.ultimate.core.database.entity.LockedFieldEntity
import com.tmmdroid.ultimate.core.database.entity.MovieEntity
import com.tmmdroid.ultimate.core.database.relation.DuplicateGroupResult
import com.tmmdroid.ultimate.core.mediainfo.MediaInfoEngine
import com.tmmdroid.ultimate.core.model.*
import com.tmmdroid.ultimate.core.nfo.NfoXmlWriter
import com.tmmdroid.ultimate.core.scraper.UniversalScraperOrchestrator
import com.tmmdroid.ultimate.core.server.LiveConsoleLogger
import com.tmmdroid.ultimate.core.vfs.VfsRouter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MoviesUiState(
    val movies: List<MovieEntity> = emptyList(),
    val duplicates: List<DuplicateGroupResult> = emptyList(),
    val filter: MovieFilterCriteria = MovieFilterCriteria(),
    val selectedMovieId: Long? = null,
    val bulkSelectedIds: Set<Long> = emptySet(),
    val isGridMode: Boolean = false,
    val lockedFields: Set<String> = emptySet(),
    val isBusy: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MoviesViewModel @Inject constructor(
    private val movieDao: MovieDao,
    private val mediaInfoDao: MediaInfoDao,
    private val metadataSupportDao: MetadataSupportDao,
    private val scraper: UniversalScraperOrchestrator,
    private val mediaInfoEngine: MediaInfoEngine,
    private val nfoWriter: NfoXmlWriter,
    private val vfsRouter: VfsRouter,
    private val console: LiveConsoleLogger
) : ViewModel() {

    private val filterFlow = MutableStateFlow(MovieFilterCriteria())
    private val selectedIdFlow = MutableStateFlow<Long?>(null)
    private val bulkIdsFlow = MutableStateFlow<Set<Long>>(emptySet())
    private val gridModeFlow = MutableStateFlow(false)
    private val lockedFieldsFlow = MutableStateFlow<Set<String>>(emptySet())
    private val busyFlow = MutableStateFlow(false)

    private val moviesFlow: Flow<List<MovieEntity>> = filterFlow.flatMapLatest { f ->
        if (f.searchQuery.isNotBlank()) {
            movieDao.searchMoviesFts("${f.searchQuery.trim()}*")
        } else {
            movieDao.filterMovies(
                videoFormat = f.videoFormat,
                videoCodec = f.videoCodec,
                hdrFormat = f.hdrFormat,
                audioCodec = f.audioCodec,
                minYear = f.minYear,
                maxYear = f.maxYear,
                minRating = f.minRating,
                watched = f.watched,
                missingNfoOnly = f.missingNfoOnly,
                missingPosterOnly = f.missingPosterOnly,
                missingClearlogoOnly = f.missingClearlogoOnly,
                missingSubtitleOnly = f.missingSubtitleOnly,
                missingTrailerOnly = f.missingTrailerOnly
            )
        }
    }

    val uiState: StateFlow<MoviesUiState> = combine(
        moviesFlow,
        movieDao.observeDuplicateMovies(),
        filterFlow,
        selectedIdFlow,
        bulkIdsFlow,
        gridModeFlow,
        lockedFieldsFlow,
        busyFlow
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        MoviesUiState(
            movies = arr[0] as List<MovieEntity>,
            duplicates = arr[1] as List<DuplicateGroupResult>,
            filter = arr[2] as MovieFilterCriteria,
            selectedMovieId = arr[3] as Long?,
            bulkSelectedIds = arr[4] as Set<Long>,
            isGridMode = arr[5] as Boolean,
            lockedFields = arr[6] as Set<String>,
            isBusy = arr[7] as Boolean
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MoviesUiState())

    fun updateSearch(query: String) {
        filterFlow.update { it.copy(searchQuery = query) }
    }

    fun updateFilter(transform: (MovieFilterCriteria) -> MovieFilterCriteria) {
        filterFlow.update(transform)
    }

    fun toggleViewMode() {
        gridModeFlow.update { !it }
    }

    fun selectMovie(movieId: Long) {
        selectedIdFlow.value = movieId
        viewModelScope.launch {
            lockedFieldsFlow.value = metadataSupportDao.getLockedFieldKeys(MediaEntityType.MOVIE, movieId).toSet()
        }
    }

    fun toggleBulkSelection(movieId: Long) {
        bulkIdsFlow.update { if (movieId in it) it - movieId else it + movieId }
    }

    fun clearBulkSelection() {
        bulkIdsFlow.value = emptySet()
    }

    fun bulkMarkWatched(watched: Boolean) = viewModelScope.launch {
        val ids = bulkIdsFlow.value.toList()
        if (ids.isEmpty()) return@launch
        movieDao.bulkUpdateWatched(ids, watched)
        console.info("BulkEditor", "Updated watched=$watched for ${ids.size} movies")
        bulkIdsFlow.value = emptySet()
    }

    fun toggleFieldLock(movieId: Long, fieldKey: String) = viewModelScope.launch {
        val current = lockedFieldsFlow.value
        if (fieldKey in current) {
            metadataSupportDao.unlockField(MediaEntityType.MOVIE, movieId, fieldKey)
            lockedFieldsFlow.value = current - fieldKey
        } else {
            metadataSupportDao.lockField(LockedFieldEntity(ownerType = MediaEntityType.MOVIE, ownerId = movieId, fieldKey = fieldKey))
            lockedFieldsFlow.value = current + fieldKey
        }
    }

    fun scrapeSelectedMovie(config: ScraperMixConfig) = viewModelScope.launch {
        val id = selectedIdFlow.value ?: return@launch
        val movie = movieDao.getById(id) ?: return@launch
        busyFlow.value = true
        try {
            console.info("Scraper", "Scraping movie: ${movie.title}")
            val updated = scraper.scrapeMovie(movie, config)
            val extIds = metadataSupportDao.getExternalIds(MediaEntityType.MOVIE, id)
            val ratings = metadataSupportDao.getRatings(MediaEntityType.MOVIE, id)
            val credits = metadataSupportDao.getCredits(MediaEntityType.MOVIE, id)
            val files = mediaInfoDao.getMediaFilesWithStreams(MediaEntityType.MOVIE, id)
            val nfoXml = nfoWriter.writeMovieNfo(updated, null, extIds, ratings, credits, files)
            if (updated.folderVfsUri.isNotBlank()) {
                val nfoUri = "${updated.folderVfsUri}/movie.nfo"
                vfsRouter.clientForUri(nfoUri).writeBytes(nfoUri, nfoXml.toByteArray())
                movieDao.upsert(updated.copy(hasNfo = true, nfoVfsUri = nfoUri))
            }
            console.info("Scraper", "Completed scrape + NFO for: ${updated.title}")
        } finally {
            busyFlow.value = false
        }
    }

    fun probeSelectedMediaInfo() = viewModelScope.launch {
        val id = selectedIdFlow.value ?: return@launch
        val movie = movieDao.getById(id) ?: return@launch
        busyFlow.value = true
        try {
            val files = mediaInfoDao.getMediaFilesWithStreams(MediaEntityType.MOVIE, id)
            val videoFile = files.firstOrNull { it.mediaFile.fileType == MediaFileType.VIDEO }?.mediaFile ?: return@launch
            val summary = mediaInfoEngine.probeAndPersist(videoFile)
            val v = summary.videoStreams.firstOrNull()
            val a = summary.audioStreams.firstOrNull()
            movieDao.upsert(
                movie.copy(
                    primaryVideoFormat = v?.resolutionLabel.orEmpty(),
                    primaryVideoCodec = v?.codec.orEmpty(),
                    primaryHdrFormat = v?.hdrFormat ?: HdrFormat.NONE,
                    primaryAudioCodec = a?.codec.orEmpty(),
                    primaryAudioChannels = a?.channelLayout.orEmpty(),
                    hasMediaInfo = true
                )
            )
            console.info("MediaInfo", "Probed ${movie.title}: ${v?.resolutionLabel} ${v?.codec} ${a?.codec}")
        } finally {
            busyFlow.value = false
        }
    }
}
