package com.tmmdroid.ultimate.core.database.entity

import androidx.room.*
import com.tmmdroid.ultimate.core.model.EpisodeOrderType
import com.tmmdroid.ultimate.core.model.HdrFormat
import com.tmmdroid.ultimate.core.model.ScraperSource

@Entity(
    tableName = "tv_shows",
    foreignKeys = [
        ForeignKey(
            entity = DataSourceEntity::class,
            parentColumns = ["id"],
            childColumns = ["dataSourceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("dataSourceId"), Index("title"), Index("status")]
)
data class TvShowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dataSourceId: Long,
    val title: String,
    val originalTitle: String = "",
    val sortTitle: String = "",
    val plot: String = "",
    val firstAired: String? = null,
    val year: Int? = null,
    val status: String = "",
    val runtimeMinutes: Int? = null,
    val certification: String = "",
    val episodeOrder: EpisodeOrderType = EpisodeOrderType.AIRED,

    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val networks: List<String> = emptyList(),
    val countries: List<String> = emptyList(),

    val folderVfsUri: String,
    val nfoVfsUri: String? = null,
    val primaryRating: Double? = null,

    val totalEpisodesOwned: Int = 0,
    val totalEpisodesMissing: Int = 0,
    val watchedEpisodesCount: Int = 0,
    val hasNfo: Boolean = false,
    val hasPoster: Boolean = false,
    val hasFanart: Boolean = false,
    val hasClearlogo: Boolean = false,
    val hasBanner: Boolean = false,

    val scrapedWith: ScraperSource? = null,
    val dateAdded: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Fts4(contentEntity = TvShowEntity::class)
@Entity(tableName = "tv_shows_fts")
data class TvShowFtsEntity(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowId: Long,
    val title: String,
    val originalTitle: String,
    val plot: String,
    val genres: String,
    val tags: String,
    val networks: String
)

@Entity(
    tableName = "tv_seasons",
    foreignKeys = [
        ForeignKey(
            entity = TvShowEntity::class,
            parentColumns = ["id"],
            childColumns = ["tvShowId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["tvShowId", "seasonNumber"], unique = true)]
)
data class TvSeasonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tvShowId: Long,
    val seasonNumber: Int,
    val title: String = "",
    val overview: String = "",
    val airDate: String? = null,
    val posterVfsUri: String? = null,
    val bannerVfsUri: String? = null,
    val fanartVfsUri: String? = null,
    val thumbVfsUri: String? = null,
    val expectedEpisodeCount: Int = 0
)

@Entity(
    tableName = "tv_episodes",
    foreignKeys = [
        ForeignKey(
            entity = TvShowEntity::class,
            parentColumns = ["id"],
            childColumns = ["tvShowId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TvSeasonEntity::class,
            parentColumns = ["id"],
            childColumns = ["seasonId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("tvShowId"),
        Index("seasonId"),
        Index(value = ["tvShowId", "seasonNumber", "episodeNumber"]),
        Index("isMissing"),
        Index("watched")
    ]
)
data class TvEpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tvShowId: Long,
    val seasonId: Long,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeEndNumber: Int? = null,
    val dvdSeason: Int? = null,
    val dvdEpisode: Int? = null,
    val absoluteNumber: Int? = null,
    val displayAfterSeason: Int? = null,
    val displayBeforeEpisode: Int? = null,

    val isMissing: Boolean = false,
    val title: String,
    val originalTitle: String = "",
    val plot: String = "",
    val airedDate: String? = null,
    val runtimeMinutes: Int? = null,
    val primaryRating: Double? = null,

    val watched: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long? = null,

    val nfoVfsUri: String? = null,
    val thumbVfsUri: String? = null,

    val primaryVideoFormat: String = "",
    val primaryVideoCodec: String = "",
    val primaryHdrFormat: HdrFormat = HdrFormat.NONE,
    val primaryAudioCodec: String = "",
    val primaryAudioChannels: String = "",

    val hasNfo: Boolean = false,
    val hasThumb: Boolean = false,
    val hasSubtitle: Boolean = false,
    val hasMediaInfo: Boolean = false,

    val dateAdded: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
