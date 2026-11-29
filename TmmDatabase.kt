package com.tmmdroid.ultimate.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.tmmdroid.ultimate.core.database.converter.TmmTypeConverters
import com.tmmdroid.ultimate.core.database.dao.*
import com.tmmdroid.ultimate.core.database.entity.*

@Database(
    entities = [
        DataSourceEntity::class,
        MovieSetEntity::class,
        MovieEntity::class,
        MovieFtsEntity::class,
        TvShowEntity::class,
        TvShowFtsEntity::class,
        TvSeasonEntity::class,
        TvEpisodeEntity::class,
        MediaFileEntity::class,
        MediaVideoStreamEntity::class,
        MediaAudioStreamEntity::class,
        MediaSubtitleStreamEntity::class,
        ExternalIdEntity::class,
        RatingEntity::class,
        ArtworkEntity::class,
        PersonEntity::class,
        MediaCreditEntity::class,
        LockedFieldEntity::class,
        RenameHistoryEntity::class,
        TaskQueueEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(TmmTypeConverters::class)
abstract class TmmDatabase : RoomDatabase() {
    abstract fun dataSourceDao(): DataSourceDao
    abstract fun movieDao(): MovieDao
    abstract fun movieSetDao(): MovieSetDao
    abstract fun tvShowDao(): TvShowDao
    abstract fun mediaInfoDao(): MediaInfoDao
    abstract fun metadataSupportDao(): MetadataSupportDao
    abstract fun operationsDao(): OperationsDao
}
