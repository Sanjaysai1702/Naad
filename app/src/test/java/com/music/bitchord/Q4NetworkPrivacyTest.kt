package com.music.bitchord

import com.music.bitchord.auth.sessionId
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.youtubePlaylistId
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.ui.FeedRefreshController
import com.music.bitchord.ui.SearchPersonalizationController
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import com.music.bitchord.data.Http
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class Q4NetworkPrivacyTest {

    @After
    fun restoreDefault() {
        ListeningStats.setPersonalizationEnabled(true)
    }

    @Test
    fun `youtubePlaylistId enforces HTTPS, exact host, no userInfo or port, and rejects malformed links`() {
        assertEquals("PL123456", youtubePlaylistId("https://music.youtube.com/playlist?list=PL123456"))
        assertEquals("PL123456", youtubePlaylistId("https://www.youtube.com/watch?v=abc&list=PL123456"))
        assertEquals("PL123456", youtubePlaylistId("https://youtu.be/dQw4w9WgXcQ?list=PL123456"))

        // Rejected: cleartext, wrong host, userInfo, custom port, control chars, duplicate list=, oversized
        assertNull(youtubePlaylistId("http://music.youtube.com/playlist?list=PL123456"))
        assertNull(youtubePlaylistId("https://evil.example/playlist?list=PL123456"))
        assertNull(youtubePlaylistId("https://user:pass@music.youtube.com/playlist?list=PL123456"))
        assertNull(youtubePlaylistId("https://music.youtube.com:8443/playlist?list=PL123456"))
        assertNull(youtubePlaylistId("https://music.youtube.com/playlist?list=PL123\n456"))
        assertNull(youtubePlaylistId("https://music.youtube.com/playlist?list=PL1&list=PL2"))
        assertNull(youtubePlaylistId("https://music.youtube.com/playlist?list=" + "a".repeat(2050)))
    }

    @Test
    fun `sessionId hashes cookie rather than exposing raw credential value`() {
        val rawCookie = "SAPISID=synthetic-secret-cookie-value-12345"
        val id = sessionId(rawCookie, dataSyncId = null)
        assertNotNull(id)
        assertFalse(id.contains("synthetic-secret"))
        assertFalse(id.contains("SAPISID"))
        assertEquals(24, id.length)
    }

    @Test
    fun `optional integrations disabled produce zero historical or background requests`() = runTest {
        ListeningStats.setPersonalizationEnabled(false)
        val refreshController = FeedRefreshController(
            clockMs = { 10_000L },
            isPowerSaveMode = { true },
            isOnline = { true },
        )
        val historicalLookups = AtomicInteger(0)
        val optionalCalls = AtomicInteger(0)

        val searchController = SearchPersonalizationController(
            scope = backgroundScope,
            fetch = { _, _, _, _ ->
                val song = Song(videoId = "x", title = "test", artist = "Synthetic", thumbnailUrl = null, durationText = "1:00")
                SearchPersonalizationController.Candidates(listOf(SearchResult.Track(song)), emptyMessage = "Empty")
            },
            next = { _, _ -> null },
            playCounts = {
                historicalLookups.incrementAndGet()
                mapOf("x" to 10)
            },
            prefetch = {},
            rankingDispatcher = StandardTestDispatcher(testScheduler),
        )
        searchController.search("test", SearchFilter.SONGS)
        runCurrent()
        assertTrue(searchController.results.value is com.music.bitchord.data.model.UiState.Success)
        refreshController.trigger(this, FeedRefreshController.Kind.CHARTS, "acct-1") {
            optionalCalls.incrementAndGet()
            true
        }

        assertEquals(0, historicalLookups.get())
        assertEquals(0, optionalCalls.get())
    }

    @Test
    fun `production Http client and transportClient omit credentials on signed-out requests`() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"ok\":true}"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"ok\":true}"))
        server.start()
        try {
            val req = Request.Builder().url(server.url("/search?q=synthetic")).build()
            Http.client.newCall(req).execute().use { resp -> assertEquals(200, resp.code) }
            val primary = server.takeRequest()
            assertNull(primary.getHeader("Cookie"))
            assertNull(primary.getHeader("Authorization"))
            assertNull(primary.getHeader("SAPISID"))
            assertTrue(primary.path!!.startsWith("/search"))

            Http.transportClient.newCall(req).execute().use { resp -> assertEquals(200, resp.code) }
            val thirdParty = server.takeRequest()
            assertNull(thirdParty.getHeader("Cookie"))
            assertNull(thirdParty.getHeader("Authorization"))
            assertNull(thirdParty.getHeader("SAPISID"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `production TrackLog strips tokens, cookies, signatures, and auth headers`() {
        val raw = "GET https://example.com/stream?access_token=abc123&api_key=k999&sig=xyz&lsig=l1 " +
            "Authorization: Bearer super-secret-jwt " +
            "Cookie: SAPISID=cookie-secret; SID=sid-secret"
        var captured = ""
        val previousEcho = TrackLog.echo
        TrackLog.echo = { _, _, message, _ -> captured = message }
        try {
            TrackLog.d("Q4", raw)
        } finally {
            TrackLog.echo = previousEcho
        }
        assertTrue(captured.isNotEmpty())
        assertFalse(captured.contains("abc123"))
        assertFalse(captured.contains("k999"))
        assertFalse(captured.contains("xyz"))
        assertFalse(captured.contains("super-secret-jwt"))
        assertFalse(captured.contains("cookie-secret"))
        assertFalse(captured.contains("sid-secret"))
    }
}
