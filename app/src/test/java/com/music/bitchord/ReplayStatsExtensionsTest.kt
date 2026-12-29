package com.music.bitchord

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.stats.DayStats
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.NameEntry
import com.music.bitchord.data.stats.RankedSong
import com.music.bitchord.data.stats.STREAK_QUALIFYING_MS
import com.music.bitchord.data.stats.computeDailyTrends
import com.music.bitchord.data.stats.computeListeningStreaks
import com.music.bitchord.data.stats.languageReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDate

/**
 * Unit checks for Section 8 (R1-R4) Replay extensions:
 * - R1: album ID folding across artist-credit variations & language aggregation preserving Unknown
 * - R2: local-day listening streaks across midnight, skipped days, and timezone-future dates
 * - R3: compact daily trends reconciling with day/month totals
 * - R4: podcast exclusion from language rankings and no private IDs in display fields
 */
class ReplayStatsExtensionsTest {

    private fun song(
        id: String,
        title: String,
        artist: String = "Artist",
        album: String? = "Album",
        podcast: Boolean = false,
    ) = RankedSong(
        song = Song(videoId = id, title = title, artist = artist, thumbnailUrl = null, albumName = album, isPodcast = podcast),
        ms = 180_000L,
        plays = 1,
    )

    @Test
    fun `R1 same album id folds across collaboration credits without double counting`() {
        val solo = NameEntry(name = "Album X", sub = "Artist A", id = "MPREb_col", ms = 3_000L, plays = 1)
        val collab = NameEntry(name = "Album X", sub = "Artist A & Artist B", id = "MPREb_col", ms = 2_000L, plays = 2)

        val folded = ListeningStats.foldAlbumsByTitle(listOf(collab, solo))

        assertEquals(1, folded.size)
        assertEquals("MPREb_col", folded.single().id)
        assertEquals(5_000L, folded.single().ms)
        assertEquals(3, folded.single().plays)
    }

    @Test
    fun `R1 language report preserves Unknown and avoids double counting`() {
        val rows = listOf(
            song("v1", "Track One (Telugu)", album = "OST"),
            song("v2", "Track Two", album = "Telugu Hits"),
            song("v3", "Untitled Song", album = null),
            song("v4", "Episode 1 (Hindi)", album = null, podcast = true),
        )

        val report = languageReport(rows)

        assertEquals(listOf("Telugu", "Unknown"), report.map { it.title })
        assertEquals(360_000L, report.first { it.title == "Telugu" }.ms)
        assertEquals(2, report.first { it.title == "Telugu" }.plays)
        assertEquals(180_000L, report.first { it.title == "Unknown" }.ms)
        assertFalse(report.any { it.browseId != null })
    }

    @Test
    fun `R2 streaks handle qualifying threshold, skipped day, yesterday anchor, and future dates`() {
        val today = LocalDate.of(2026, 12, 29)
        val days = mapOf(
            "2026-12-20" to STREAK_QUALIFYING_MS,
            "2026-12-21" to STREAK_QUALIFYING_MS * 2,
            "2026-12-22" to STREAK_QUALIFYING_MS,
            "2026-12-23" to STREAK_QUALIFYING_MS,
            // skipped 24th, 25th below threshold
            "2026-12-25" to STREAK_QUALIFYING_MS - 1L,
            "2026-12-27" to STREAK_QUALIFYING_MS,
            "2026-12-28" to STREAK_QUALIFYING_MS,
            // future date from timezone jump must be ignored
            "2026-12-30" to STREAK_QUALIFYING_MS * 5,
            "bad-date" to STREAK_QUALIFYING_MS * 5,
        )

        val streaks = computeListeningStreaks(days, today)

        assertEquals(2, streaks.currentDays)
        assertEquals(4, streaks.longestDays)
        assertEquals(6, streaks.qualifyingDays)
    }

    @Test
    fun `R2 streak resets to zero when neither today nor yesterday qualifies`() {
        val today = LocalDate.of(2026, 12, 29)
        val streaks = computeListeningStreaks(
            mapOf("2026-12-27" to STREAK_QUALIFYING_MS * 2),
            today,
        )
        assertEquals(0, streaks.currentDays)
        assertEquals(1, streaks.longestDays)
    }

    @Test
    fun `R3 daily trends reconcile ms and plays across sorted days`() {
        val days = mapOf(
            "2026-12-03" to 300_000L,
            "2026-12-01" to 120_000L,
            "2026-12-02" to 0L,
        )
        val trackDays = mapOf(
            "2026-12-01" to DayStats(ms = 120_000L, plays = 1),
            "2026-12-03" to DayStats(ms = 300_000L, plays = 2),
            "2026-12-04" to DayStats(ms = 60_000L, plays = 1),
        )

        val trends = computeDailyTrends(days, trackDays)

        assertEquals(listOf("2026-12-01", "2026-12-03", "2026-12-04"), trends.map { it.date })
        assertEquals(480_000L, trends.sumOf { it.ms })
        assertEquals(4, trends.sumOf { it.plays })
    }
}
