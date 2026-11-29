package com.tmmdroid.ultimate.core.vfs

import com.tmmdroid.ultimate.core.model.StorageProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalVfsClient @Inject constructor() : VfsClient {
    override val protocol: StorageProtocol = StorageProtocol.LOCAL

    private fun toFile(uri: String): File =
        File(uri.removePrefix("file://"))

    override suspend fun listChildren(uri: String, credentials: VfsCredentials): List<VfsEntry> =
        withContext(Dispatchers.IO) {
            val dir = toFile(uri)
            if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
            dir.listFiles().orEmpty().map { f ->
                VfsEntry(
                    uri = "file://${f.absolutePath}",
                    name = f.name,
                    isDirectory = f.isDirectory,
                    sizeBytes = if (f.isFile) f.length() else 0L,
                    lastModifiedMs = f.lastModified(),
                    protocol = StorageProtocol.LOCAL
                )
            }
        }

    override suspend fun exists(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) { toFile(uri).exists() }

    override suspend fun openInputStream(uri: String, credentials: VfsCredentials): InputStream =
        withContext(Dispatchers.IO) { FileInputStream(toFile(uri)) }

    override suspend fun readRange(uri: String, offset: Long, length: Int, credentials: VfsCredentials): ByteArray =
        withContext(Dispatchers.IO) {
            RandomAccessFile(toFile(uri), "r").use { raf ->
                val actualLen = minOf(length.toLong(), maxOf(0L, raf.length() - offset)).toInt()
                val buf = ByteArray(actualLen)
                raf.seek(offset)
                raf.readFully(buf)
                buf
            }
        }

    override suspend fun writeBytes(uri: String, data: ByteArray, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            val target = toFile(uri)
            target.parentFile?.mkdirs()
            target.writeBytes(data)
            true
        }

    override suspend fun mkdirs(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            val dir = toFile(uri)
            dir.exists() || dir.mkdirs()
        }

    override suspend fun renameOrMove(oldUri: String, newUri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            val src = toFile(oldUri)
            val dst = toFile(newUri)
            dst.parentFile?.mkdirs()
            if (src.renameTo(dst)) return@withContext true
            if (src.isFile) {
                src.copyTo(dst, overwrite = true)
                src.delete()
            } else {
                src.copyRecursively(dst, overwrite = true) && src.deleteRecursively()
            }
        }

    override suspend fun delete(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            val target = toFile(uri)
            if (target.isDirectory) target.deleteRecursively() else target.delete()
        }
}
