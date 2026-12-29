package com.music.bitchord

import com.music.bitchord.data.jiosaavn.jioSaavnPlaylistToken
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.youtubePlaylistId
import com.music.bitchord.ui.screens.playlistExportText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistImportLinksTest {
    @Test
    fun supportedPlaylistLinks() {
        assertEquals("TDgTn0rFX18_", jioSaavnPlaylistToken("https://www.jiosaavn.com/featured/the-weeknd/TDgTn0rFX18_"))
        assertEquals("ABCD,1234_", jioSaavnPlaylistToken("https://jiosaavn.com/s/playlist/ABCD%2C1234_"))
        assertEquals("PL1234", youtubePlaylistId("https://music.youtube.com/playlist?list=PL1234"))
    }

    @Test
    fun unrelatedOrAmbiguousLinksAreRejected() {
        assertNull(jioSaavnPlaylistToken("https://jiosaavn.com.example.org/featured/title/TDgTn0rFX18_"))
        assertNull(jioSaavnPlaylistToken("http://jiosaavn.com/featured/title/TDgTn0rFX18_"))
        assertNull(youtubePlaylistId("https://youtube.com/playlist?list=PL123&list=PL456"))
    }

    @Test
    fun playlistExportTextFormatsRemoteLocalAndEmptyLists() {
        assertEquals(
            "https://music.youtube.com/playlist?list=PL999",
            playlistExportText("VLPL999", emptyList()),
        )
        val localSongs = listOf(
            Song(videoId = "abc123", title = "Song One", artist = "Artist A", thumbnailUrl = null, fromAutoplay = false),
            Song(videoId = "", title = "Missing", artist = "None", thumbnailUrl = null, fromAutoplay = false),
        )
        assertEquals(
            "Song One - Artist A: https://music.youtube.com/watch?v=abc123",
            playlistExportText("local:123", localSongs),
        )
        assertEquals("", playlistExportText("LM", emptyList()))
    }
}
