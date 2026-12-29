package com.music.bitchord.playback

import androidx.media3.common.PlaybackException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Only defer stream I/O failures. Local file errors still use the existing fallback. */
internal fun shouldWaitForNetwork(code: Int, scheme: String?, playWhenReady: Boolean): Boolean =
    playWhenReady && scheme != "file" && scheme != "content" && when (code) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> true
        else -> false
    }

/** A brief handover is not a usable connection. Restart the settling timer on every change. */
@OptIn(kotlinx.coroutines.FlowPreview::class)
internal suspend fun stableConnection(network: Flow<Boolean?>): Boolean =
    withTimeoutOrNull(120_000L) { network.debounce(500L).first { it != null } } != null
