package com.tmmdroid.ultimate.core.server

import com.tmmdroid.ultimate.core.database.dao.MediaInfoDao
import com.tmmdroid.ultimate.core.database.dao.MovieDao
import com.tmmdroid.ultimate.core.model.MediaEntityType
import com.tmmdroid.ultimate.core.model.MediaFileType
import com.tmmdroid.ultimate.core.vfs.VfsRouter
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.plugins.autohead.*
import io.ktor.server.plugins.partialcontent.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalMediaServer @Inject constructor(
    private val movieDao: MovieDao,
    private val mediaInfoDao: MediaInfoDao,
    private val vfsRouter: VfsRouter,
    private val console: LiveConsoleLogger
) {
    private var engine: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    fun start(port: Int = 8089) {
        if (_isRunning.value) return
        engine = embeddedServer(CIO, port = port, host = "0.0.0.0") {
            install(PartialContent)
            install(AutoHeadResponse)
            routing {
                get("/") {
                    val movies = movieDao.getAllOwnedMovies()
                    val links = movies.joinToString("\n") { m ->
                        "<li><a href='/stream/movie/${m.id}'>${m.title} (${m.year ?: ""}) [${m.primaryVideoFormat}]</a></li>"
                    }
                    call.respondText(
                        "<html><body dir='rtl'><h2>TMM-Droid Local Media Server</h2><ul>$links</ul></body></html>",
                        ContentType.Text.Html
                    )
                }
                get("/stream/movie/{id}") {
                    val movieId = call.parameters["id"]?.toLongOrNull()
                        ?: return@get call.respond(HttpStatusCode.BadRequest)
                    val video = mediaInfoDao.getMediaFilesWithStreams(MediaEntityType.MOVIE, movieId)
                        .firstOrNull { it.mediaFile.fileType == MediaFileType.VIDEO }?.mediaFile
                        ?: return@get call.respond(HttpStatusCode.NotFound)

                    if (video.vfsUri.startsWith("file://")) {
                        val file = File(video.vfsUri.removePrefix("file://"))
                        if (file.exists()) {
                            call.respondFile(file)
                        } else {
                            call.respond(HttpStatusCode.NotFound)
                        }
                    } else {
                        val stream = vfsRouter.clientForUri(video.vfsUri).openInputStream(video.vfsUri)
                        call.respondOutputStream(ContentType.Video.Any) {
                            stream.use { input -> input.copyTo(this) }
                        }
                    }
                }
            }
        }.start(wait = false)
        _isRunning.value = true
        console.info("MediaServer", "HTTP/DLNA Local Server started on port $port")
    }

    fun stop() {
        engine?.stop(500, 1000)
        engine = null
        _isRunning.value = false
        console.info("MediaServer", "Local Media Server stopped")
    }
}
