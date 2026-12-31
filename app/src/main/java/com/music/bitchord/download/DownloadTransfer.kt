package com.music.bitchord.download

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Keep network bytes separate from the tagged destination, including MediaStore. */
internal class DownloadTransfer(directory: File, id: String, private val allowed: () -> Boolean) {
    private val key = java.util.UUID.nameUUIDFromBytes(id.toByteArray()).toString()
    private val part = File(directory, "$key.part")
    private val tag = File(directory, "$key.part.etag")
    private val format = File(directory, "$key.format")

    fun discard() {
        tag.delete()
        part.delete()
        format.delete()
    }

    suspend fun receive(
        representation: String,
        write: suspend (File, (Long, Long) -> Unit) -> Unit,
        progress: (Long, Long) -> Unit,
    ): File {
        check(allowed()) { "Waiting for an allowed network" }
        part.parentFile?.mkdirs()
        if (!format.exists() || format.readText() != representation || !tag.exists() ||
            !Downloader.strongTag(tag.readText())) discard()
        format.writeText(representation)
        try {
            write(part) { bytes, total ->
                if (!allowed()) throw IOException("Waiting for an allowed network")
                progress(bytes, total)
            }
            currentCoroutineContext().ensureActive()
            check(part.length() > 0) { "Empty transfer" }
            return part
        } catch (cancelled: CancellationException) {
            discard()
            throw cancelled
        } catch (failure: Exception) {
            if (failure !is IOException || !tag.exists() || failure is Downloader.ChangedRepresentation) discard()
            throw failure
        }
    }
}
