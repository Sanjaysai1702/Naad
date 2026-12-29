package com.music.bitchord.data

import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.LocalPlaylistStore
import java.net.URI
import java.net.URLDecoder

private val playlistHosts = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be")
private val playlistIdPattern = Regex("[A-Za-z0-9_-]{2,160}")

internal fun youtubePlaylistId(value: String): String? {
    val input = value.trim()
    if (input.length !in 1..2048 || input.any { it.isISOControl() }) return null
    val uri = runCatching { URI(input) }.getOrNull() ?: return null
    val host = uri.host?.lowercase() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true) ||
        host !in playlistHosts || uri.userInfo != null || uri.port != -1
    ) return null
    if (host == "youtu.be") {
        if (!Regex("/[A-Za-z0-9_-]{11}").matches(uri.rawPath)) return null
    } else if (uri.rawPath !in setOf("/playlist", "/watch")) {
        return null
    }
    val ids = uri.rawQuery.orEmpty().split('&').filter { it.startsWith("list=") }
    val rawId = ids.singleOrNull()?.substringAfter('=') ?: return null
    return runCatching { URLDecoder.decode(rawId, "UTF-8") }.getOrNull()
        ?.takeIf(playlistIdPattern::matches)
}

internal suspend fun importYouTubePlaylist(url: String): LocalPlaylist {
    val id = youtubePlaylistId(url) ?: error("Paste a YouTube or YouTube Music link containing a playlist.")
    val first = YtMusicRepository.browseSongs("VL$id").getOrThrow()
    val songs = first.songs.toMutableList()
    com.music.bitchord.data.spotify.SpotifyImporter.requireImportTrackLimit(songs.size)
    val seen = HashSet<String>()
    var next = first.continuation
    while (next != null) {
        check(seen.size < 100 && seen.add(next)) { "The playlist could not be read completely." }
        val page = YtMusicRepository.moreSongs(next).getOrThrow()
        songs.addAll(page.songs)
        com.music.bitchord.data.spotify.SpotifyImporter.requireImportTrackLimit(songs.size)
        next = page.continuation
    }
    check(songs.isNotEmpty()) { "No playable tracks found. Check that the playlist is accessible." }
    val title = first.header?.title?.takeIf { it.isNotBlank() } ?: "YouTube playlist"
    return LocalPlaylistStore.savePlaylist(title, songs)
}
