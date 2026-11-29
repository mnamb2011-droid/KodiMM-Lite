package com.tmmdroid.ultimate.core.vfs

import com.thegrizzlylabs.sardineandroid.Sardine
import com.thegrizzlylabs.sardineandroid.impl.OkHttpSardine
import com.tmmdroid.ultimate.core.model.StorageProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WebDavVfsClient @Inject constructor() : VfsClient {
    override val protocol: StorageProtocol = StorageProtocol.WEBDAV

    private fun createClient(credentials: VfsCredentials): Sardine {
        val sardine = OkHttpSardine()
        if (credentials.username.isNotBlank()) {
            sardine.setCredentials(credentials.username, credentials.password)
        }
        return sardine
    }

    override suspend fun listChildren(uri: String, credentials: VfsCredentials): List<VfsEntry> =
        withContext(Dispatchers.IO) {
            val sardine = createClient(credentials)
            val base = uri.trimEnd('/')
            val origin = uri.substringBefore("/", "") + "//" + uri.substringAfter("://").substringBefore("/")
            sardine.list(uri)
                .drop(1) // Drop parent directory entry
                .map { res ->
                    val fullUrl = if (res.href.toString().startsWith("http")) res.href.toString()
                    else origin + res.href.toString()
                    VfsEntry(
                        uri = fullUrl.ifBlank { "$base/${res.name}" },
                        name = res.name,
                        isDirectory = res.isDirectory,
                        sizeBytes = res.contentLength ?: 0L,
                        lastModifiedMs = res.modified?.time ?: 0L,
                        protocol = StorageProtocol.WEBDAV
                    )
                }
        }

    override suspend fun exists(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) { createClient(credentials).exists(uri) }

    override suspend fun openInputStream(uri: String, credentials: VfsCredentials): InputStream =
        withContext(Dispatchers.IO) { createClient(credentials).get(uri) }

    override suspend fun readRange(uri: String, offset: Long, length: Int, credentials: VfsCredentials): ByteArray =
        withContext(Dispatchers.IO) {
            val headers = mapOf("Range" to "bytes=$offset-${offset + length - 1}")
            createClient(credentials).get(uri, headers).use { it.readBytes() }
        }

    override suspend fun writeBytes(uri: String, data: ByteArray, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            createClient(credentials).put(uri, data)
            true
        }

    override suspend fun mkdirs(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            createClient(credentials).createDirectory(uri)
            true
        }

    override suspend fun renameOrMove(oldUri: String, newUri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            createClient(credentials).move(oldUri, newUri)
            true
        }

    override suspend fun delete(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            createClient(credentials).delete(uri)
            true
        }
}
