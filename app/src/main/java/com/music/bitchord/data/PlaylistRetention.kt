package com.music.bitchord.data

internal const val PLAYLIST_RETENTION_MS = 30L * 24 * 60 * 60 * 1000

internal fun canRestorePlaylist(deletedAt: Long?, now: Long = System.currentTimeMillis()): Boolean =
    deletedAt != null && deletedAt > 0 && now - deletedAt < PLAYLIST_RETENTION_MS
