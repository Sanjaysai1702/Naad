package com.music.bitchord

import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.PLAYLIST_RETENTION_MS
import com.music.bitchord.data.canRestorePlaylist
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.playback.RepeatSection
import com.music.bitchord.ui.screens.PlaylistMatch
import com.music.bitchord.ui.screens.duplicateRows
import com.music.bitchord.ui.screens.musicLanguageTag
import org.junit.Assert.*
import org.junit.Test
import com.music.bitchord.playback.shouldWaitForNetwork
import androidx.media3.common.PlaybackException

class NaadLibraryTest {
    private fun song(id: String) = Song(videoId = id, title = id, artist = "A", thumbnailUrl = null)

    @Test fun downloadedAndStreamedSongShareLike() {
        val track = song("abcdefghijk")
        val download = track.copy(localUri = "content://downloads/10")
        assertTrue(OfflinePlaylists.toggleLike(track))
        assertTrue(OfflinePlaylists.isLiked(download))
        assertFalse(OfflinePlaylists.toggleLike(download))
        assertFalse(OfflinePlaylists.isLiked(track))
    }

    @Test fun differentFilesKeepSeparateLikes() {
        val a = song("content://media/1").copy(localUri = "content://media/1")
        val b = a.copy(videoId = "content://media/2", localUri = "content://media/2")
        assertTrue(OfflinePlaylists.toggleLike(a))
        assertFalse(OfflinePlaylists.isLiked(b))
        OfflinePlaylists.toggleLike(a)
    }

    @Test fun exactRetentionBoundary() {
        val deleted = 1000L
        assertTrue(canRestorePlaylist(deleted, deleted + PLAYLIST_RETENTION_MS - 1))
        assertFalse(canRestorePlaylist(deleted, deleted + PLAYLIST_RETENTION_MS))
        assertFalse(canRestorePlaylist(null))
    }

    @Test fun devicePlaylistRestoresButLikesCannotBeDeleted() {
        val p = OfflinePlaylists.create("Train")
        OfflinePlaylists.delete(p.browseId)
        assertNull(OfflinePlaylists.get(p.browseId))
        OfflinePlaylists.restore(p.id)
        assertEquals(p, OfflinePlaylists.get(p.browseId))
        val likes = OfflinePlaylists.playlists.value.first()
        OfflinePlaylists.delete(likes.browseId)
        assertTrue(OfflinePlaylists.get(likes.browseId)!!.isLiked)
    }

    @Test fun editsAffectOnlyTheSelectedOccurrenceAndSurviveRestoring() {
        val a = song("a")
        val b = song("b")
        val list = LocalPlaylistStore.savePlaylist("Train", listOf(a, b, a, b))
        val rows = list.songs.map { PlaylistMatch(it.title, it.artist, it) }
        assertEquals(setOf(2, 3), duplicateRows(rows + PlaylistMatch("missing", "", null)))
        val repaired = listOf(a, b, song("c"))
        assertTrue(LocalPlaylistStore.applyEdits(list, repaired))
        assertFalse(LocalPlaylistStore.applyEdits(list, listOf(a)))
        LocalPlaylistStore.deletePlaylist(list.browseId)
        assertNull(LocalPlaylistStore.getPlaylist(list.id))
        LocalPlaylistStore.restore(list.id)
        assertEquals(repaired, LocalPlaylistStore.getPlaylist(list.id)?.songs)
    }

    @Test fun networkRecoveryRespectsPauseAndLocalFiles() {
        val timeout = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        assertTrue(shouldWaitForNetwork(timeout, "https", true))
        assertFalse(shouldWaitForNetwork(timeout, "https", false))
        assertFalse(shouldWaitForNetwork(timeout, "file", true))
        assertFalse(shouldWaitForNetwork(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND, "content", true))
    }

    @Test fun repeatNeedsAtLeastOneSecond() {
        val a = RepeatSection("id", 4000)
        assertNull(a.complete(3000).end)
        assertNull(a.complete(4999).end)
        assertEquals(5000L, a.complete(5000).end)
    }

    @Test fun untaggedTracksAreNotGuessed() {
        assertNull(musicLanguageTag(song("Animal")))
        assertEquals("Telugu", musicLanguageTag(song("Animal").copy(albumName = "Animal (Telugu)")))
    }
}
