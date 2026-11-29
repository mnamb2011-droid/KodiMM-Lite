package com.tmmdroid.ultimate.core.nfo

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import javax.inject.Inject
import javax.inject.Singleton

data class ParsedNfoMovie(
    val title: String = "",
    val originalTitle: String = "",
    val tagline: String = "",
    val plot: String = "",
    val year: Int? = null,
    val releaseDate: String? = null,
    val runtimeMinutes: Int? = null,
    val certification: String = "",
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val uniqueIds: Map<String, String> = emptyMap(),
    val watched: Boolean = false,
    val trailerUrl: String? = null
)

@Singleton
class NfoXmlParser @Inject constructor() {

    fun parseMovieNfo(xmlContent: String): ParsedNfoMovie {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xmlContent))

        var title = ""
        var originalTitle = ""
        var tagline = ""
        var plot = ""
        var year: Int? = null
        var releaseDate: String? = null
        var runtime: Int? = null
        var mpaa = ""
        val genres = mutableListOf<String>()
        val tags = mutableListOf<String>()
        val studios = mutableListOf<String>()
        val uniqueIds = mutableMapOf<String, String>()
        var watched = false
        var trailer: String? = null

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                when (parser.name.lowercase()) {
                    "title" -> title = parser.nextText().trim()
                    "originaltitle" -> originalTitle = parser.nextText().trim()
                    "tagline" -> tagline = parser.nextText().trim()
                    "plot" -> plot = parser.nextText().trim()
                    "year" -> year = parser.nextText().trim().toIntOrNull()
                    "premiered" -> releaseDate = parser.nextText().trim()
                    "runtime" -> runtime = parser.nextText().trim().toIntOrNull()
                    "mpaa" -> mpaa = parser.nextText().trim()
                    "genre" -> genres += parser.nextText().trim()
                    "tag" -> tags += parser.nextText().trim()
                    "studio" -> studios += parser.nextText().trim()
                    "watched" -> watched = parser.nextText().trim().equals("true", ignoreCase = true)
                    "trailer" -> trailer = parser.nextText().trim()
                    "uniqueid" -> {
                        val type = parser.getAttributeValue(null, "type") ?: "unknown"
                        uniqueIds[type] = parser.nextText().trim()
                    }
                    "imdbid" -> uniqueIds["imdb"] = parser.nextText().trim()
                    "tmdbid" -> uniqueIds["tmdb"] = parser.nextText().trim()
                }
            }
            eventType = parser.next()
        }

        return ParsedNfoMovie(
            title = title,
            originalTitle = originalTitle,
            tagline = tagline,
            plot = plot,
            year = year,
            releaseDate = releaseDate,
            runtimeMinutes = runtime,
            certification = mpaa,
            genres = genres,
            tags = tags,
            studios = studios,
            uniqueIds = uniqueIds,
            watched = watched,
            trailerUrl = trailer
        )
    }
}
