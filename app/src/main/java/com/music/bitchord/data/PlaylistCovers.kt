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

    internal fun coverFileName(playlistId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(playlistId.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(24)
        return "$hex.jpg"
    }

    internal fun coverInSampleSize(width: Int, height: Int, maxPx: Int = MAX_COVER_PX): Int {
        if (width <= 0 || height <= 0 || maxPx <= 0) return 1
        var sample = 1
        val largest = maxOf(width, height)
        while (largest / (sample * 2) >= maxPx) sample *= 2
        return sample
    }

    internal fun existingCoverFile(dir: File, playlistId: String): File? {
        val file = File(dir, coverFileName(playlistId))
        return file.takeIf { it.isFile && it.length() > 0L }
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
        val dest = File(target, coverFileName(playlistId))
        val tmp = File(target, "${coverFileName(playlistId)}.tmp")
        var scaled: Bitmap? = null
        return try {
            val bitmap = scaleIfNeeded(decoded, MAX_COVER_PX).also { if (it !== decoded) scaled = it }
            FileOutputStream(tmp).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) return false
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) return false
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
        val file = File(dir(context), coverFileName(playlistId))
        val removed = if (file.exists()) file.delete() else false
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
