package com.tmmdroid.ultimate.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tmmdroid.ultimate.core.model.CreditRoleType
import com.tmmdroid.ultimate.core.model.MediaEntityType
import com.tmmdroid.ultimate.core.model.MediaFileType
import com.tmmdroid.ultimate.core.model.ScraperSource

@Entity(
    tableName = "external_ids",
    indices = [
        Index(value = ["ownerType", "ownerId", "provider"], unique = true),
        Index(value = ["provider", "externalId"])
    ]
)
data class ExternalIdEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ownerType: MediaEntityType,
    val ownerId: Long,
    val provider: String,
    val externalId: String
)

@Entity(
    tableName = "ratings",
    indices = [Index(value = ["ownerType", "ownerId", "source"], unique = true)]
)
data class RatingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ownerType: MediaEntityType,
    val ownerId: Long,
    val source: String,
    val value: Double,
    val maxValue: Int = 10,
    val votes: Int = 0,
    val isDefault: Boolean = false
)

@Entity(
    tableName = "artworks",
    indices = [Index(value = ["ownerType", "ownerId", "artworkType"])]
)
data class ArtworkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ownerType: MediaEntityType,
    val ownerId: Long,
    val artworkType: MediaFileType,
    val localVfsUri: String? = null,
    val remoteUrl: String? = null,
    val languageIso: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val fileSizeBytes: Long = 0L,
    val provider: ScraperSource = ScraperSource.TMDB,
    val isSelected: Boolean = false
)

@Entity(
    tableName = "persons",
    indices = [Index(value = ["tmdbPersonId"], unique = true), Index("name")]
)
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tmdbPersonId: Int? = null,
    val imdbPersonId: String? = null,
    val name: String,
    val localThumbVfsUri: String? = null,
    val remoteThumbUrl: String? = null
)

@Entity(
    tableName = "media_credits",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["ownerType", "ownerId"]), Index("personId")]
)
data class MediaCreditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ownerType: MediaEntityType,
    val ownerId: Long,
    val personId: Long,
    val roleType: CreditRoleType,
    val characterName: String = "",
    val billingOrder: Int = 0
)

@Entity(
    tableName = "locked_fields",
    indices = [Index(value = ["ownerType", "ownerId", "fieldKey"], unique = true)]
)
data class LockedFieldEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ownerType: MediaEntityType,
    val ownerId: Long,
    val fieldKey: String,
    val lockedAt: Long = System.currentTimeMillis()
)
