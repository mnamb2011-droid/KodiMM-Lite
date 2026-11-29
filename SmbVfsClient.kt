package com.tmmdroid.ultimate.core.vfs

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.tmmdroid.ultimate.core.model.StorageProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.EnumSet
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmbVfsClient @Inject constructor() : VfsClient {
    override val protocol: StorageProtocol = StorageProtocol.SMB

    private val smbClient: SMBClient by lazy {
        val config = SmbConfig.builder()
            .withTimeout(30, TimeUnit.SECONDS)
            .withSoTimeout(60, TimeUnit.SECONDS)
            .withMultiProtocolNegotiate(true)
            .build()
        SMBClient(config)
    }

    private data class SmbPathParts(val host: String, val share: String, val relativePath: String)

    private fun parseSmbUri(uri: String, credentials: VfsCredentials): SmbPathParts {
        val stripped = uri.removePrefix("smb://")
        val segments = stripped.split("/")
        val host = segments.firstOrNull().takeIf { !it.isNullOrBlank() } ?: credentials.host
        val share = segments.getOrNull(1).takeIf { !it.isNullOrBlank() } ?: credentials.shareName
        val relPath = segments.drop(2).joinToString("\\").trim('\\')
        return SmbPathParts(host, share, relPath)
    }

    private fun <T> withShare(uri: String, credentials: VfsCredentials, block: (DiskShare, SmbPathParts) -> T): T {
        val parts = parseSmbUri(uri, credentials)
        val auth = if (credentials.username.isBlank()) {
            AuthenticationContext.anonymous()
        } else {
            AuthenticationContext(credentials.username, credentials.password.toCharArray(), credentials.domain)
        }
        smbClient.connect(parts.host, credentials.port ?: 445).use { connection ->
            connection.authenticate(auth).use { session ->
                (session.connectShare(parts.share) as DiskShare).use { share ->
                    return block(share, parts)
                }
            }
        }
    }

    override suspend fun listChildren(uri: String, credentials: VfsCredentials): List<VfsEntry> =
        withContext(Dispatchers.IO) {
            withShare(uri, credentials) { share, parts ->
                val prefix = "smb://${parts.host}/${parts.share}"
                share.list(parts.relativePath)
                    .filter { it.fileName != "." && it.fileName != ".." }
                    .map { info ->
                        val isDir = (info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
                        val childRel = if (parts.relativePath.isBlank()) info.fileName
                        else "${parts.relativePath.replace('\\', '/')}/${info.fileName}"
                        VfsEntry(
                            uri = "$prefix/$childRel",
                            name = info.fileName,
                            isDirectory = isDir,
                            sizeBytes = info.endOfFile,
                            lastModifiedMs = info.lastWriteTime.toEpochMillis(),
                            protocol = StorageProtocol.SMB
                        )
                    }
            }
        }

    override suspend fun exists(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            withShare(uri, credentials) { share, parts ->
                share.fileExists(parts.relativePath) || share.folderExists(parts.relativePath)
            }
        }

    override suspend fun openInputStream(uri: String, credentials: VfsCredentials): InputStream =
        withContext(Dispatchers.IO) {
            val bytes = withShare(uri, credentials) { share, parts ->
                share.openFile(
                    parts.relativePath,
                    EnumSet.of(AccessMask.GENERIC_READ),
                    null,
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OPEN,
                    null
                ).use { file ->
                    file.inputStream.readBytes()
                }
            }
            ByteArrayInputStream(bytes)
        }

    override suspend fun readRange(uri: String, offset: Long, length: Int, credentials: VfsCredentials): ByteArray =
        withContext(Dispatchers.IO) {
            withShare(uri, credentials) { share, parts ->
                share.openFile(
                    parts.relativePath,
                    EnumSet.of(AccessMask.GENERIC_READ),
                    null,
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OPEN,
                    null
                ).use { file ->
                    val buf = ByteArray(length)
                    val read = file.read(buf, offset)
                    if (read <= 0) ByteArray(0) else buf.copyOf(read)
                }
            }
        }

    override suspend fun writeBytes(uri: String, data: ByteArray, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            withShare(uri, credentials) { share, parts ->
                share.openFile(
                    parts.relativePath,
                    EnumSet.of(AccessMask.GENERIC_WRITE),
                    EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OVERWRITE_IF,
                    EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
                ).use { file ->
                    file.outputStream.use { it.write(data) }
                }
                true
            }
        }

    override suspend fun mkdirs(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            withShare(uri, credentials) { share, parts ->
                var current = ""
                parts.relativePath.split("\\").filter { it.isNotBlank() }.forEach { seg ->
                    current = if (current.isEmpty()) seg else "$current\\$seg"
                    if (!share.folderExists(current)) share.mkdir(current)
                }
                true
            }
        }

    override suspend fun renameOrMove(oldUri: String, newUri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            val newParts = parseSmbUri(newUri, credentials)
            withShare(oldUri, credentials) { share, oldParts ->
                val isDir = share.folderExists(oldParts.relativePath)
                if (isDir) {
                    share.openDirectory(
                        oldParts.relativePath,
                        EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_WRITE),
                        null,
                        SMB2ShareAccess.ALL,
                        SMB2CreateDisposition.FILE_OPEN,
                        null
                    ).use { dir -> dir.rename(newParts.relativePath, true) }
                } else {
                    share.openFile(
                        oldParts.relativePath,
                        EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_WRITE),
                        null,
                        SMB2ShareAccess.ALL,
                        SMB2CreateDisposition.FILE_OPEN,
                        null
                    ).use { file -> file.rename(newParts.relativePath, true) }
                }
                true
            }
        }

    override suspend fun delete(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            withShare(uri, credentials) { share, parts ->
                if (share.folderExists(parts.relativePath)) {
                    share.rmdir(parts.relativePath, true)
                } else if (share.fileExists(parts.relativePath)) {
                    share.rm(parts.relativePath)
                }
                true
            }
        }
}
