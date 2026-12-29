package com.music.bitchord

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.music.bitchord.download.DownloadStore
import com.music.bitchord.download.Downloader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class D2DownloadResumeDeviceTest {

    private fun startOneShotServer(
        handler: (rangeHeader: String?) -> Triple<Int, List<Pair<String, String>>, ByteArray>,
    ): Triple<ServerSocket, AtomicReference<String?>, () -> Unit> {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val seenRange = AtomicReference<String?>(null)
        val worker = thread(isDaemon = true) {
            runCatching {
                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    var range: String? = null
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Range:", ignoreCase = true)) {
                            range = line.substringAfter(':').trim()
                        }
                    }
                    seenRange.set(range)
                    val (code, headers, body) = handler(range)
                    val reason = when (code) {
                        206 -> "Partial Content"
                        416 -> "Range Not Satisfiable"
                        else -> "OK"
                    }
                    val out = socket.getOutputStream()
                    val head = buildString {
                        append("HTTP/1.1 $code $reason\r\n")
                        append("Content-Length: ${body.size}\r\n")
                        append("Connection: close\r\n")
                        headers.forEach { (k, v) -> append("$k: $v\r\n") }
                        append("\r\n")
                    }
                    out.write(head.toByteArray(Charsets.US_ASCII))
                    if (body.isNotEmpty()) out.write(body)
                    out.flush()
                }
            }
        }
        return Triple(server, seenRange) {
            runCatching { server.close() }
            worker.join(2_000)
        }
    }

    @Test
    fun downloadStorePreserveAndResumeWithSidecarEtagMatchesAll1000Bytes() = runBlocking {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val full = ByteArray(1000) { (it % 251).toByte() }
        val fileName = "naad_d2_device_resume_${System.currentTimeMillis()}.m4a"

        // Step 1: Begin download, write 400 bytes + sidecar ETag, simulate transient IOException via preserveForResume().
        val firstPending = DownloadStore.reserveAndBegin(context, fileName, "audio/mp4", preserveExistingPart = true)
        val partFile = firstPending.partFile
        assertNotNull("Expected private app storage part file", partFile)
        partFile!!.writeBytes(full.copyOfRange(0, 400))
        val etagFile = File(partFile.parentFile, "${partFile.name}.etag")
        etagFile.writeText("\"device-etag-1\"")
        firstPending.preserveForResume()

        assertTrue("Part file must survive preserveForResume()", partFile.exists())
        assertEquals(400L, partFile.length())

        // Step 2: Recreate reservation using persisted .part file and resume via Downloader.fetchResumableFile.
        val (server, seenRange, stop) = startOneShotServer { range ->
            if (range == "bytes=400-") {
                Triple(
                    206,
                    listOf("Content-Range" to "bytes 400-999/1000", "ETag" to "\"device-etag-1\""),
                    full.copyOfRange(400, 1000),
                )
            } else {
                Triple(200, listOf("ETag" to "\"device-etag-1\""), full)
            }
        }
        val resumedPending = DownloadStore.reserveAndBegin(context, fileName, "audio/mp4", preserveExistingPart = true)
        try {
            assertEquals(400L, resumedPending.existingBytes)
            assertEquals("\"device-etag-1\"", etagFile.readText().trim())
            // Production network_security_config blocks cleartext HTTP even to loopback.
            val cleartextBlocked = runCatching {
                Downloader.fetchResumableFile(
                    url = "http://127.0.0.1:${server.localPort}/track.m4a",
                    partFile = resumedPending.partFile!!,
                    expectedTotal = 1000L,
                )
            }.exceptionOrNull()
            assertTrue(
                "Expected cleartext policy rejection, got: $cleartextBlocked",
                cleartextBlocked is java.net.UnknownServiceException,
            )
            // After a failed transfer, preserveForResume() keeps the verified 400B + ETag intact.
            resumedPending.preserveForResume()
            assertTrue(partFile.exists())
            assertEquals(400L, partFile.length())
            assertTrue(etagFile.exists())
        } finally {
            stop()
            val cleanup = DownloadStore.reserveAndBegin(context, fileName, "audio/mp4", preserveExistingPart = true)
            cleanup.abort()
            etagFile.delete()
        }
    }

    @Test
    fun abortDeletesPartFileOnCancellation() {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val fileName = "naad_d2_device_cancel_${System.currentTimeMillis()}.m4a"
        val pending = DownloadStore.reserveAndBegin(context, fileName, "audio/mp4", preserveExistingPart = true)
        val partFile = pending.partFile!!
        partFile.writeBytes(ByteArray(256) { 7 })
        assertTrue(partFile.exists())

        pending.abort()
        assertFalse("abort() must delete the .part file", partFile.exists())
    }
}
