package com.music.bitchord

import com.music.bitchord.download.Downloader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

class FinalFourUpgradesTest {

    private fun startOneShotServer(
        handler: (rangeHeader: String?) -> Triple<Int, List<Pair<String, String>>, ByteArray>,
    ): Triple<ServerSocket, AtomicReference<String?>, () -> Unit> {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val seenRange = AtomicReference<String?>(null)
        val worker = thread(isDaemon = true) {
            runCatching {
                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    var line: String?
                    var range: String? = null
                    while (true) {
                        line = reader.readLine() ?: break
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
    fun `D2 fetchResumableFile sends non-zero Range and produces identical bytes on 206`() = runBlocking {
        val full = ByteArray(1000) { (it % 251).toByte() }
        val (server, seenRange, stop) = startOneShotServer { range ->
            if (range == "bytes=400-") {
                Triple(
                    206,
                    listOf("Content-Range" to "bytes 400-999/1000", "ETag" to "\"etag-1\""),
                    full.copyOfRange(400, 1000),
                )
            } else {
                Triple(200, emptyList(), full)
            }
        }
        val temp = File.createTempFile("naad_d2_206_", ".part")
        try {
            temp.writeBytes(full.copyOfRange(0, 400))
            val total = Downloader.fetchResumableFile(
                url = "http://127.0.0.1:${server.localPort}/track",
                partFile = temp,
                expectedTotal = 1000L,
                expectedEtag = "\"etag-1\"",
            )
            assertEquals("bytes=400-", seenRange.get())
            assertEquals(1000L, total)
            assertEquals(1000L, temp.length())
            assertArrayEquals(full, temp.readBytes())
        } finally {
            stop()
            temp.delete()
        }
    }

    @Test
    fun `D2 fetchResumableFile truncates safely when server ignores Range with 200`() = runBlocking {
        val full = ByteArray(1000) { ((it * 7) % 251).toByte() }
        val (server, _, stop) = startOneShotServer { Triple(200, emptyList(), full) }
        val temp = File.createTempFile("naad_d2_200_", ".part")
        try {
            temp.writeBytes(full.copyOfRange(0, 400))
            val total = Downloader.fetchResumableFile(
                url = "http://127.0.0.1:${server.localPort}/track",
                partFile = temp,
                expectedTotal = 1000L,
            )
            assertEquals(1000L, total)
            assertEquals(1000L, temp.length())
            assertArrayEquals(full, temp.readBytes())
        } finally {
            stop()
            temp.delete()
        }
    }

    @Test
    fun `D2 fetchResumableFile treats matching 416 as already complete`() = runBlocking {
        val (server, _, stop) = startOneShotServer {
            Triple(416, listOf("Content-Range" to "bytes */1000", "ETag" to "\"stable\""), ByteArray(0))
        }
        val temp = File.createTempFile("naad_d2_416_", ".part")
        try {
            temp.writeBytes(ByteArray(1000) { 1 })
            val total = Downloader.fetchResumableFile(
                url = "http://127.0.0.1:${server.localPort}/track",
                partFile = temp,
                expectedTotal = 1000L,
                expectedEtag = "\"stable\"",
            )
            assertEquals(1000L, total)
        } finally {
            stop()
            temp.delete()
        }
    }

    @Test
    fun `D2 fetchResumableFile deletes partial file on ETag mismatch`() = runBlocking {
        val full = ByteArray(1000) { (it % 251).toByte() }
        val (server, seenRange, stop) = startOneShotServer {
            Triple(
                206,
                listOf("Content-Range" to "bytes 400-999/1000", "ETag" to "\"etag-new\""),
                full.copyOfRange(400, 1000),
            )
        }
        val temp = File.createTempFile("naad_d2_etag_", ".part")
        try {
            temp.writeBytes(full.copyOfRange(0, 400))
            val failed = runCatching {
                Downloader.fetchResumableFile(
                    url = "http://127.0.0.1:${server.localPort}/track",
                    partFile = temp,
                    expectedTotal = 1000L,
                    expectedEtag = "\"etag-old\"",
                )
            }.isFailure
            assertEquals("bytes=400-", seenRange.get())
            org.junit.Assert.assertTrue(failed)
            org.junit.Assert.assertFalse(temp.exists())
        } finally {
            stop()
            temp.delete()
            File(temp.parentFile, "${temp.name}.etag").delete()
        }
    }

    @Test
    fun `D2 fetchResumableFile persists and enforces sidecar ETag without caller parameter`() = runBlocking {
        val full = ByteArray(1000) { ((it * 3) % 251).toByte() }
        val (server, seenRange, stop) = startOneShotServer { range ->
            if (range == "bytes=400-") {
                Triple(
                    206,
                    listOf("Content-Range" to "bytes 400-999/1000", "ETag" to "\"etag-sidecar-1\""),
                    full.copyOfRange(400, 1000),
                )
            } else {
                Triple(200, listOf("ETag" to "\"etag-sidecar-1\""), full)
            }
        }
        val temp = File.createTempFile("naad_d2_sidecar_", ".part")
        val sidecar = File(temp.parentFile, "${temp.name}.etag")
        try {
            temp.writeBytes(full.copyOfRange(0, 400))
            sidecar.writeText("\"etag-sidecar-1\"")
            val total = Downloader.fetchResumableFile(
                url = "http://127.0.0.1:${server.localPort}/track",
                partFile = temp,
                expectedTotal = 1000L,
            )
            assertEquals("bytes=400-", seenRange.get())
            assertEquals(1000L, total)
            assertArrayEquals(full, temp.readBytes())
            org.junit.Assert.assertFalse(sidecar.exists())
        } finally {
            stop()
            temp.delete()
            sidecar.delete()
        }
    }
}
