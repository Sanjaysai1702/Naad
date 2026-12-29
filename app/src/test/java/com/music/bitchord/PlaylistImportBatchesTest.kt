package com.music.bitchord

import com.music.bitchord.data.spotify.SpotifyImporter
import com.music.bitchord.ui.playlistImportBatches
import com.music.bitchord.ui.runPlaylistImportBatches
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PlaylistImportBatchesTest {
    @Test
    fun aVideoMatchedTwiceIsSentOnce() {
        // Two Spotify tracks matched to "v7": sent as-is, the second batch
        // repeats a video the first already put in the playlist.
        val ids = (1..50).map { "v$it" } + "v7" + listOf("x", "y")
        val batches = playlistImportBatches(ids)
        assertEquals(listOf(50, 2), batches.map { it.size })
        assertEquals(ids.toSet(), batches.flatten().toSet())
        assertEquals(batches.flatten().size, batches.flatten().toSet().size)
    }

    @Test
    fun batchesHoldFiftyAtMost() {
        val batches = playlistImportBatches((1..120).map { "v$it" })
        assertEquals(listOf(50, 50, 20), batches.map { it.size })
    }

    @Test
    fun partialFailureStopsAndResumesFromFailedBatch() = runTest {
        val ids = (1..120).map { "v$it" }
        val sent = mutableListOf<Int>()
        val first = runPlaylistImportBatches(ids) { batch ->
            sent += batch.size
            sent.size != 2
        }
        assertEquals(50, first.sentTracks)
        assertEquals(1, first.failedBatchIndex)
        assertEquals(3, first.totalBatches)

        val resumed = runPlaylistImportBatches(ids, startBatch = 1) { true }
        assertEquals(120, resumed.sentTracks)
        assertNull(resumed.failedBatchIndex)
        assertEquals(3, resumed.totalBatches)
    }

    @Test
    fun importTrackLimitRejectsOversizedPlaylists() {
        SpotifyImporter.requireImportTrackLimit(SpotifyImporter.MAX_IMPORT_TRACKS)
        assertThrows(SpotifyImporter.ImportTrackLimitException::class.java) {
            SpotifyImporter.requireImportTrackLimit(SpotifyImporter.MAX_IMPORT_TRACKS + 1)
        }
    }
}
