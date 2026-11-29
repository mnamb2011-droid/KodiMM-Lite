package com.tmmdroid.ultimate.core.subtitles

import com.tmmdroid.ultimate.core.vfs.VfsCredentials
import com.tmmdroid.ultimate.core.vfs.VfsRouter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OpenSubtitlesHashCalculator @Inject constructor(
    private val vfsRouter: VfsRouter
) {
    private val chunkSize = 65536 // 64 KB

    /**
     * Computes the exact 64-bit OpenSubtitles hash over any VFS protocol (Local, SMB, SFTP, WebDAV).
     */
    suspend fun computeHash(vfsUri: String, fileSize: Long, credentials: VfsCredentials = VfsCredentials()): String {
        if (fileSize < chunkSize * 2L) return ""
        val client = vfsRouter.clientForUri(vfsUri)
        val head = client.readRange(vfsUri, 0L, chunkSize, credentials)
        val tail = client.readRange(vfsUri, fileSize - chunkSize, chunkSize, credentials)

        var hash = fileSize
        hash += sumLittleEndianLongs(head)
        hash += sumLittleEndianLongs(tail)
        return String.format("%016x", hash)
    }

    private fun sumLittleEndianLongs(bytes: ByteArray): Long {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var sum = 0L
        while (buf.remaining() >= 8) {
            sum += buf.long
        }
        return sum
    }
}
