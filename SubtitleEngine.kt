package com.tmmdroid.ultimate.core.subtitles

import com.tmmdroid.ultimate.core.vfs.VfsCredentials
import com.tmmdroid.ultimate.core.vfs.VfsRouter
import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.*
import javax.inject.Inject
import javax.inject.Singleton

data class SubtitleResult(
    val provider: String,
    val languageIso: String,
    val releaseName: String,
    val downloadUrl: String,
    val isHashMatch: Boolean
)

@Singleton
class SubtitleEngine @Inject constructor(
    private val http: HttpClient,
    private val json: Json,
    private val vfsRouter: VfsRouter
) {
    /**
     * SubDL Free API (Arabic first, then English).
     */
    suspend fun searchSubDl(imdbId: String, apiKey: String, languages: String = "AR,EN"): List<SubtitleResult> {
        if (imdbId.isBlank() || apiKey.isBlank()) return emptyList()
        val body = http.get("https://api.subdl.com/api/v1/subtitles") {
            parameter("api_key", apiKey)
            parameter("imdb_id", imdbId)
            parameter("languages", languages)
        }.bodyAsText()

        val subs = runCatching { json.parseToJsonElement(body).jsonObject["subtitles"]?.jsonArray }.getOrNull()
            ?: return emptyList()
        return subs.mapNotNull { el ->
            val o = el.jsonObject
            val url = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            SubtitleResult(
                provider = "SubDL",
                languageIso = o["lang"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: "ar",
                releaseName = o["release_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                downloadUrl = if (url.startsWith("http")) url else "https://dl.subdl.com$url",
                isHashMatch = false
            )
        }.sortedByDescending { it.languageIso.startsWith("ar") }
    }

    /**
     * OpenSubtitles.com Free REST API with 64-bit File Hash + IMDb ID fallback.
     */
    suspend fun searchOpenSubtitles(
        movieHash: String,
        imdbId: String?,
        apiKey: String,
        languages: String = "ar,en"
    ): List<SubtitleResult> {
        if (apiKey.isBlank()) return emptyList()
        val body = http.get("https://api.opensubtitles.com/api/v1/subtitles") {
            header("Api-Key", apiKey)
            header("User-Agent", "TMM-Droid-Ultimate v1.0")
            if (movieHash.isNotBlank()) parameter("moviehash", movieHash)
            if (!imdbId.isNullOrBlank()) parameter("imdb_id", imdbId.removePrefix("tt"))
            parameter("languages", languages)
        }.bodyAsText()

        val data = runCatching { json.parseToJsonElement(body).jsonObject["data"]?.jsonArray }.getOrNull()
            ?: return emptyList()
        return data.mapNotNull { el ->
            val attrs = el.jsonObject["attributes"]?.jsonObject ?: return@mapNotNull null
            val fileId = attrs["files"]?.jsonArray?.firstOrNull()?.jsonObject?.get("file_id")?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            SubtitleResult(
                provider = "OpenSubtitles",
                languageIso = attrs["language"]?.jsonPrimitive?.contentOrNull ?: "ar",
                releaseName = attrs["release"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                downloadUrl = "opensubtitles://file/$fileId",
                isHashMatch = attrs["moviehash_match"]?.jsonPrimitive?.booleanOrNull == true
            )
        }.sortedWith(compareByDescending<SubtitleResult> { it.isHashMatch }.thenByDescending { it.languageIso == "ar" })
    }

    /**
     * Syncs and renames external SRT/ASS files to match video filename with language suffix (.ar.srt / .en.srt).
     */
    suspend fun syncSubtitleFilename(
        videoUri: String,
        subtitleUri: String,
        languageIso: String,
        credentials: VfsCredentials = VfsCredentials()
    ): Boolean {
        val videoBase = videoUri.substringBeforeLast('.')
        val subExt = subtitleUri.substringAfterLast('.', "srt").lowercase()
        val targetUri = "$videoBase.${languageIso.lowercase()}.$subExt"
        if (targetUri == subtitleUri) return true
        return vfsRouter.clientForUri(subtitleUri).renameOrMove(subtitleUri, targetUri, credentials)
    }
}
