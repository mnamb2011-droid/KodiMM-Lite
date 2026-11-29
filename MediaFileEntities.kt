package com.tmmdroid.ultimate.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tmmdroid.ultimate.core.model.HdrFormat
import com.tmmdroid.ultimate.core.model.MediaEntityType
import com.tmmdroid.ultimate.core.model.MediaFileType

@Entity(
    tableName = "media_files",
    indices = [
        Index(value = ["ownerType", "ownerId"]),
        Index(value = ["vfsUri"], unique = true),
        Index("fileType"),
        Index("openSubtitlesHash")
    ]
)
data class MediaFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ownerType: MediaEntityType,
    val ownerId: Long,
    val vfsUri: String,
    val relativePath: String,
    val fileName: String,
    val extension: String,
    val fileType: MediaFileType,
    val fileSizeBytes: Long = 0L,
    val partNumber: Int? = null,
    val openSubtitlesHash: String? = null,
    val containerFormat: String = "",
    val durationMs: Long = 0L,
    val overallBitrateKbps: Int = 0,
    val lastModifiedMs: Long = 0L,
    val mediaInfoScannedAt: Long? = null
)

@Entity(
    tableName = "media_video_streams",
    foreignKeys = [
        ForeignKey(
            entity = MediaFileEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaFileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("mediaFileId")]
)
data class MediaVideoStreamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaFileId: Long,
    val streamIndex: Int,
    val codec: String,
    val codecProfile: String = "",
    val width: Int,
    val height: Int,
    val resolutionLabel: String,
    val aspectRatio: Double = 0.0,
    val frameRate: Double = 0.0,
    val bitDepth: Int = 8,
    val hdrFormat: HdrFormat = HdrFormat.NONE,
    val colorSpace: String = "",
    val colorTransfer: String = "",
    val colorPrimaries: String = "",
    val bitrateKbps: Int = 0,
    val isDefault: Boolean = false
)

@Entity(
    tableName = "media_audio_streams",
    foreignKeys = [
        ForeignKey(
            entity = MediaFileEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaFileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("mediaFileId")]
)
data class MediaAudioStreamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaFileId: Long,
    val streamIndex: Int,
    val codec: String,
    val codecRaw: String = "",
    val channelsCount: Int,
    val channelLayout: String,
    val languageIso: String = "und",
    val title: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val isDefault: Boolean = false,
    val isForced: Boolean = false
)

@Entity(
    tableName = "media_subtitle_streams",
    foreignKeys = [
        ForeignKey(
            entity = MediaFileEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaFileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("mediaFileId")]
)
data class MediaSubtitleStreamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaFileId: Long,
    val streamIndex: Int = -1,
    val isExternal: Boolean = false,
    val externalVfsUri: String? = null,
    val codec: String,
    val languageIso: String = "und",
    val title: String = "",
    val isDefault: Boolean = false,
    val isForced: Boolean = false,
    val isSdh: Boolean = false
)
