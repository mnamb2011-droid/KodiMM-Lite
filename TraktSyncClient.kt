package com.tmmdroid.ultimate.core.sync

import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TraktSyncClient @Inject constructor(
    private val http: HttpClient,
    private val json: Json
) {
    private val baseUrl = "https://api.trakt.tv"

    suspend fun pullWatchedImdbIds(clientId: String, accessToken: String): Set<String> {
        if (clientId.isBlank() || accessToken.isBlank()) return emptySet()
        val body = http.get("$baseUrl/sync/watched/movies") {
            header("trakt-api-version", "2")
            header("trakt-api-key", clientId)
            header("Authorization", "Bearer $accessToken")
        }.bodyAsText()
        val arr = runCatching { json.parseToJsonElement(body).jsonArray }.getOrNull() ?: return emptySet()
        return arr.mapNotNull {
            it.jsonObject["movie"]?.jsonObject?.get("ids")?.jsonObject?.get("imdb")?.jsonPrimitive?.contentOrNull
        }.toSet()
    }

    suspend fun pushWatchedMovie(imdbId: String, clientId: String, accessToken: String): Boolean {
        if (imdbId.isBlank() || clientId.isBlank() || accessToken.isBlank()) return false
        val payload = """{"movies":[{"ids":{"imdb":"$imdbId"}}]}"""
        val response = http.post("$baseUrl/sync/history") {
            header("trakt-api-version", "2")
            header("trakt-api-key", clientId)
            header("Authorization", "Bearer $accessToken")
            contentType(ContentType.Application.Json)
            setBody(payload)
        }
        return response.status.value in 200..299
    }
}
