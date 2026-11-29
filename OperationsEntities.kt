package com.tmmdroid.ultimate.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tmmdroid.ultimate.core.model.MediaEntityType
import com.tmmdroid.ultimate.core.model.TaskStatus

@Entity(
    tableName = "rename_history",
    indices = [Index("batchId"), Index(value = ["ownerType", "ownerId"])]
)
data class RenameHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val batchId: String,
    val ownerType: MediaEntityType,
    val ownerId: Long,
    val oldVfsUri: String,
    val newVfsUri: String,
    val isDirectory: Boolean = false,
    val isRolledBack: Boolean = false,
    val executedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "task_queue",
    indices = [Index("status"), Index("workManagerUuid")]
)
data class TaskQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val workManagerUuid: String? = null,
    val taskType: String,
    val title: String,
    val status: TaskStatus = TaskStatus.QUEUED,
    val progressCurrent: Int = 0,
    val progressTotal: Int = 0,
    val currentItemLabel: String = "",
    val payloadJson: String = "{}",
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
