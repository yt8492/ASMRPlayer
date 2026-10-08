package com.yt8492.asmrplayer.ui.common

internal fun playerTrackTitle(title: String): String {
    val extensionIndex = title.lastIndexOf('.')
    if (extensionIndex <= 0) return title

    // メタデータの曲名に含まれる「Vol.2」などは残し、音声の拡張子だけを省略する。
    val extension = title.substring(extensionIndex + 1)
    return if (audioFileExtensions.any { it.equals(extension, ignoreCase = true) }) {
        title.substring(0, extensionIndex)
    } else {
        title
    }
}

private val audioFileExtensions = setOf(
    "3g2", "3gp", "3gpp", "aac", "ac3", "aif", "aiff", "alac", "amr", "ape", "au",
    "caf", "dts", "eac3", "flac", "m4a", "m4b", "m4p", "mid", "midi", "mka",
    "mp2", "mp3", "mp4", "mpa", "oga", "ogg", "opus", "wav", "wave", "wma",
)
