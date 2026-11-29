package com.tmmdroid.ultimate.core.vfs

import com.tmmdroid.ultimate.core.model.StorageProtocol
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VfsRouter @Inject constructor(
    private val localClient: LocalVfsClient,
    private val safClient: SafVfsClient,
    private val smbClient: SmbVfsClient,
    private val sftpClient: SftpVfsClient,
    private val webDavClient: WebDavVfsClient
) {
    fun clientFor(protocol: StorageProtocol): VfsClient = when (protocol) {
        StorageProtocol.LOCAL -> localClient
        StorageProtocol.SAF_OTG -> safClient
        StorageProtocol.SMB -> smbClient
        StorageProtocol.SFTP -> sftpClient
        StorageProtocol.WEBDAV -> webDavClient
    }

    fun detectProtocol(uri: String): StorageProtocol = when {
        uri.startsWith("smb://", ignoreCase = true) -> StorageProtocol.SMB
        uri.startsWith("sftp://", ignoreCase = true) -> StorageProtocol.SFTP
        uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true) -> StorageProtocol.WEBDAV
        uri.startsWith("content://", ignoreCase = true) -> StorageProtocol.SAF_OTG
        else -> StorageProtocol.LOCAL
    }

    fun clientForUri(uri: String): VfsClient = clientFor(detectProtocol(uri))
}
