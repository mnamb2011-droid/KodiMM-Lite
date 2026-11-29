package com.tmmdroid.ultimate.core.renamer

import com.tmmdroid.ultimate.core.database.dao.MediaInfoDao
import com.tmmdroid.ultimate.core.database.dao.MetadataSupportDao
import com.tmmdroid.ultimate.core.database.dao.OperationsDao
import com.tmmdroid.ultimate.core.database.entity.MovieEntity
import com.tmmdroid.ultimate.core.database.entity.RenameHistoryEntity
import com.tmmdroid.ultimate.core.model.MediaEntityType
import com.tmmdroid.ultimate.core.model.MediaFileType
import com.tmmdroid.ultimate.core.model.RenamerTemplateConfig
import com.tmmdroid.ultimate.core.vfs.VfsCredentials
import com.tmmdroid.ultimate.core.vfs.VfsRouter
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class RenamePreviewItem(
    val ownerType: MediaEntityType,
    val ownerId: Long,
    val oldUri: String,
    val newUri: String,
    val isDirectory: Boolean
)

@Singleton
class RenamerService @Inject constructor(
    private val tokenEngine: TokenPatternEngine,
    private val vfsRouter: VfsRouter,
    private val mediaInfoDao: MediaInfoDao,
    private val metadataSupportDao: MetadataSupportDao,
    private val operationsDao: OperationsDao
) {
    /**
     * Dry Run & Diff Preview without modifying any real files.
     */
    suspend fun previewMovieRenames(
        movies: List<MovieEntity>,
        config: RenamerTemplateConfig
    ): List<RenamePreviewItem> {
        val diffs = mutableListOf<RenamePreviewItem>()
        for (movie in movies) {
            if (movie.folderVfsUri.isBlank()) continue
            val extIds = metadataSupportDao.getExternalIds(MediaEntityType.MOVIE, movie.id)
            val tmdbId = extIds.firstOrNull { it.provider == "tmdb" }?.externalId.orEmpty()
            val imdbId = extIds.firstOrNull { it.provider == "imdb" }?.externalId.orEmpty()

            val newFolderName = tokenEngine.renderMoviePattern(config.movieFolderPattern, movie, tmdbId, imdbId, config.replaceIllegalCharsWith)
            val parentDir = movie.folderVfsUri.substringBeforeLast('/')
            val targetFolderUri = "$parentDir/$newFolderName"

            if (targetFolderUri != movie.folderVfsUri) {
                diffs += RenamePreviewItem(MediaEntityType.MOVIE, movie.id, movie.folderVfsUri, targetFolderUri, isDirectory = true)
            }

            val files = mediaInfoDao.getMediaFilesWithStreams(MediaEntityType.MOVIE, movie.id)
            val newBaseName = tokenEngine.renderMoviePattern(config.movieFilePattern, movie, tmdbId, imdbId, config.replaceIllegalCharsWith)
            files.filter { it.mediaFile.fileType == MediaFileType.VIDEO }.forEach { f ->
                val partSuffix = f.mediaFile.partNumber?.let { " CD$it" }.orEmpty()
                val newFileUri = "$targetFolderUri/$newBaseName$partSuffix.${f.mediaFile.extension}"
                if (newFileUri != f.mediaFile.vfsUri) {
                    diffs += RenamePreviewItem(MediaEntityType.MOVIE, movie.id, f.mediaFile.vfsUri, newFileUri, isDirectory = false)
                }
            }
        }
        return diffs
    }

    /**
     * Executes planned renames and stores batch history for safe Undo/Rollback.
     */
    suspend fun executeRenames(
        items: List<RenamePreviewItem>,
        credentials: VfsCredentials = VfsCredentials()
    ): String {
        val batchId = UUID.randomUUID().toString()
        val history = mutableListOf<RenameHistoryEntity>()

        for (item in items) {
            val client = vfsRouter.clientForUri(item.oldUri)
            val ok = client.renameOrMove(item.oldUri, item.newUri, credentials)
            if (ok) {
                history += RenameHistoryEntity(
                    batchId = batchId,
                    ownerType = item.ownerType,
                    ownerId = item.ownerId,
                    oldVfsUri = item.oldUri,
                    newVfsUri = item.newUri,
                    isDirectory = item.isDirectory
                )
            }
        }
        if (history.isNotEmpty()) {
            operationsDao.insertRenameHistory(history)
        }
        return batchId
    }

    /**
     * Safely rolls back the latest rename batch in reverse order.
     */
    suspend fun rollbackLatestBatch(credentials: VfsCredentials = VfsCredentials()): Int {
        val batchId = operationsDao.getLatestActiveBatchId() ?: return 0
        val entries = operationsDao.getBatchForRollback(batchId)
        var restored = 0
        for (entry in entries) {
            val client = vfsRouter.clientForUri(entry.newVfsUri)
            if (client.renameOrMove(entry.newVfsUri, entry.oldVfsUri, credentials)) {
                restored++
            }
        }
        operationsDao.markBatchRolledBack(batchId)
        return restored
    }

    /**
     * Auto-Cleanup: removes junk files (.txt, .url, Sample) inside a movie folder.
     */
    suspend fun cleanupFolder(
        folderUri: String,
        config: RenamerTemplateConfig,
        credentials: VfsCredentials = VfsCredentials()
    ): Int {
        val client = vfsRouter.clientForUri(folderUri)
        val children = client.listChildren(folderUri, credentials)
        var removed = 0
        for (child in children) {
            if (child.isDirectory) continue
            val lower = child.name.lowercase()
            val ext = lower.substringAfterLast('.', "")
            val isJunk = ext in config.cleanupJunkExtensions ||
                (config.deleteSampleFiles && (lower.contains("-sample.") || lower.startsWith("sample.")))
            if (isJunk && client.delete(child.uri, credentials)) {
                removed++
            }
        }
        return removed
    }
}
