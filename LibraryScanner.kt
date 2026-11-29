package com.tmmdroid.ultimate.core.vfs

import com.tmmdroid.ultimate.core.database.dao.MediaInfoDao
import com.tmmdroid.ultimate.core.database.dao.MovieDao
import com.tmmdroid.ultimate.core.database.dao.TvShowDao
import com.tmmdroid.ultimate.core.database.entity.*
import com.tmmdroid.ultimate.core.model.DataSourceScope
import com.tmmdroid.ultimate.core.model.MediaEntityType
import com.tmmdroid.ultimate.core.model.MediaFileType
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryScanner @Inject constructor(
    private val vfsRouter: VfsRouter,
    private val movieDao: MovieDao,
    private val tvShowDao: TvShowDao,
    private val mediaInfoDao: MediaInfoDao
) {
    private val videoExts = setOf("mkv", "mp4", "avi", "ts", "m2ts", "mov", "wmv", "iso", "webm")
    private val subExts = setOf("srt", "ass", "ssa", "sub", "idx", "vtt")
    private val imageExts = setOf("jpg", "jpeg", "png", "webp")

    private val yearRegex = Regex("(?:\\(|\\[|\\.|\\s)(19\\d{2}|20\\d{2})(?:\\)|\\]|\\.|\\s|$)")
    private val stackPartRegex = Regex("(?i)(?:cd|disc|disk|part|pt)[\\s._-]?(\\d+)")
    private val episodeRegex = Regex("(?i)S(\\d{1,2})E(\\d{1,3})(?:[-E]?E?(\\d{1,3}))?")
    private val editionRegex = Regex("(?i)(Director'?s\\s*Cut|Extended|Unrated|IMAX|Remastered|Theatrical|4K)")

    suspend fun scanDataSource(
        source: DataSourceEntity,
        credentials: VfsCredentials = VfsCredentials(),
        onProgress: (String) -> Unit = {}
    ): Int {
        val client = vfsRouter.clientFor(source.protocol)
        val rootEntries = client.listChildren(source.rootUri, credentials)
        var discovered = 0

        if (source.scope == DataSourceScope.MOVIES) {
            for (entry in rootEntries) {
                if (entry.isDirectory) {
                    val children = client.listChildren(entry.uri, credentials)
                    val videos = children.filter { classifyFile(it.name) == MediaFileType.VIDEO }
                    if (videos.isNotEmpty()) {
                        onProgress(entry.name)
                        upsertMovieFromFolder(source.id, entry, children)
                        discovered++
                    }
                } else if (classifyFile(entry.name) == MediaFileType.VIDEO) {
                    onProgress(entry.name)
                    upsertMovieFromFolder(source.id, entry, listOf(entry))
                    discovered++
                }
            }
        } else {
            for (showDir in rootEntries.filter { it.isDirectory }) {
                onProgress(showDir.name)
                upsertTvShowFromFolder(source.id, showDir, client, credentials)
                discovered++
            }
        }
        return discovered
    }

    private suspend fun upsertMovieFromFolder(
        dataSourceId: Long,
        folderEntry: VfsEntry,
        files: List<VfsEntry>
    ) {
        val existing = movieDao.getByFolderUri(folderEntry.uri)
        val cleanName = folderEntry.name.substringBeforeLast('.')
        val year = yearRegex.find(cleanName)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val edition = editionRegex.find(cleanName)?.value.orEmpty()
        val title = cleanName
            .replace(yearRegex, " ")
            .replace(Regex("[._]+"), " ")
            .trim()
            .ifBlank { cleanName }

        val classified = files.map { it to classifyFile(it.name) }
        val videos = classified.filter { it.second == MediaFileType.VIDEO }
        val isMultiPart = videos.size > 1 && videos.any { stackPartRegex.containsMatchIn(it.first.name) }

        val movie = (existing ?: MovieEntity(
            dataSourceId = dataSourceId,
            title = title,
            sortTitle = title,
            year = year,
            edition = edition,
            folderVfsUri = folderEntry.uri
        )).copy(
            isMultiPartStack = isMultiPart,
            hasNfo = classified.any { it.second == MediaFileType.NFO },
            nfoVfsUri = classified.firstOrNull { it.second == MediaFileType.NFO }?.first?.uri,
            hasPoster = classified.any { it.second == MediaFileType.POSTER },
            hasFanart = classified.any { it.second == MediaFileType.FANART },
            hasClearlogo = classified.any { it.second == MediaFileType.CLEARLOGO },
            hasSubtitle = classified.any { it.second == MediaFileType.SUBTITLE },
            hasTrailer = classified.any { it.second == MediaFileType.TRAILER },
            localTrailerVfsUri = classified.firstOrNull { it.second == MediaFileType.TRAILER }?.first?.uri,
            updatedAt = System.currentTimeMillis()
        )
        val movieId = movieDao.upsert(movie).let { if (it == -1L) existing!!.id else it }

        classified.forEach { (entry, type) ->
            val partNum = if (type == MediaFileType.VIDEO) {
                stackPartRegex.find(entry.name)?.groupValues?.getOrNull(1)?.toIntOrNull()
            } else null
            mediaInfoDao.upsertMediaFile(
                MediaFileEntity(
                    ownerType = MediaEntityType.MOVIE,
                    ownerId = movieId,
                    vfsUri = entry.uri,
                    relativePath = entry.name,
                    fileName = entry.name,
                    extension = entry.name.substringAfterLast('.', "").lowercase(),
                    fileType = type,
                    fileSizeBytes = entry.sizeBytes,
                    partNumber = partNum,
                    lastModifiedMs = entry.lastModifiedMs
                )
            )
        }
    }

    private suspend fun upsertTvShowFromFolder(
        dataSourceId: Long,
        showDir: VfsEntry,
        client: VfsClient,
        credentials: VfsCredentials
    ) {
        val existing = tvShowDao.getByFolderUri(showDir.uri)
        val year = yearRegex.find(showDir.name)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val title = showDir.name.replace(yearRegex, " ").replace(Regex("[._]+"), " ").trim().ifBlank { showDir.name }

        val topChildren = client.listChildren(showDir.uri, credentials)
        val showEntity = (existing ?: TvShowEntity(
            dataSourceId = dataSourceId,
            title = title,
            sortTitle = title,
            year = year,
            folderVfsUri = showDir.uri
        )).copy(
            hasNfo = topChildren.any { it.name.equals("tvshow.nfo", ignoreCase = true) },
            nfoVfsUri = topChildren.firstOrNull { it.name.equals("tvshow.nfo", ignoreCase = true) }?.uri,
            hasPoster = topChildren.any { classifyFile(it.name) == MediaFileType.POSTER },
            hasFanart = topChildren.any { classifyFile(it.name) == MediaFileType.FANART },
            hasClearlogo = topChildren.any { classifyFile(it.name) == MediaFileType.CLEARLOGO },
            hasBanner = topChildren.any { classifyFile(it.name) == MediaFileType.BANNER }
        )
        val showId = tvShowDao.upsertShow(showEntity).let { if (it == -1L) existing!!.id else it }

        val allFiles = mutableListOf<VfsEntry>()
        topChildren.forEach { child ->
            if (child.isDirectory) {
                allFiles.addAll(client.listChildren(child.uri, credentials))
            } else {
                allFiles.add(child)
            }
        }

        var ownedCount = 0
        for (file in allFiles) {
            if (classifyFile(file.name) != MediaFileType.VIDEO) continue
            val match = episodeRegex.find(file.name) ?: continue
            val sNum = match.groupValues[1].toIntOrNull() ?: continue
            val eNum = match.groupValues[2].toIntOrNull() ?: continue
            val eEnd = match.groupValues.getOrNull(3)?.toIntOrNull()

            val season = tvShowDao.getSeason(showId, sNum)
            val seasonId = if (season != null) season.id else {
                tvShowDao.upsertSeason(
                    TvSeasonEntity(
                        tvShowId = showId,
                        seasonNumber = sNum,
                        title = if (sNum == 0) "Specials" else "Season $sNum"
                    )
                )
            }

            val existingEp = tvShowDao.getEpisode(showId, sNum, eNum)
            val epEntity = (existingEp ?: TvEpisodeEntity(
                tvShowId = showId,
                seasonId = seasonId,
                seasonNumber = sNum,
                episodeNumber = eNum,
                episodeEndNumber = eEnd,
                title = file.name.substringBeforeLast('.')
            )).copy(isMissing = false, episodeEndNumber = eEnd, updatedAt = System.currentTimeMillis())

            val epId = tvShowDao.upsertEpisode(epEntity).let { if (it == -1L) existingEp!!.id else it }
            mediaInfoDao.upsertMediaFile(
                MediaFileEntity(
                    ownerType = MediaEntityType.TV_EPISODE,
                    ownerId = epId,
                    vfsUri = file.uri,
                    relativePath = file.name,
                    fileName = file.name,
                    extension = file.name.substringAfterLast('.', "").lowercase(),
                    fileType = MediaFileType.VIDEO,
                    fileSizeBytes = file.sizeBytes,
                    lastModifiedMs = file.lastModifiedMs
                )
            )
            ownedCount++
        }
        tvShowDao.upsertShow(showEntity.copy(id = showId, totalEpisodesOwned = ownedCount))
    }

    fun classifyFile(fileName: String): MediaFileType {
        val lower = fileName.lowercase()
        val ext = lower.substringAfterLast('.', "")
        if (lower.contains("-sample.") || lower.startsWith("sample.")) return MediaFileType.SAMPLE
        if (lower.contains("-trailer.")) return MediaFileType.TRAILER
        if (ext == "nfo") return MediaFileType.NFO
        if (ext in subExts) return MediaFileType.SUBTITLE
        if (ext in videoExts) return MediaFileType.VIDEO
        if (ext in imageExts) {
            return when {
                lower.contains("clearlogo") || lower.contains("logo") -> MediaFileType.CLEARLOGO
                lower.contains("clearart") -> MediaFileType.CLEARART
                lower.contains("discart") || lower.contains("disc.") -> MediaFileType.DISCART
                lower.contains("banner") -> MediaFileType.BANNER
                lower.contains("keyart") -> MediaFileType.KEYART
                lower.contains("characterart") -> MediaFileType.CHARACTERART
                lower.contains("fanart") || lower.contains("backdrop") -> MediaFileType.FANART
                lower.contains("poster") || lower.contains("folder") -> MediaFileType.POSTER
                lower.contains("thumb") || lower.contains("landscape") -> MediaFileType.THUMB
                else -> MediaFileType.OTHER
            }
        }
        return MediaFileType.OTHER
    }
}
