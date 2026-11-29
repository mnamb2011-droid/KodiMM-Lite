package com.tmmdroid.ultimate.core.database.relation

import androidx.room.Embedded
import androidx.room.Relation
import com.tmmdroid.ultimate.core.database.entity.*

data class MediaFileWithStreams(
    @Embedded val mediaFile: MediaFileEntity,
    @Relation(parentColumn = "id", entityColumn = "mediaFileId")
    val videoStreams: List<MediaVideoStreamEntity>,
    @Relation(parentColumn = "id", entityColumn = "mediaFileId")
    val audioStreams: List<MediaAudioStreamEntity>,
    @Relation(parentColumn = "id", entityColumn = "mediaFileId")
    val subtitleStreams: List<MediaSubtitleStreamEntity>
)

data class CreditWithPerson(
    @Embedded val credit: MediaCreditEntity,
    @Relation(parentColumn = "personId", entityColumn = "id")
    val person: PersonEntity
)

data class MovieSetWithMovies(
    @Embedded val movieSet: MovieSetEntity,
    @Relation(parentColumn = "id", entityColumn = "movieSetId")
    val movies: List<MovieEntity>
)

data class TvSeasonWithEpisodes(
    @Embedded val season: TvSeasonEntity,
    @Relation(parentColumn = "id", entityColumn = "seasonId")
    val episodes: List<TvEpisodeEntity>
)

data class TvShowWithSeasonsAndEpisodes(
    @Embedded val tvShow: TvShowEntity,
    @Relation(entity = TvSeasonEntity::class, parentColumn = "id", entityColumn = "tvShowId")
    val seasons: List<TvSeasonWithEpisodes>
)

data class DuplicateGroupResult(
    val provider: String,
    val externalId: String,
    val duplicateCount: Int
)
