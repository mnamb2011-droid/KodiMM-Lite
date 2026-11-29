package com.tmmdroid.ultimate.core.vfs

import com.tmmdroid.ultimate.core.model.StorageProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.sftp.OpenMode
import net.schmizz.sshj.sftp.SFTPClient
import net.schmizz.sshj.transport.verification.PromiscuousVerifier
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.EnumSet
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SftpVfsClient @Inject constructor() : VfsClient {
    override val protocol: StorageProtocol = StorageProtocol.SFTP

    private fun parsePath(uri: String): Triple<String, Int, String> {
        val stripped = uri.removePrefix("sftp://")
        val hostPort = stripped.substringBefore("/")
        val path = "/" + stripped.substringAfter("/", "")
        val host = hostPort.substringBefore(":")
        val port = hostPort.substringAfter(":", "22").toIntOrNull() ?: 22
        return Triple(host, port, path)
    }

    private fun <T> withSftp(uri: String, credentials: VfsCredentials, block: (SFTPClient, String, String, Int) -> T): T {
        val (host, port, path) = parsePath(uri)
        val ssh = SSHClient()
        ssh.addHostKeyVerifier(PromiscuousVerifier())
        ssh.connect(host.ifBlank { credentials.host }, credentials.port ?: port)
        try {
            ssh.authPassword(credentials.username, credentials.password)
            ssh.newSFTPClient().use { sftp ->
                return block(sftp, path, host, port)
            }
        } finally {
            ssh.disconnect()
        }
    }

    override suspend fun listChildren(uri: String, credentials: VfsCredentials): List<VfsEntry> =
        withContext(Dispatchers.IO) {
            withSftp(uri, credentials) { sftp, path, host, port ->
                sftp.ls(path).map { info ->
                    VfsEntry(
                        uri = "sftp://$host:$port${info.path}",
                        name = info.name,
                        isDirectory = info.isDirectory,
                        sizeBytes = info.attributes.size,
                        lastModifiedMs = info.attributes.mtime * 1000L,
                        protocol = StorageProtocol.SFTP
                    )
                }
            }
        }

    override suspend fun exists(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            withSftp(uri, credentials) { sftp, path, _, _ -> sftp.statExistence(path) != null }
        }

    override suspend fun openInputStream(uri: String, credentials: VfsCredentials): InputStream =
        withContext(Dispatchers.IO) {
            val data = withSftp(uri, credentials) { sftp, path, _, _ ->
                sftp.open(path, EnumSet.of(OpenMode.READ)).use { rf ->
                    val size = rf.length().toInt()
                    val buf = ByteArray(size)
                    rf.read(0L, buf, 0, size)
                    buf
                }
            }
            ByteArrayInputStream(data)
        }

    override suspend fun readRange(uri: String, offset: Long, length: Int, credentials: VfsCredentials): ByteArray =
        withContext(Dispatchers.IO) {
            withSftp(uri, credentials) { sftp, path, _, _ ->
                sftp.open(path, EnumSet.of(OpenMode.READ)).use { rf ->
                    val buf = ByteArray(length)
                    val read = rf.read(offset, buf, 0, length)
                    if (read <= 0) ByteArray(0) else buf.copyOf(read)
                }
            }
        }

    override suspend fun writeBytes(uri: String, data: ByteArray, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            withSftp(uri, credentials) { sftp, path, _, _ ->
                sftp.open(path, EnumSet.of(OpenMode.WRITE, OpenMode.CREAT, OpenMode.TRUNC)).use { rf ->
                    rf.write(0L, data, 0, data.size)
                }
                true
            }
        }

    override suspend fun mkdirs(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            withSftp(uri, credentials) { sftp, path, _, _ -> sftp.mkdirs(path); true }
        }

    override suspend fun renameOrMove(oldUri: String, newUri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            val (_, _, newPath) = parsePath(newUri)
            withSftp(oldUri, credentials) { sftp, oldPath, _, _ -> sftp.rename(oldPath, newPath); true }
        }

    override suspend fun delete(uri: String, credentials: VfsCredentials): Boolean =
        withContext(Dispatchers.IO) {
            withSftp(uri, credentials) { sftp, path, _, _ ->
                val stat = sftp.statExistence(path) ?: return@withSftp false
                if (stat.type == net.schmizz.sshj.sftp.FileMode.Type.DIRECTORY) sftp.rmdir(path) else sftp.rm(path)
                true
            }
        }
}
