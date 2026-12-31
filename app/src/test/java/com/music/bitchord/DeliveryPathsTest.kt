package com.music.bitchord

import com.music.bitchord.data.AppUpdateChecker
import com.music.bitchord.data.Http
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.scrobbling.ListenBrainzManager
import com.music.bitchord.data.scrobbling.ResonanceManager
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.download.DownloadTransfer
import com.music.bitchord.download.Downloader
import com.music.bitchord.ui.FeedRefreshController
import com.music.bitchord.ui.FeedRefreshController.Kind
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class DeliveryPathsTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun coldHomeLoadsOnceOnMeteredAndSaverAndTimeoutSettles() = runTest {
        var online = true
        val feed = FeedRefreshController(isPowerSaveMode = { true }, isMetered = { true }, isOnline = { online })
        val failures = mutableListOf<Boolean>()
        var calls = 0
        fun load(cached: Boolean = false) = feed.loadScreen(this, Kind.HOME, null, cached, false, { failures.add(it) }) {
            calls++
            delay(100_000)
            true
        }
        repeat(10) { load() }
        runCurrent()
        assertEquals(1, calls)
        advanceUntilIdle()
        assertEquals(12_000L, currentTime)
        assertEquals(listOf(false), failures)
        assertNull(load(cached = true))
        online = false
        load()
        assertEquals(listOf(false, true), failures)
        online = true
        feed.onReconnect()
        feed.loadScreen(this, Kind.HOME, null, false, false, { fail() }) { calls++; true }
        advanceUntilIdle()
        assertEquals(2, calls)
    }

    @Test fun privateTransferRestoresActualInterruptedBytes() = runBlocking {
        val server = MockWebServer()
        val bytes = ByteArray(1000) { (it % 251).toByte() }
        val tag = "\"song-v1\""
        server.enqueue(MockResponse().setHeader("ETag", tag)
            .setBody(okio.Buffer().write(bytes, 0, 400)).setHeader("Content-Length", 1000)
            .setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.DISCONNECT_AT_END))
        server.enqueue(MockResponse().setResponseCode(206).setHeader("ETag", tag)
            .setHeader("Content-Range", "bytes 400-999/1000").setBody(okio.Buffer().write(bytes, 400, 600)))
        server.start()
        try {
            val dir = temp.newFolder()
            val url = server.url("/synthetic").toString()
            suspend fun download() = DownloadTransfer(dir, "id") { true }.receive(
                "track|format", { file, progress ->
                    Downloader.fetchResumableFile(url, partFile = file, onProgress = progress)
                }, { _, _ -> },
            )
            assertTrue(runCatching { download() }.exceptionOrNull() is IOException)
            assertEquals(400L, dir.listFiles()!!.single { it.extension == "part" }.length())
            val restored = download()
            assertNull(server.takeRequest().getHeader("Range"))
            val resumed = server.takeRequest()
            assertEquals("bytes=400-", resumed.getHeader("Range"))
            assertEquals(tag, resumed.getHeader("If-Range"))
            assertArrayEquals(bytes, restored.readBytes())
        } finally { server.shutdown() }
    }

    @Test fun interruptedTransferHonorsNetworkAndCancellation() = runBlocking {
        val dir = temp.newFolder()
        var allowed = true
        val job = DownloadTransfer(dir, "id") { allowed }
        val failure = runCatching {
            job.receive("audio", { file, progress ->
                file.writeBytes(byteArrayOf(1))
                allowed = false
                progress(1, 20)
            }, { _, _ -> fail() })
        }
        assertTrue(failure.exceptionOrNull() is IOException)
        assertTrue(runCatching { job.receive("audio", { _, _ -> fail() }, { _, _ -> }) }.isFailure)
        allowed = true
        assertTrue(runCatching {
            job.receive("audio", { _, _ -> throw CancellationException() }, { _, _ -> })
        }.exceptionOrNull() is CancellationException)
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test fun productionRequestsRespectOptOutAndSignOut() = runBlocking {
        val hosts = mutableListOf<String>()
        val auth = mutableListOf<Boolean>()
        val client = Http.transportClient.newBuilder().addInterceptor { chain ->
            val request = chain.request()
            hosts.add(request.url.host)
            auth.add(request.header("Authorization") != null)
            assertNull(request.header("Cookie"))
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body("[]".toResponseBody()).build()
        }.build()
        val updates = AppSettings.autoUpdateCheck
        val enabled = AppSettings.listenBrainzEnabled
        val token = AppSettings.listenBrainzToken
        val previous = Triple(updates.value, enabled.value, token.value)
        val song = Song(videoId = "x", title = "Test", artist = "Fixture", thumbnailUrl = null, durationText = "3:00")
        suspend fun send() {
            AppUpdateChecker.check(client)
            ListenBrainzManager.submitPlayingNow("synthetic", song, 0L, client = client)
        }
        try {
            updates.value = true
            enabled.value = true
            token.value = "synthetic"
            send()
            assertEquals(listOf("api.github.com", "api.listenbrainz.org"), hosts)
            assertEquals(listOf(false, true), auth)
            hosts.clear()
            updates.value = false
            enabled.value = false
            send()
            enabled.value = true
            token.value = ""
            send()
            assertTrue(hosts.isEmpty())
        } finally {
            updates.value = previous.first
            enabled.value = previous.second
            token.value = previous.third
        }
    }

    @Test fun resonanceChecksConsentDestinationAndCurrentAccountAtDispatch() = runBlocking {
        val settings = AppSettings
        val fields = listOf(settings.resonanceServer, settings.resonanceUsername, settings.resonanceApiKey)
        val previous = fields.map { it.value }
        val original = settings.resonanceEnabled.value
        val hosts = mutableListOf<String>()
        val client = Http.transportClient.newBuilder().addInterceptor { chain ->
            val request = chain.request()
            hosts += request.url.host
            assertTrue(request.isHttps)
            assertNotNull(request.header("Authorization"))
            assertNull(request.header("Cookie"))
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body("{}".toResponseBody()).build()
        }.build()
        val song = Song(videoId = "x", title = "Test", artist = "Fixture", thumbnailUrl = null, durationText = "3:00")
        suspend fun send(server: String) = ResonanceManager.submitPlayingNow(
            server, "fixture", "synthetic", song, 0, client = client,
        )
        try {
            fields.zip(listOf("https://host.invalid", "fixture", "synthetic")).forEach { (f, v) -> f.value = v }
            settings.resonanceEnabled.value = true
            assertTrue(send(fields.first().value))
            assertFalse(send("https://other.invalid"))
            assertFalse(send("http://host.invalid"))
            settings.resonanceEnabled.value = false
            assertFalse(send(fields.first().value))
            settings.resonanceEnabled.value = true
            settings.resonanceUsername.value = "different"
            assertFalse(send(fields.first().value))
            assertEquals(listOf("host.invalid"), hosts)
        } finally {
            fields.zip(previous).forEach { (f, v) -> f.value = v }
            settings.resonanceEnabled.value = original
        }
    }
}
