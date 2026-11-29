package com.tmmdroid.ultimate.feature.movies

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tmmdroid.ultimate.core.database.dao.MediaInfoDao
import com.tmmdroid.ultimate.core.database.dao.MetadataSupportDao
import com.tmmdroid.ultimate.core.database.dao.MovieDao
import com.tmmdroid.ultimate.core.database.entity.ArtworkEntity
import com.tmmdroid.ultimate.core.database.entity.LockedFieldEntity
import com.tmmdroid.ultimate.core.database.entity.MovieEntity
import com.tmmdroid.ultimate.core.database.entity.RatingEntity
import com.tmmdroid.ultimate.core.database.prefs.TmmSettingsRepository
import com.tmmdroid.ultimate.core.database.relation.DuplicateGroupResult
import com.tmmdroid.ultimate.core.database.relation.MediaFileWithStreams
import com.tmmdroid.ultimate.core.mediainfo.MediaInfoEngine
import com.tmmdroid.ultimate.core.model.*
import com.tmmdroid.ultimate.core.nfo.NfoXmlWriter
import com.tmmdroid.ultimate.core.scraper.UniversalScraperOrchestrator
import com.tmmdroid.ultimate.core.server.LiveConsoleLogger
import com.tmmdroid.ultimate.core.subtitles.OpenSubtitlesHashCalculator
import com.tmmdroid.ultimate.core.subtitles.SubtitleEngine
import com.tmmdroid.ultimate.core.subtitles.SubtitleResult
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
    val selectedRatings: List<RatingEntity> = emptyList(),
    val selectedArtworks: List<ArtworkEntity> = emptyList(),
    val selectedMediaFiles: List<MediaFileWithStreams> = emptyList(),
    val subtitleResults: List<SubtitleResult> = emptyList(),
    val bulkSelectedIds: Set<Long> = emptySet(),
    val isGridMode: Boolean = false,
    val lockedFields: Set<String> = emptySet(),
    val isBusy: Boolean = false,
    val statusMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MoviesViewModel @Inject constructor(
    private val movieDao: MovieDao,
    private val mediaInfoDao: MediaInfoDao,
    private val metadataSupportDao: MetadataSupportDao,
    private val settingsRepo: TmmSettingsRepository,
    private val scraper: UniversalScraperOrchestrator,
    private val mediaInfoEngine: MediaInfoEngine,
    private val nfoWriter: NfoXmlWriter,
    private val vfsRouter: VfsRouter,
    private val subtitleEngine: SubtitleEngine,
    private val hashCalculator: OpenSubtitlesHashCalculator,
    private val console: LiveConsoleLogger
) : ViewModel() {

    private val filterFlow = MutableStateFlow(MovieFilterCriteria())
    private val selectedIdFlow = MutableStateFlow<Long?>(null)
    private val bulkIdsFlow = MutableStateFlow<Set<Long>>(emptySet())
    private val gridModeFlow = MutableStateFlow(false)
    private val lockedFieldsFlow = MutableStateFlow<Set<String>>(emptySet())
    private val busyFlow = MutableStateFlow(false)
    private val statusFlow = MutableStateFlow<String?>(null)
    private val subtitlesFlow = MutableStateFlow<List<SubtitleResult>>(emptyList())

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

    private val selectedRatingsFlow = selectedIdFlow.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else metadataSupportDao.observeRatings(MediaEntityType.MOVIE, id)
    }

    private val selectedArtworksFlow = selectedIdFlow.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else metadataSupportDao.observeArtworks(MediaEntityType.MOVIE, id)
    }

    private val selectedMediaFilesFlow = selectedIdFlow.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else mediaInfoDao.observeMediaFilesWithStreams(MediaEntityType.MOVIE, id)
    }

    val uiState: StateFlow<MoviesUiState> = combine(
        moviesFlow,
        movieDao.observeDuplicateMovies(),
        filterFlow,
        selectedIdFlow,
        selectedRatingsFlow,
        selectedArtworksFlow,
        selectedMediaFilesFlow,
        subtitlesFlow,
        bulkIdsFlow,
        gridModeFlow,
        lockedFieldsFlow,
        busyFlow,
        statusFlow
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        MoviesUiState(
            movies = arr[0] as List<MovieEntity>,
            duplicates = arr[1] as List<DuplicateGroupResult>,
            filter = arr[2] as MovieFilterCriteria,
            selectedMovieId = arr[3] as Long?,
            selectedRatings = arr[4] as List<RatingEntity>,
            selectedArtworks = arr[5] as List<ArtworkEntity>,
            selectedMediaFiles = arr[6] as List<MediaFileWithStreams>,
            subtitleResults = arr[7] as List<SubtitleResult>,
            bulkSelectedIds = arr[8] as Set<Long>,
            isGridMode = arr[9] as Boolean,
            lockedFields = arr[10] as Set<String>,
            isBusy = arr[11] as Boolean,
            statusMessage = arr[12] as String?
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MoviesUiState())

    fun updateSearch(query: String) {
        filterFlow.update { it.copy(searchQuery = query) }
    }

    fun updateFilter(transform: (MovieFilterCriteria) -> MovieFilterCriteria) {
        filterFlow.update(transform)
    }

    fun clearFilters() {
        filterFlow.value = MovieFilterCriteria()
    }

    fun toggleViewMode() {
        gridModeFlow.update { !it }
    }

    fun clearStatus() {
        statusFlow.value = null
    }

    fun selectMovie(movieId: Long?) {
        selectedIdFlow.value = movieId
        subtitlesFlow.value = emptyList()
        if (movieId != null) {
            viewModelScope.launch {
                lockedFieldsFlow.value = metadataSupportDao.getLockedFieldKeys(MediaEntityType.MOVIE, movieId).toSet()
            }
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
        statusFlow.value = "تم تحديث حالة المشاهدة لـ ${ids.size} فيلم"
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

    fun scrapeSelectedMovie() = viewModelScope.launch {
        val id = selectedIdFlow.value ?: return@launch
        val movie = movieDao.getById(id) ?: return@launch
        val prefs = settingsRepo.preferences.first()
        if (prefs.scraperConfig.tmdbApiKey.isBlank()) {
            statusFlow.value = "أضف مفتاح TMDB من الإعدادات أولاً لسحب البيانات"
            return@launch
        }
        busyFlow.value = true
        try {
            console.info("Scraper", "Scraping movie: ${movie.title}")
            val updated = scraper.scrapeMovie(movie, prefs.scraperConfig)
            val extIds = metadataSupportDao.getExternalIds(MediaEntityType.MOVIE, id)
            val ratings = metadataSupportDao.getRatings(MediaEntityType.MOVIE, id)
            val credits = metadataSupportDao.getCredits(MediaEntityType.MOVIE, id)
            val files = mediaInfoDao.getMediaFilesWithStreams(MediaEntityType.MOVIE, id)
            val nfoXml = nfoWriter.writeMovieNfo(updated, null, extIds, ratings, credits, files, prefs.nfoStandard)
            if (updated.folderVfsUri.isNotBlank()) {
                val nfoUri = "${updated.folderVfsUri}/movie.nfo"
                vfsRouter.clientForUri(nfoUri).writeBytes(nfoUri, nfoXml.toByteArray())
                movieDao.upsert(updated.copy(hasNfo = true, nfoVfsUri = nfoUri))
            }
            console.info("Scraper", "Completed scrape + NFO for: ${updated.title}")
            statusFlow.value = "تم سحب بيانات ${updated.title} وكتابة NFO بنجاح"
        } catch (t: Throwable) {
            console.error("Scraper", "Scrape failed: ${t.message}")
            statusFlow.value = "فشل سحب البيانات: ${t.message}"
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
            val videoFile = files.firstOrNull { it.mediaFile.fileType == MediaFileType.VIDEO }?.mediaFile ?: run {
                statusFlow.value = "لا يوجد ملف فيديو مرتبط بهذا الفيلم"
                return@launch
            }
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
            statusFlow.value = "تم الفحص: ${v?.resolutionLabel.orEmpty()} ${v?.codec.orEmpty()} ${a?.codec.orEmpty()}"
        } catch (t: Throwable) {
            console.error("MediaInfo", "Probe error: ${t.message}")
            statusFlow.value = "تعذر فحص الملف: ${t.message}"
        } finally {
            busyFlow.value = false
        }
    }

    fun searchSubtitlesForSelected() = viewModelScope.launch {
        val id = selectedIdFlow.value ?: return@launch
        val prefs = settingsRepo.preferences.first().scraperConfig
        busyFlow.value = true
        try {
            val extIds = metadataSupportDao.getExternalIds(MediaEntityType.MOVIE, id)
            val imdbId = extIds.firstOrNull { it.provider == "imdb" }?.externalId
            val files = mediaInfoDao.getMediaFilesWithStreams(MediaEntityType.MOVIE, id)
            val videoFile = files.firstOrNull { it.mediaFile.fileType == MediaFileType.VIDEO }?.mediaFile

            val hash = if (videoFile != null && videoFile.fileSizeBytes > 131072L) {
                runCatching { hashCalculator.computeHash(videoFile.vfsUri, videoFile.fileSizeBytes) }.getOrDefault("")
            } else ""

            val results = mutableListOf<SubtitleResult>()
            if (prefs.openSubtitlesApiKey.isNotBlank()) {
                runCatching {
                    results += subtitleEngine.searchOpenSubtitles(hash, imdbId, prefs.openSubtitlesApiKey, "ar,en")
                }.onFailure { console.warn("OpenSubtitles", "Search failed: ${it.message}") }
            }
            if (prefs.subdlApiKey.isNotBlank() && !imdbId.isNullOrBlank()) {
                runCatching {
                    results += subtitleEngine.searchSubDl(imdbId, prefs.subdlApiKey, "AR,EN")
                }.onFailure { console.warn("SubDL", "Search failed: ${it.message}") }
            }

            subtitlesFlow.value = results.sortedWith(
                compareByDescending<SubtitleResult> { it.isHashMatch }.thenByDescending { it.languageIso.startsWith("ar") }
            )
            console.info("Subtitles", "Found ${results.size} subtitles (Hash=$hash)")
            if (results.isEmpty()) {
                statusFlow.value = "لم يتم العثور على ترجمات — تأكد من مفاتيح OpenSubtitles / SubDL ووجود IMDb ID"
            }
        } finally {
            busyFlow.value = false
        }
    }
}
