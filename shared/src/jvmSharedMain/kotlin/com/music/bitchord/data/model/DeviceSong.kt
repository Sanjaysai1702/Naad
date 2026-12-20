package com.music.bitchord.data.model

import com.music.bitchord.data.sources.SourceTrackKeys

/** Device, remote-file and downloaded source tracks retain the device's like store. */
fun Song.usesDeviceLikes(): Boolean = localUri != null &&
    (videoId.startsWith("content://") || videoId.startsWith("file://") ||
        videoId.startsWith("webdav:") || videoId.startsWith("smb:") ||
        SourceTrackKeys.parse(videoId) != null)

/** Signed-out likes stay on the device, including streams without a local file. */
fun Song.usesDeviceLikes(signedIn: Boolean): Boolean =
    usesDeviceLikes() || (!signedIn && (localUri != null || videoId.isNotBlank()))
