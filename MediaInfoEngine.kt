package com.tmmdroid.ultimate.core.mediainfo

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import com.tmmdroid.ultimate.core.database.dao.MediaInfoDao
import com.tmmdroid.ultimate.core.database.entity.*
import com.tmmdroid.ultimate.core.model.HdrFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

data class ProbedMediaSummary(
    val containerFormat: String,
    val durationMs: Long,
    val videoStreams: List<MediaVideoStreamEntity>,
    val audioStreams: List<MediaAudioStreamEntity>,
    val subtitleStreams: List<MediaSubtitleStreamEntity>
)

@Singleton
class MediaInfoEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaInfoDao: MediaInfoDao
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun probeAndPersist(mediaFile: MediaFileEntity): ProbedMediaSummary = withContext(Dispatchers.IO) {
        val localPath = mediaFile.vfsUri.removePrefix("file://")
        var container = mediaFile.extension.uppercase()
        if (mediaFile.vfsUri.startsWith("file://") && FfprobeJniBridge.isNativeReady()) {
            runCatching {
                val raw = FfprobeJniBridge.nativeProbeHeader(localPath)
                val obj = json.parseToJsonElement(raw).jsonObject
                val detected = obj["container"]?.jsonPrimitive?.content.orEmpty()
                if (detected.isNotBlank() && detected != "UNKNOWN") container = detected
            }
        }

        val videos = mutableListOf<MediaVideoStreamEntity>()
        val audios = mutableListOf<MediaAudioStreamEntity>()
        val subtitles = mutableListOf<MediaSubtitleStreamEntity>()
        var maxDurationMs = 0L

        val extractor = MediaExtractor()
        try {
            when {
                mediaFile.vfsUri.startsWith("file://") -> extractor.setDataSource(localPath)
                mediaFile.vfsUri.startsWith("content://") -> extractor.setDataSource(context, Uri.parse(mediaFile.vfsUri), null)
                mediaFile.vfsUri.startsWith("http") -> extractor.setDataSource(mediaFile.vfsUri, emptyMap())
            }

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
                maxDurationMs = maxOf(maxDurationMs, durationUs / 1000L)

                when {
                    mime.startsWith("video/") -> {
                        val width = format.getIntOrDefault(MediaFormat.KEY_WIDTH, 0)
                        val height = format.getIntOrDefault(MediaFormat.KEY_HEIGHT, 0)
                        val fps = format.getFloatOrDefault(MediaFormat.KEY_FRAME_RATE, 23.976f).toDouble()
                        val colorTransfer = format.getIntOrDefault(MediaFormat.KEY_COLOR_TRANSFER, -1)
                        val hdr = detectHdrFormat(mime, colorTransfer, mediaFile.fileName)
                        val bitDepth = if (hdr != HdrFormat.NONE || mediaFile.fileName.contains("10bit", true)) 10 else 8

                        videos += MediaVideoStreamEntity(
                            mediaFileId = mediaFile.id,
                            streamIndex = i,
                            codec = mapVideoCodec(mime),
                            width = width,
                            height = height,
                            resolutionLabel = mapResolutionLabel(width, height),
                            aspectRatio = if (height > 0) (width.toDouble() / height.toDouble()) else 0.0,
                            frameRate = fps,
                            bitDepth = bitDepth,
                            hdrFormat = hdr,
                            bitrateKbps = format.getIntOrDefault(MediaFormat.KEY_BIT_RATE, 0) / 1000,
                            isDefault = videos.isEmpty()
                        )
                    }
                    mime.startsWith("audio/") -> {
                        val channels = format.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2)
                        val lang = format.getStringOrDefault(MediaFormat.KEY_LANGUAGE, "und")
                        audios += MediaAudioStreamEntity(
                            mediaFileId = mediaFile.id,
                            streamIndex = i,
                            codec = mapAudioCodec(mime, mediaFile.fileName),
                            codecRaw = mime,
                            channelsCount = channels,
                            channelLayout = mapChannelLayout(channels),
                            languageIso = lang,
                            bitrateKbps = format.getIntOrDefault(MediaFormat.KEY_BIT_RATE, 0) / 1000,
                            sampleRateHz = format.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, 48000),
                            isDefault = audios.isEmpty()
                        )
                    }
                    mime.startsWith("text/") || mime.contains("subtitle") || mime.contains("cea") -> {
                        val lang = format.getStringOrDefault(MediaFormat.KEY_LANGUAGE, "und")
                        subtitles += MediaSubtitleStreamEntity(
                            mediaFileId = mediaFile.id,
                            streamIndex = i,
                            isExternal = false,
                            codec = mapSubtitleCodec(mime),
                            languageIso = lang,
                            isDefault = subtitles.isEmpty()
                        )
                    }
                }
            }
        } catch (_: Throwable) {
            // Fallback to filename heuristics for remote SMB/SFTP/ISO/BDMV without local mount
            val fallbackVideo = inferVideoFromFilename(mediaFile)
            if (fallbackVideo != null) videos += fallbackVideo
            val fallbackAudio = inferAudioFromFilename(mediaFile)
            if (fallbackAudio != null) audios += fallbackAudio
        } finally {
            extractor.release()
        }

        mediaInfoDao.upsertMediaFile(
            mediaFile.copy(
                containerFormat = container,
                durationMs = maxDurationMs,
                mediaInfoScannedAt = System.currentTimeMillis()
            )
        )
        mediaInfoDao.replaceStreamsForFile(mediaFile.id, videos, audios, subtitles)

        ProbedMediaSummary(container, maxDurationMs, videos, audios, subtitles)
    }

    private fun mapVideoCodec(mime: String): String = when {
        mime.contains("av01") -> "AV1"
        mime.contains("hevc") || mime.contains("h265") -> "HEVC"
        mime.contains("avc") || mime.contains("h264") -> "H.264"
        mime.contains("vp9") -> "VP9"
        mime.contains("dolby-vision") -> "HEVC"
        else -> mime.substringAfter("/").uppercase()
    }

    private fun detectHdrFormat(mime: String, colorTransfer: Int, fileName: String): HdrFormat {
        val lower = fileName.lowercase()
        val isDv = mime.contains("dolby-vision") || lower.contains("dovi") || lower.contains(".dv.") || lower.contains("dolby.vision")
        val isHdr10Plus = lower.contains("hdr10+") || lower.contains("hdr10plus")
        if (isDv && (lower.contains("hdr10") || colorTransfer == MediaFormat.COLOR_TRANSFER_ST2084)) {
            return HdrFormat.DOLBY_VISION_HDR10
        }
        if (isDv) return HdrFormat.DOLBY_VISION
        if (isHdr10Plus) return HdrFormat.HDR10_PLUS
        if (colorTransfer == MediaFormat.COLOR_TRANSFER_ST2084 || lower.contains("hdr10") || lower.contains(".hdr.")) {
            return HdrFormat.HDR10
        }
        if (colorTransfer == MediaFormat.COLOR_TRANSFER_HLG || lower.contains("hlg")) {
            return HdrFormat.HLG
        }
        return HdrFormat.NONE
    }

    private fun mapResolutionLabel(width: Int, height: Int): String = when {
        width >= 3800 || height >= 2000 -> "2160p"
        width >= 1900 || height >= 1000 -> "1080p"
        width >= 1200 || height >= 700 -> "720p"
        height >= 480 -> "480p"
        else -> "SD"
    }

    private fun mapAudioCodec(mime: String, fileName: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.contains("atmos") -> "Dolby Atmos"
            mime.contains("truehd") || lower.contains("truehd") -> "TrueHD"
            lower.contains("dts-hd.ma") || lower.contains("dts-hd ma") || lower.contains("dtshd") -> "DTS-HD MA"
            mime.contains("eac3") -> "EAC3"
            mime.contains("ac3") -> "AC3"
            mime.contains("mp4a") -> "AAC"
            mime.contains("opus") -> "Opus"
            mime.contains("flac") -> "FLAC"
            else -> mime.substringAfter("/").uppercase()
        }
    }

    private fun mapChannelLayout(channels: Int): String = when (channels) {
        8 -> "7.1"
        6 -> "5.1"
        2 -> "2.0"
        1 -> "1.0"
        else -> "$channels.0"
    }

    private fun mapSubtitleCodec(mime: String): String = when {
        mime.contains("subrip") -> "SRT"
        mime.contains("ssa") || mime.contains("ass") -> "ASS"
        mime.contains("vtt") -> "VTT"
        else -> mime.substringAfter("/").uppercase()
    }

    private fun inferVideoFromFilename(file: MediaFileEntity): MediaVideoStreamEntity? {
        val lower = file.fileName.lowercase()
        val (w, h, label) = when {
            lower.contains("2160p") || lower.contains("4k") -> Triple(3840, 2160, "2160p")
            lower.contains("1080p") -> Triple(1920, 1080, "1080p")
            lower.contains("720p") -> Triple(1280, 720, "720p")
            else -> Triple(1920, 1080, "1080p")
        }
        val codec = when {
            lower.contains("av1") -> "AV1"
            lower.contains("x265") || lower.contains("h265") || lower.contains("hevc") -> "HEVC"
            else -> "H.264"
        }
        val hdr = detectHdrFormat("", -1, file.fileName)
        return MediaVideoStreamEntity(
            mediaFileId = file.id,
            streamIndex = 0,
            codec = codec,
            width = w,
            height = h,
            resolutionLabel = label,
            bitDepth = if (hdr != HdrFormat.NONE || lower.contains("10bit")) 10 else 8,
            hdrFormat = hdr,
            isDefault = true
        )
    }

    private fun inferAudioFromFilename(file: MediaFileEntity): MediaAudioStreamEntity? {
        val lower = file.fileName.lowercase()
        val codec = mapAudioCodec("", file.fileName).ifBlank { "AAC" }
        val channels = when {
            lower.contains("7.1") -> 8
            lower.contains("5.1") -> 6
            else -> 2
        }
        return MediaAudioStreamEntity(
            mediaFileId = file.id,
            streamIndex = 1,
            codec = codec,
            channelsCount = channels,
            channelLayout = mapChannelLayout(channels),
            isDefault = true
        )
    }

    private fun MediaFormat.getIntOrDefault(key: String, def: Int): Int =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(def) else def

    private fun MediaFormat.getFloatOrDefault(key: String, def: Float): Float =
        if (containsKey(key)) runCatching { getFloat(key) }.getOrDefault(def) else def

    private fun MediaFormat.getStringOrDefault(key: String, def: String): String =
        if (containsKey(key)) runCatching { getString(key) ?: def }.getOrDefault(def) else def
}
