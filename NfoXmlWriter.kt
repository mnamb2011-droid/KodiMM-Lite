package com.tmmdroid.ultimate.core.nfo

import android.util.Xml
import com.tmmdroid.ultimate.core.database.entity.*
import com.tmmdroid.ultimate.core.database.relation.CreditWithPerson
import com.tmmdroid.ultimate.core.database.relation.MediaFileWithStreams
import com.tmmdroid.ultimate.core.model.CreditRoleType
import com.tmmdroid.ultimate.core.model.HdrFormat
import com.tmmdroid.ultimate.core.model.NfoStandard
import org.xmlpull.v1.XmlSerializer
import java.io.StringWriter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NfoXmlWriter @Inject constructor() {

    fun writeMovieNfo(
        movie: MovieEntity,
        movieSet: MovieSetEntity?,
        externalIds: List<ExternalIdEntity>,
        ratings: List<RatingEntity>,
        credits: List<CreditWithPerson>,
        mediaFiles: List<MediaFileWithStreams>,
        standard: NfoStandard = NfoStandard.KODI_V21
    ): String {
        val writer = StringWriter()
        val xml = Xml.newSerializer()
        xml.setOutput(writer)
        xml.startDocument("UTF-8", true)
        xml.setFeature("http://xmlpull.org/v1/doc/features.html#indent-output", true)

        xml.startTag(null, "movie")
        xml.tag("title", movie.title)
        if (movie.originalTitle.isNotBlank()) xml.tag("originaltitle", movie.originalTitle)
        if (movie.sortTitle.isNotBlank()) xml.tag("sorttitle", movie.sortTitle)
        if (movie.tagline.isNotBlank()) xml.tag("tagline", movie.tagline)
        if (movie.plot.isNotBlank()) xml.tag("plot", movie.plot)
        movie.year?.let { xml.tag("year", it.toString()) }
        movie.releaseDate?.let { xml.tag("premiered", it) }
        movie.runtimeMinutes?.let { xml.tag("runtime", it.toString()) }
        if (movie.certification.isNotBlank()) xml.tag("mpaa", movie.certification)
        movie.top250?.let { xml.tag("top250", it.toString()) }

        // Ratings (Kodi v19-21 / Jellyfin / Emby standard)
        if (ratings.isNotEmpty()) {
            xml.startTag(null, "ratings")
            ratings.forEach { r ->
                xml.startTag(null, "rating")
                xml.attribute(null, "name", r.source)
                xml.attribute(null, "max", r.maxValue.toString())
                if (r.isDefault) xml.attribute(null, "default", "true")
                xml.tag("value", r.value.toString())
                xml.tag("votes", r.votes.toString())
                xml.endTag(null, "rating")
            }
            xml.endTag(null, "ratings")
        }

        // External Unique IDs
        externalIds.forEach { ext ->
            xml.startTag(null, "uniqueid")
            xml.attribute(null, "type", ext.provider)
            if (ext.provider == "tmdb" || ext.provider == "imdb") {
                xml.attribute(null, "default", (ext.provider == "tmdb").toString())
            }
            xml.text(ext.externalId)
            xml.endTag(null, "uniqueid")
            if (standard == NfoStandard.JELLYFIN || standard == NfoStandard.EMBY || standard == NfoStandard.PLEX) {
                if (ext.provider == "imdb") xml.tag("imdbid", ext.externalId)
                if (ext.provider == "tmdb") xml.tag("tmdbid", ext.externalId)
            }
        }

        // Movie Set / Collection
        if (movieSet != null) {
            xml.startTag(null, "set")
            xml.tag("name", movieSet.title)
            if (movieSet.overview.isNotBlank()) xml.tag("overview", movieSet.overview)
            xml.endTag(null, "set")
        }

        movie.genres.forEach { xml.tag("genre", it) }
        movie.tags.forEach { xml.tag("tag", it) }
        movie.studios.forEach { xml.tag("studio", it) }
        movie.countries.forEach { xml.tag("country", it) }

        movie.trailerUrl?.let { xml.tag("trailer", it) }
        xml.tag("watched", movie.watched.toString())
        xml.tag("playcount", movie.playCount.toString())

        // Credits
        credits.filter { it.credit.roleType == CreditRoleType.DIRECTOR }.forEach {
            xml.tag("director", it.person.name)
        }
        credits.filter { it.credit.roleType == CreditRoleType.WRITER }.forEach {
            xml.tag("credits", it.person.name)
        }
        credits.filter { it.credit.roleType == CreditRoleType.ACTOR }.forEach { c ->
            xml.startTag(null, "actor")
            xml.tag("name", c.person.name)
            if (c.credit.characterName.isNotBlank()) xml.tag("role", c.credit.characterName)
            xml.tag("order", c.credit.billingOrder.toString())
            (c.person.localThumbVfsUri ?: c.person.remoteThumbUrl)?.let { xml.tag("thumb", it) }
            xml.endTag(null, "actor")
        }

        // <fileinfo><streamdetails>
        writeStreamDetails(xml, mediaFiles)

        xml.endTag(null, "movie")
        xml.endDocument()
        return writer.toString()
    }

    fun writeTvShowNfo(
        show: TvShowEntity,
        externalIds: List<ExternalIdEntity>,
        ratings: List<RatingEntity>,
        credits: List<CreditWithPerson>
    ): String {
        val writer = StringWriter()
        val xml = Xml.newSerializer()
        xml.setOutput(writer)
        xml.startDocument("UTF-8", true)
        xml.setFeature("http://xmlpull.org/v1/doc/features.html#indent-output", true)

        xml.startTag(null, "tvshow")
        xml.tag("title", show.title)
        if (show.originalTitle.isNotBlank()) xml.tag("originaltitle", show.originalTitle)
        if (show.plot.isNotBlank()) xml.tag("plot", show.plot)
        show.firstAired?.let { xml.tag("premiered", it) }
        if (show.status.isNotBlank()) xml.tag("status", show.status)
        if (show.certification.isNotBlank()) xml.tag("mpaa", show.certification)

        externalIds.forEach { ext ->
            xml.startTag(null, "uniqueid")
            xml.attribute(null, "type", ext.provider)
            xml.text(ext.externalId)
            xml.endTag(null, "uniqueid")
        }

        if (ratings.isNotEmpty()) {
            xml.startTag(null, "ratings")
            ratings.forEach { r ->
                xml.startTag(null, "rating")
                xml.attribute(null, "name", r.source)
                xml.attribute(null, "max", r.maxValue.toString())
                xml.tag("value", r.value.toString())
                xml.tag("votes", r.votes.toString())
                xml.endTag(null, "rating")
            }
            xml.endTag(null, "ratings")
        }

        show.genres.forEach { xml.tag("genre", it) }
        show.studios.forEach { xml.tag("studio", it) }
        credits.filter { it.credit.roleType == CreditRoleType.ACTOR }.forEach { c ->
            xml.startTag(null, "actor")
            xml.tag("name", c.person.name)
            if (c.credit.characterName.isNotBlank()) xml.tag("role", c.credit.characterName)
            xml.endTag(null, "actor")
        }

        xml.endTag(null, "tvshow")
        xml.endDocument()
        return writer.toString()
    }

    fun writeEpisodeNfo(
        episode: TvEpisodeEntity,
        mediaFiles: List<MediaFileWithStreams>
    ): String {
        val writer = StringWriter()
        val xml = Xml.newSerializer()
        xml.setOutput(writer)
        xml.startDocument("UTF-8", true)
        xml.setFeature("http://xmlpull.org/v1/doc/features.html#indent-output", true)

        xml.startTag(null, "episodedetails")
        xml.tag("title", episode.title)
        xml.tag("season", episode.seasonNumber.toString())
        xml.tag("episode", episode.episodeNumber.toString())
        if (episode.plot.isNotBlank()) xml.tag("plot", episode.plot)
        episode.airedDate?.let { xml.tag("aired", it) }
        xml.tag("watched", episode.watched.toString())
        xml.tag("playcount", episode.playCount.toString())
        writeStreamDetails(xml, mediaFiles)
        xml.endTag(null, "episodedetails")
        xml.endDocument()
        return writer.toString()
    }

    private fun writeStreamDetails(xml: XmlSerializer, mediaFiles: List<MediaFileWithStreams>) {
        val primary = mediaFiles.firstOrNull { it.videoStreams.isNotEmpty() } ?: return
        xml.startTag(null, "fileinfo")
        xml.startTag(null, "streamdetails")
        primary.videoStreams.forEach { v ->
            xml.startTag(null, "video")
            xml.tag("codec", v.codec)
            xml.tag("aspect", String.format("%.2f", v.aspectRatio))
            xml.tag("width", v.width.toString())
            xml.tag("height", v.height.toString())
            xml.tag("durationinseconds", (primary.mediaFile.durationMs / 1000L).toString())
            if (v.hdrFormat != HdrFormat.NONE) xml.tag("hdrtype", v.hdrFormat.name.lowercase())
            xml.tag("bitdepth", v.bitDepth.toString())
            xml.endTag(null, "video")
        }
        primary.audioStreams.forEach { a ->
            xml.startTag(null, "audio")
            xml.tag("codec", a.codec)
            xml.tag("language", a.languageIso)
            xml.tag("channels", a.channelsCount.toString())
            xml.endTag(null, "audio")
        }
        primary.subtitleStreams.forEach { s ->
            xml.startTag(null, "subtitle")
            xml.tag("language", s.languageIso)
            if (s.isForced) xml.tag("forced", "true")
            xml.endTag(null, "subtitle")
        }
        xml.endTag(null, "streamdetails")
        xml.endTag(null, "fileinfo")
    }

    private fun XmlSerializer.tag(name: String, value: String) {
        startTag(null, name)
        text(value)
        endTag(null, name)
    }
}
