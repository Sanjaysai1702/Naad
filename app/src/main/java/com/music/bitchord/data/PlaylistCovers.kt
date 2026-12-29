package com.music.bitchord.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Local custom cover images for playlists, stored as bounded JPEGs inside
 * app-private storage so revoked photo-picker URI grants never break them.
 */
object PlaylistCovers {
    const val MAX_COVER_PX = 512
    private const val JPEG_QUALITY = 85
    private const val DIR_NAME = "playlist_covers"

    private val _revision = MutableStateFlow(0)
    val revision = _revision.asStateFlow()

    private fun coverHash(playlistId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(playlistId.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    internal fun coverFileName(playlistId: String, stamp: Long? = null): String {
        val hash = coverHash(playlistId)
        return if (stamp == null) "$hash.jpg" else "${hash}_$stamp.jpg"
    }

    private fun matchingCoverFiles(dir: File, playlistId: String): List<File> {
        val hash = coverHash(playlistId)
        return dir.listFiles { file ->
            file.isFile && (file.name == "$hash.jpg" || (file.name.startsWith("${hash}_") && file.name.endsWith(".jpg")))
        }?.toList().orEmpty()
    }

    internal fun coverInSampleSize(width: Int, height: Int, maxPx: Int = MAX_COVER_PX): Int {
        if (width <= 0 || height <= 0 || maxPx <= 0) return 1
        var sample = 1
        val largest = maxOf(width, height)
        while (largest / (sample * 2) >= maxPx) sample *= 2
        return sample
    }

    internal fun existingCoverFile(dir: File, playlistId: String): File? =
        matchingCoverFiles(dir, playlistId)
            .filter { it.length() > 0L }
            .maxByOrNull { it.name }

    /**
     * Atomically moves [tempFile] into a fresh versioned name under [dir] and
     * removes older covers for [playlistId] so Coil always sees a new cache key.
     */
    internal fun installCoverFile(
        dir: File,
        playlistId: String,
        tempFile: File,
        stamp: Long = System.nanoTime(),
    ): File? {
        dir.mkdirs()
        val dest = File(dir, coverFileName(playlistId, stamp))
        if (dest.exists()) dest.delete()
        if (!tempFile.renameTo(dest)) return null
        matchingCoverFiles(dir, playlistId)
            .filter { it.name != dest.name }
            .forEach { it.delete() }
        return dest
    }

    internal fun clearCoversInDir(dir: File, playlistId: String): Boolean {
        val files = matchingCoverFiles(dir, playlistId)
        var removed = false
        for (file in files) {
            if (file.delete()) removed = true
        }
        return removed
    }

    private fun dir(context: Context): File = File(context.applicationContext.filesDir, DIR_NAME)

    fun coverFile(context: Context, playlistId: String): File? =
        existingCoverFile(dir(context), playlistId)

    fun coverUri(context: Context, playlistId: String): String? =
        coverFile(context, playlistId)?.let { Uri.fromFile(it).toString() }

    /** Decodes [sourceUri] bounded to [MAX_COVER_PX] and saves it atomically as JPEG. */
    fun save(context: Context, playlistId: String, sourceUri: Uri): Boolean {
        val resolver = context.applicationContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val readBounds = runCatching {
            resolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            bounds.outWidth > 0 && bounds.outHeight > 0
        }.getOrDefault(false)
        if (!readBounds) return false

        val sample = coverInSampleSize(bounds.outWidth, bounds.outHeight, MAX_COVER_PX)
        val decoded = runCatching {
            resolver.openInputStream(sourceUri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }.getOrNull() ?: return false

        val target = dir(context).apply { mkdirs() }
        val stamp = System.nanoTime()
        val tmp = File(target, "${coverFileName(playlistId, stamp)}.tmp")
        var scaled: Bitmap? = null
        return try {
            val bitmap = scaleIfNeeded(decoded, MAX_COVER_PX).also { if (it !== decoded) scaled = it }
            FileOutputStream(tmp).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) return false
            }
            if (installCoverFile(target, playlistId, tmp, stamp) == null) return false
            _revision.value += 1
            true
        } catch (_: Exception) {
            false
        } finally {
            tmp.delete()
            scaled?.recycle()
            decoded.recycle()
        }
    }

    fun clear(context: Context, playlistId: String): Boolean {
        val removed = clearCoversInDir(dir(context), playlistId)
        if (removed) _revision.value += 1
        return removed
    }

    private fun scaleIfNeeded(bitmap: Bitmap, maxPx: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val largest = maxOf(w, h)
        if (largest <= maxPx) return bitmap
        val ratio = maxPx.toFloat() / largest.toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }
}
