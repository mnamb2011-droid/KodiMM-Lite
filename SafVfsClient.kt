package com.tmmdroid.ultimate.core.vfs

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.tmmdroid.ultimate.core.model.StorageProtocol
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SafVfsClient @Inject constructor(
    @ApplicationContext private val context: Context
) : VfsClient {
    override val protocol: StorageProtocol = StorageProtocol.SAF_OTG

    private fun resolveDoc(uri: String): DocumentFile? {
        val parsed = Uri.parse(uri)
        return DocumentFile.fromTreeUri(context, parsed)
            ?: DocumentFile.fromSingleUri(context, parsed)
    }

    override suspend fun listChildren(uri: String, credentials: VfsCredentials): List<VfsEntry> =
        withContext(Dispatchers.IO) {
            val doc = resolveDoc(uri) ?: return@withContext emptyList()
            doc.listFiles().map { child ->
                VfsEntry(
                    uri = child.uri.toString(),
                    name = child.name.orEmpty(),
                    isDirectory = child.isDirectory,
                    sizeBytes = child.length(),
                    lastModifiedMs = child.lastModified(),
                    protocol = StorageProtocol.SAF_OTG
                )
            }
        }

    override suspend fun exists(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) { resolveDoc(uri)?.exists() == true }

    override suspend fun openInputStream(uri: String, credentials: VfsCredentials): InputStream =
        withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(Uri.parse(uri))
                ?: error("Cannot open SAF InputStream for $uri")
        }

    override suspend fun readRange(uri: String, offset: Long, length: Int, credentials: VfsCredentials): ByteArray =
        withContext(Dispatchers.IO) {
            openInputStream(uri, credentials).use { input ->
                var skipped = 0L
                while (skipped < offset) {
                    val s = input.skip(offset - skipped)
                    if (s <= 0) break
                    skipped += s
                }
                val buffer = ByteArray(length)
                var readTotal = 0
                while (readTotal < length) {
                    val r = input.read(buffer, readTotal, length - readTotal)
                    if (r == -1) break
                    readTotal += r
                }
                buffer.copyOf(readTotal)
            }
        }

    override suspend fun writeBytes(uri: String, data: ByteArray, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(Uri.parse(uri), "wt")?.use { out ->
                out.write(data)
                true
            } ?: false
        }

    override suspend fun mkdirs(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) { resolveDoc(uri)?.exists() == true }

    override suspend fun renameOrMove(oldUri: String, newUri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            val newName = newUri.substringAfterLast('/')
            resolveDoc(oldUri)?.renameTo(newName) == true
        }

    override suspend fun delete(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) { resolveDoc(uri)?.delete() == true }
}
