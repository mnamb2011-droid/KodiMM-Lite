package com.tmmdroid.ultimate.core.database.entity

import androidx.room.*
import com.tmmdroid.ultimate.core.model.HdrFormat
import com.tmmdroid.ultimate.core.model.ScraperSource

@Entity(
    tableName = "movie_sets",
    indices = [Index(value = ["tmdbCollectionId"], unique = true)]
)
data class MovieSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tmdbCollectionId: Int? = null,
    val title: String,
    val originalTitle: String = "",
    val sortTitle: String = "",
    val overview: String = "",
    val posterPath: String? = null,
    val fanartPath: String? = null,
    val clearlogoPath: String? = null,
    val bannerPath: String? = null,
    val totalMoviesInCollection: Int = 0,
    val scrapedWith: ScraperSource? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "movies",
    foreignKeys = [
        ForeignKey(
            entity = DataSourceEntity::class,
            parentColumns = ["id"],
            childColumns = ["dataSourceId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MovieSetEntity::class,
            parentColumns = ["id"],
            childColumns = ["movieSetId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("dataSourceId"),
        Index("movieSetId"),
        Index("title"),
        Index("year"),
        Index("isMissingInSet"),
        Index("watched"),
        Index("primaryVideoFormat"),
        Index("primaryHdrFormat")
    ]
)
data class MovieEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dataSourceId: Long? = null,
    val movieSetId: Long? = null,
    val isMissingInSet: Boolean = false,

    val title: String,
    val originalTitle: String = "",
    val sortTitle: String = "",
    val tagline: String = "",
    val plot: String = "",
    val year: Int? = null,
    val releaseDate: String? = null,
    val runtimeMinutes: Int? = null,
    val certification: String = "",
    val edition: String = "",
    val top250: Int? = null,

    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    val spokenLanguages: List<String> = emptyList(),

    val folderVfsUri: String = "",
    val nfoVfsUri: String? = null,
    val trailerUrl: String? = null,
    val localTrailerVfsUri: String? = null,
    val isMultiPartStack: Boolean = false,

    val watched: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long? = null,

    val primaryVideoFormat: String = "",
    val primaryVideoCodec: String = "",
    val primaryHdrFormat: HdrFormat = HdrFormat.NONE,
    val primaryAudioCodec: String = "",
    val primaryAudioChannels: String = "",
    val primaryRating: Double? = null,

    val hasNfo: Boolean = false,
    val hasPoster: Boolean = false,
    val hasFanart: Boolean = false,
    val hasClearlogo: Boolean = false,
    val hasSubtitle: Boolean = false,
    val hasTrailer: Boolean = false,
    val hasMediaInfo: Boolean = false,

    val scrapedWith: ScraperSource? = null,
    val dateAdded: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Fts4(contentEntity = MovieEntity::class)
@Entity(tableName = "movies_fts")
data class MovieFtsEntity(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowId: Long,
    val title: String,
    val originalTitle: String,
    val plot: String,
    val tagline: String,
    val genres: String,
    val tags: String,
    val studios: String
)
