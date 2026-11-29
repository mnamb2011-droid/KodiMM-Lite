package com.tmmdroid.ultimate.core.database.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import com.tmmdroid.ultimate.core.database.TmmDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideTmmDatabase(@ApplicationContext context: Context): TmmDatabase =
        Room.databaseBuilder(context, TmmDatabase::class.java, "tmm_droid_ultimate.db")
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .build()

    @Provides fun provideDataSourceDao(db: TmmDatabase) = db.dataSourceDao()
    @Provides fun provideMovieDao(db: TmmDatabase) = db.movieDao()
    @Provides fun provideMovieSetDao(db: TmmDatabase) = db.movieSetDao()
    @Provides fun provideTvShowDao(db: TmmDatabase) = db.tvShowDao()
    @Provides fun provideMediaInfoDao(db: TmmDatabase) = db.mediaInfoDao()
    @Provides fun provideMetadataSupportDao(db: TmmDatabase) = db.metadataSupportDao()
    @Provides fun provideOperationsDao(db: TmmDatabase) = db.operationsDao()
}
