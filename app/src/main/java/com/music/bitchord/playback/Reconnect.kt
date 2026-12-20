package com.music.bitchord.playback

import androidx.media3.common.PlaybackException

/** Only defer stream I/O failures. Local file errors still use the existing fallback. */
internal fun shouldWaitForNetwork(code: Int, scheme: String?, playWhenReady: Boolean): Boolean =
    playWhenReady && scheme != "file" && scheme != "content" && when (code) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> true
        else -> false
    }
