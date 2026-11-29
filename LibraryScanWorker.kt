package com.tmmdroid.ultimate.feature.tasks

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.tmmdroid.ultimate.core.database.dao.DataSourceDao
import com.tmmdroid.ultimate.core.database.dao.OperationsDao
import com.tmmdroid.ultimate.core.database.entity.TaskQueueEntity
import com.tmmdroid.ultimate.core.model.TaskStatus
import com.tmmdroid.ultimate.core.server.LiveConsoleLogger
import com.tmmdroid.ultimate.core.vfs.LibraryScanner
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class LibraryScanWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val dataSourceDao: DataSourceDao,
    private val scanner: LibraryScanner,
    private val operationsDao: OperationsDao,
    private val console: LiveConsoleLogger
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val sources = dataSourceDao.getEnabledSources()
        val taskId = operationsDao.upsertTask(
            TaskQueueEntity(
                workManagerUuid = id.toString(),
                taskType = "SCAN_LIBRARY",
                title = "فحص المكتبة (${sources.size} مصادر)",
                status = TaskStatus.RUNNING,
                progressTotal = sources.size
            )
        )
        console.info("Scanner", "Started WorkManager library scan across ${sources.size} sources")
        return try {
            sources.forEachIndexed { idx, src ->
                if (isStopped) {
                    operationsDao.updateTaskProgress(taskId, TaskStatus.PAUSED, idx, sources.size, "Paused")
                    return Result.success()
                }
                val count = scanner.scanDataSource(src) { item ->
                    console.info("Scanner", "Found: $item")
                }
                operationsDao.updateTaskProgress(taskId, TaskStatus.RUNNING, idx + 1, sources.size, "${src.name} ($count)")
            }
            operationsDao.updateTaskProgress(taskId, TaskStatus.COMPLETED, sources.size, sources.size, "Done")
            console.info("Scanner", "Library scan completed successfully")
            Result.success()
        } catch (t: Throwable) {
            operationsDao.updateTaskProgress(taskId, TaskStatus.FAILED, 0, sources.size, t.message.orEmpty())
            console.error("Scanner", "Scan failed: ${t.message}")
            Result.failure()
        }
    }
}
