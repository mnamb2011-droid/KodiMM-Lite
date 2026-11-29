package com.tmmdroid.ultimate.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaEntityType {
    MOVIE,
    MOVIE_SET,
    TV_SHOW,
    TV_SEASON,
    TV_EPISODE
}

@Serializable
enum class StorageProtocol {
    LOCAL,
    SAF_OTG,
    SMB,
    SFTP,
    WEBDAV
}

@Serializable
enum class DataSourceScope {
    MOVIES,
    TV_SHOWS
}

@Serializable
enum class MediaFileType {
    VIDEO,
    AUDIO,
    SUBTITLE,
    NFO,
    TRAILER,
    SAMPLE,
    POSTER,
    FANART,
    EXTRAFANART,
    EXTRATHUMB,
    BANNER,
    CLEARLOGO,
    CLEARART,
    DISCART,
    THUMB,
    KEYART,
    CHARACTERART,
    ACTOR_THUMB,
    SEASON_POSTER,
    SEASON_BANNER,
    SEASON_FANART,
    SEASON_THUMB,
    OTHER
}

@Serializable
enum class EpisodeOrderType {
    AIRED,
    DVD,
    ABSOLUTE
}

@Serializable
enum class HdrFormat {
    NONE,
    HDR10,
    HDR10_PLUS,
    DOLBY_VISION,
    DOLBY_VISION_HDR10,
    HLG
}

@Serializable
enum class NfoStandard {
    KODI_V21,
    KODI_V19,
    JELLYFIN,
    EMBY,
    PLEX,
    INFUSE
}

@Serializable
enum class ScraperSource {
    TMDB,
    TVMAZE,
    OMDB,
    FANART_TV,
    JIKAN_MAL,
    ANILIST,
    LOCAL_NFO,
    MANUAL
}

@Serializable
enum class CreditRoleType {
    ACTOR,
    DIRECTOR,
    WRITER,
    PRODUCER,
    CREATOR
}

@Serializable
enum class TaskStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}
