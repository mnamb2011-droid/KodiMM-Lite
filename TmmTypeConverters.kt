package com.tmmdroid.ultimate.core.database.converter

import androidx.room.TypeConverter
import com.tmmdroid.ultimate.core.model.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class TmmTypeConverters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromStringList(value: List<String>): String = json.encodeToString(value)

    @TypeConverter
    fun toStringList(value: String): List<String> =
        if (value.isBlank()) emptyList() else json.decodeFromString(value)

    @TypeConverter fun fromMediaEntityType(v: MediaEntityType): String = v.name
    @TypeConverter fun toMediaEntityType(v: String): MediaEntityType = MediaEntityType.valueOf(v)

    @TypeConverter fun fromStorageProtocol(v: StorageProtocol): String = v.name
    @TypeConverter fun toStorageProtocol(v: String): StorageProtocol = StorageProtocol.valueOf(v)

    @TypeConverter fun fromDataSourceScope(v: DataSourceScope): String = v.name
    @TypeConverter fun toDataSourceScope(v: String): DataSourceScope = DataSourceScope.valueOf(v)

    @TypeConverter fun fromMediaFileType(v: MediaFileType): String = v.name
    @TypeConverter fun toMediaFileType(v: String): MediaFileType = MediaFileType.valueOf(v)

    @TypeConverter fun fromEpisodeOrderType(v: EpisodeOrderType): String = v.name
    @TypeConverter fun toEpisodeOrderType(v: String): EpisodeOrderType = EpisodeOrderType.valueOf(v)

    @TypeConverter fun fromHdrFormat(v: HdrFormat): String = v.name
    @TypeConverter fun toHdrFormat(v: String): HdrFormat = HdrFormat.valueOf(v)

    @TypeConverter fun fromNfoStandard(v: NfoStandard): String = v.name
    @TypeConverter fun toNfoStandard(v: String): NfoStandard = NfoStandard.valueOf(v)

    @TypeConverter fun fromScraperSource(v: ScraperSource?): String? = v?.name
    @TypeConverter fun toScraperSource(v: String?): ScraperSource? = v?.let { ScraperSource.valueOf(it) }

    @TypeConverter fun fromCreditRoleType(v: CreditRoleType): String = v.name
    @TypeConverter fun toCreditRoleType(v: String): CreditRoleType = CreditRoleType.valueOf(v)

    @TypeConverter fun fromTaskStatus(v: TaskStatus): String = v.name
    @TypeConverter fun toTaskStatus(v: String): TaskStatus = TaskStatus.valueOf(v)
}
