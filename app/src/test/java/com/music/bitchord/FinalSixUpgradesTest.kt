package com.music.bitchord

import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.NameEntry
import com.music.bitchord.download.Downloader
import com.music.bitchord.ui.chartsDue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinalSixUpgradesTest {

    // --- R1: Album identity folding ---
    @Test
    fun `R1 distinct album IDs with identical title and artist stay separate`() {
        val a = NameEntry(id = "ID_A", name = "Animal", sub = "Artist", ms = 1_800_000L, plays = 3)
        val b = NameEntry(id = "ID_B", name = "Animal", sub = "Artist", ms = 1_200_000L, plays = 2)
        val forward = ListeningStats.foldAlbumsByTitle(listOf(a, b))
        val reversed = ListeningStats.foldAlbumsByTitle(listOf(b, a))

        assertEquals(2, forward.size)
        assertEquals(2, reversed.size)
        assertEquals(3_000_000L, forward.sumOf { it.ms })
        assertEquals(5, forward.sumOf { it.plays })
        assertEquals(setOf("ID_A", "ID_B"), forward.map { it.id }.toSet())
    }

    @Test
    fun `R1 same album ID merges regardless of title casing`() {
        val a = NameEntry(id = "ID_1", name = "Animal", sub = "Artist", ms = 600_000L, plays = 1)
        val b = NameEntry(id = "ID_1", name = "animal", sub = "Artist", ms = 900_000L, plays = 2)
        val folded = ListeningStats.foldAlbumsByTitle(listOf(a, b))

        assertEquals(1, folded.size)
        assertEquals(1_500_000L, folded.single().ms)
        assertEquals(3, folded.single().plays)
    }

    @Test
    fun `R1 missing album ID merges only when candidate is unique`() {
        val unique = NameEntry(id = "ID_U", name = "Unique", sub = "Solo", ms = 500_000L, plays = 1)
        val uniqueNoId = NameEntry(id = null, name = "Unique", sub = "Solo", ms = 250_000L, plays = 1)
        val foldedUnique = ListeningStats.foldAlbumsByTitle(listOf(unique, uniqueNoId))
        assertEquals(1, foldedUnique.size)
        assertEquals(750_000L, foldedUnique.single().ms)

        val ambA = NameEntry(id = "ID_A", name = "Shared", sub = "Band", ms = 400_000L, plays = 1)
        val ambB = NameEntry(id = "ID_B", name = "Shared", sub = "Band", ms = 300_000L, plays = 1)
        val ambNoId = NameEntry(id = null, name = "Shared", sub = "Band", ms = 200_000L, plays = 1)
        val foldedAmb = ListeningStats.foldAlbumsByTitle(listOf(ambA, ambB, ambNoId))
        assertEquals(3, foldedAmb.size)
        assertEquals(900_000L, foldedAmb.sumOf { it.ms })
    }

    // --- D2: Range response validation ---
    @Test
    fun `D2 validateRangeResponse enforces offset total etag 200 and 416`() {
        assertEquals(
            Downloader.RangeResumeAction.APPEND,
            Downloader.validateRangeResponse(206, "bytes 400-999/1000", 400L, 1000L, "v1", "v1"),
        )
        assertEquals(
            Downloader.RangeResumeAction.RESTART_FROM_ZERO,
            Downloader.validateRangeResponse(206, "bytes 0-999/1000", 400L, 1000L),
        )
        assertEquals(
            Downloader.RangeResumeAction.RESTART_FROM_ZERO,
            Downloader.validateRangeResponse(206, "bytes 400-999/2000", 400L, 1000L),
        )
        assertEquals(
            Downloader.RangeResumeAction.RESTART_FROM_ZERO,
            Downloader.validateRangeResponse(200, null, 400L, 1000L),
        )
        assertEquals(
            Downloader.RangeResumeAction.APPEND,
            Downloader.validateRangeResponse(200, null, 0L, 1000L),
        )
        assertEquals(
            Downloader.RangeResumeAction.RESTART_FROM_ZERO,
            Downloader.validateRangeResponse(206, "bytes 400-999/1000", 400L, 1000L, "v1", "v2"),
        )
        assertEquals(
            Downloader.RangeResumeAction.COMPLETE,
            Downloader.validateRangeResponse(416, "bytes */1000", 1000L, 1000L),
        )
        assertEquals(
            Downloader.RangeResumeAction.RESTART_FROM_ZERO,
            Downloader.validateRangeResponse(416, "bytes */1000", 400L, 1000L),
        )
        assertEquals(
            Downloader.RangeResumeAction.FAIL,
            Downloader.validateRangeResponse(500, null, 0L, 1000L),
        )
    }

    // --- E2: Freshness window ---
    @Test
    fun `E2 chartsDue suppresses repeated automatic refresh within 1 hour`() {
        assertFalse(chartsDue(now = 1_000_000L, last = 500_000L))
        assertTrue(chartsDue(now = 4_000_000L, last = 400_000L))
    }
}
