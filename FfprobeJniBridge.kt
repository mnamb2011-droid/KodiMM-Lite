package com.tmmdroid.ultimate.core.mediainfo

object FfprobeJniBridge {
    private var loaded: Boolean = false

    init {
        runCatching {
            System.loadLibrary("tmm_mediainfo")
            loaded = true
        }
    }

    fun isNativeReady(): Boolean = loaded

    external fun nativeProbeHeader(filePath: String): String
}
