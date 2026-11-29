package com.tmmdroid.ultimate.core.vfs

import com.tmmdroid.ultimate.core.model.StorageProtocol
import java.io.InputStream
import java.io.OutputStream

data class VfsCredentials(
    val host: String = "",
    val port: Int? = null,
    val shareName: String = "",
    val domain: String = "",
    val username: String = "",
    val password: String = ""
)

data class VfsEntry(
    val uri: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val protocol: StorageProtocol
)

interface VfsClient {
    val protocol: StorageProtocol
    suspend fun listChildren(uri: String, credentials: VfsCredentials = VfsCredentials()): List<VfsEntry>
    suspend fun exists(uri: String, credentials: VfsCredentials = VfsCredentials()): Boolean
    suspend fun openInputStream(uri: String, credentials: VfsCredentials = VfsCredentials()): InputStream
    suspend fun readRange(uri: String, offset: Long, length: Int, credentials: VfsCredentials = VfsCredentials()): ByteArray
    suspend fun writeBytes(uri: String, data: ByteArray, credentials: VfsCredentials = VfsCredentials()): Boolean
    suspend fun mkdirs(uri: String, credentials: VfsCredentials = VfsCredentials()): Boolean
    suspend fun renameOrMove(oldUri: String, newUri: String, credentials: VfsCredentials = VfsCredentials()): Boolean
    suspend fun delete(uri: String, credentials: VfsCredentials = VfsCredentials()): Boolean
}
