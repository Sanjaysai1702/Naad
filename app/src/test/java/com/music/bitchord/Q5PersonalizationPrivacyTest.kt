package com.music.bitchord

import com.music.bitchord.data.YtMusicRepository.SearchPage
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.ListeningRecorder
import com.music.bitchord.ui.SearchPersonalizationController
import com.music.bitchord.ui.SearchPersonalizationController.Candidates
import com.music.bitchord.ui.searchFallback
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class Q5PersonalizationPrivacyTest {
    @get:Rule val temp = TemporaryFolder()
    private val previous = ListeningStats.personalizationEnabled.value
    private val enabled = ListeningStats::setPersonalizationEnabled
    private val calls = mutableListOf<Triple<String, SearchFilter, Boolean>>()
    private val published = mutableListOf<String>()
    private var lookups = 0
    private var favorite = "c"
    private val songs = listOf(row("a"), row("b"), row("c"))

    @Before fun enable() = enabled(true)
    @After fun restore() = enabled(previous)

    private fun row(id: String) = SearchResult.Track(
        Song(videoId = id, title = "Same Title", artist = "Artist $id", thumbnailUrl = null, durationText = "3:30"),
    )

    private fun page(rows: List<SearchResult> = songs) = Candidates(rows, "more", emptyMessage = "No results")

    private fun TestScope.controller(
        first: suspend () -> Candidates = { page() },
        more: suspend (String, SearchFilter) -> SearchPage? = { _, _ -> null },
        counts: suspend () -> Map<String, Int> = { mapOf(favorite to 100) },
    ) = SearchPersonalizationController(
        scope = backgroundScope,
        fetch = { query, filter, _, policyRefresh ->
            calls += Triple(query, filter, policyRefresh)
            first()
        },
        next = more,
        playCounts = { lookups++; counts() },
        prefetch = { published += (it.first() as SearchResult.Track).song.videoId },
        rankingDispatcher = StandardTestDispatcher(testScheduler),
    )

    private fun SearchPersonalizationController.ids() =
        (results.value as UiState.Success).data.map { (it as SearchResult.Track).song.videoId }

    @Test fun disabledRankingIgnoresHistoryAndReenableRestoresIt() = runTest {
        val search = controller()
        search.search("Same Title", SearchFilter.SONGS)
        runCurrent()
        assertEquals("c", search.ids().first())
        enabled(false)
        runCurrent()
        assertEquals(Triple("Same Title", SearchFilter.SONGS, true), calls.last())
        val first = search.ids()
        assertEquals("a", first.first())
        favorite = "b"
        search.search("Same Title", SearchFilter.SONGS, refresh = true)
        runCurrent()
        assertEquals(first, search.ids())
        assertEquals(1, lookups) // Only the enabled request read history.
        enabled(true)
        runCurrent()
        assertEquals("b", search.ids().first())
        assertEquals(2, lookups)
    }

    @Test fun staleInitialResponseCannotPublishOrRepopulateCache() = runTest {
        val late = CompletableDeferred<Candidates>()
        val search = controller(first = {
            if (calls.size == 1) withContext(NonCancellable) { late.await() } else page(listOf(row("new")))
        })
        search.search("Same Title", SearchFilter.SONGS)
        runCurrent()
        assertEquals(1, calls.size)
        enabled(false)
        runCurrent()
        late.complete(page(listOf(row("obsolete"))))
        runCurrent()
        assertEquals(listOf("new"), published)
        assertEquals(0, lookups)
        search.search("Same Title", SearchFilter.SONGS)
        runCurrent()
        assertEquals(2, calls.size)
        assertEquals(listOf("new"), search.ids())
    }

    @Test fun staleContinuationCannotOverwriteNewPageOrCache() = runTest {
        val late = CompletableDeferred<SearchPage>()
        var requests = 0
        val search = controller(more = { token, filter ->
            assertEquals("more", token)
            assertEquals(SearchFilter.SONGS, filter)
            if (++requests == 1) withContext(NonCancellable) { late.await() }
            else SearchPage(listOf(row("valid")), null)
        })
        search.search("Same Title", SearchFilter.SONGS)
        runCurrent()
        search.loadMore()
        runCurrent()
        assertTrue(search.loadingMore.value)
        assertEquals(1, requests)
        enabled(false)
        runCurrent()
        assertFalse(search.loadingMore.value)
        search.loadMore()
        runCurrent()
        late.complete(SearchPage(listOf(row("stale")), "another"))
        runCurrent()
        assertEquals(listOf("a", "b", "c", "valid"), search.ids())
        search.search("Same Title", SearchFilter.SONGS)
        runCurrent()
        search.loadMore()
        runCurrent()
        assertEquals(2, requests)
        assertEquals(2, calls.size)
        assertEquals(listOf("a", "b", "c", "valid"), search.ids())
        assertEquals(1, lookups)
    }

    @Test fun rapidOffOnBetweenSchedulerTurnsInvalidatesPendingHistoryRead() = runTest {
        val pending = CompletableDeferred<Map<String, Int>>()
        val search = controller(counts = {
            if (lookups == 1) withContext(NonCancellable) { pending.await() } else mapOf("b" to 10)
        })
        search.search("Same Title", SearchFilter.SONGS)
        runCurrent()
        assertEquals(1, lookups)
        enabled(false)
        enabled(true)
        runCurrent()
        pending.complete(mapOf("a" to 100))
        runCurrent()
        assertEquals(listOf("b"), published)
        assertEquals(2, calls.size)
        assertEquals("b", search.ids().first())
    }

    @Test fun editingOrLeavingSearchNeverSubmitsDraftAndOldPrefixIsGone() = runTest {
        val search = controller()
        search.search("Same", SearchFilter.SONGS)
        runCurrent()
        search.clear()
        enabled(false)
        runCurrent()
        assertNull(search.results.value)
        assertEquals(1, calls.size)
        search.search("Same Title", SearchFilter.SONGS)
        assertTrue(search.results.value is UiState.Loading)
        runCurrent()
        assertEquals(1, lookups)
    }

    @Test fun recreatedControllerStartsDisabledAndOfflineFallbackWorks() = runTest {
        enabled(false)
        val search = controller(first = {
            page(searchFallback("Same", null, listOf(row("offline").song)))
        })
        search.search("Same", SearchFilter.ALL)
        runCurrent()
        assertEquals(listOf("offline"), search.ids())
        assertEquals(0, lookups)
    }

    @Test fun disabledPlaybackSkipsSamplingBeforeAnyOptionalLookup() = runTest {
        val track = row("12345678901").song
        var ticks = 0
        ListeningRecorder.sample(track, 120_000L) { ticks++; 1_000L }
        assertEquals(1, ticks)
        enabled(false)
        repeat(2) { ListeningRecorder.sample(track, 120_000L) { ticks++; 2_000L } }
        ListeningRecorder.onStopped(manual = true)
        assertEquals(1, ticks)
    }

    @Test fun disablingStopsNewRecordsWithoutRemovingPersistedReplay() = runTest {
        // Bind only the Android files directory. Exercise the real bucket writer and reader.
        val fields = listOf("directory", "open", "dirty", "version", "cached").associate {
            val field = ListeningStats::class.java.getDeclaredField(it).apply { isAccessible = true }
            field to field.get(ListeningStats)
        }
        fun set(name: String, value: Any?) = fields.keys.single { it.name == name }.set(ListeningStats, value)
        try {
            set("directory", temp.newFolder())
            set("open", null)
            set("dirty", false)
            set("cached", null)
            ListeningStats.record(row("saved").song, 60_000L, countsAsPlay = true)
            val before = ListeningStats.exportAll().single().tracks.single()
            assertEquals("saved", before.id)
            assertEquals(60_000L, before.ms)
            // The first tick after re-enabling must not count the disabled interval.
            val track = row("saved").song
            ListeningRecorder.sample(track, 120_000L) { 1_000L }
            enabled(false)
            ListeningStats.record(row("private").song, 30_000L, countsAsPlay = true)
            val after = ListeningStats.exportAll().single().tracks.single()
            assertEquals(before.id, after.id)
            assertEquals(before.ms, after.ms)
            assertEquals(before.plays, after.plays)
            enabled(true)
            ListeningRecorder.sample(track, 120_000L) { 6_000L }
            ListeningRecorder.sample(track, 120_000L) { 7_000L }
            assertEquals(61_000L, ListeningStats.exportAll().single().tracks.single().ms)
        } finally {
            ListeningRecorder.stopPersonalization()
            fields.forEach { (field, value) -> field.set(ListeningStats, value) }
        }
    }
}
