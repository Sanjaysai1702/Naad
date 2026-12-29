package com.music.bitchord.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class PlaylistCoversTest {
    @Test
    fun coverFileNameIsStableAndSafeForArbitraryIds() {
        val local = PlaylistCovers.coverFileName("local:playlist:abc/../123")
        val remote = PlaylistCovers.coverFileName("VLPL12345")
        assertEquals(local, PlaylistCovers.coverFileName("local:playlist:abc/../123"))
        assertNotEquals(local, remote)
        assertTrue(local.endsWith(".jpg"))
        assertTrue(local.none { it == '/' || it == '\\' || it == ':' })
    }

    @Test
    fun coverInSampleSizeBoundsLargeImages() {
        assertEquals(1, PlaylistCovers.coverInSampleSize(400, 400, 512))
        assertEquals(1, PlaylistCovers.coverInSampleSize(512, 512, 512))
        assertEquals(2, PlaylistCovers.coverInSampleSize(2000, 1000, 512))
        assertEquals(8, PlaylistCovers.coverInSampleSize(4096, 4096, 512))
        assertEquals(1, PlaylistCovers.coverInSampleSize(0, -10, 512))
    }

    @Test
    fun existingCoverFileIgnoresMissingAndEmptyFiles() {
        val dir = createTempDirectory("covers-test").toFile()
        try {
            assertNull(PlaylistCovers.existingCoverFile(dir, "pl-1"))
            val file = File(dir, PlaylistCovers.coverFileName("pl-1"))
            file.writeBytes(ByteArray(0))
            assertNull(PlaylistCovers.existingCoverFile(dir, "pl-1"))
            file.writeBytes(byteArrayOf(1, 2, 3))
            assertEquals(file, PlaylistCovers.existingCoverFile(dir, "pl-1"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun replacingCoverUsesDistinctNameAndDeletesOlderVersions() {
        val dir = createTempDirectory("covers-replace-test").toFile()
        try {
            val legacy = File(dir, PlaylistCovers.coverFileName("pl-2"))
            legacy.writeBytes(byteArrayOf(9, 9))
            assertEquals(legacy, PlaylistCovers.existingCoverFile(dir, "pl-2"))

            val tmp1 = File(dir, "one.tmp").apply { writeBytes(byteArrayOf(1, 2)) }
            val first = PlaylistCovers.installCoverFile(dir, "pl-2", tmp1, stamp = 100L)
            assertTrue(first != null && first.exists())
            assertTrue(!legacy.exists())
            assertEquals(first, PlaylistCovers.existingCoverFile(dir, "pl-2"))

            val tmp2 = File(dir, "two.tmp").apply { writeBytes(byteArrayOf(3, 4)) }
            val second = PlaylistCovers.installCoverFile(dir, "pl-2", tmp2, stamp = 200L)
            assertTrue(second != null && second.exists())
            assertNotEquals(first!!.name, second!!.name)
            assertTrue(!first.exists())
            assertEquals(second, PlaylistCovers.existingCoverFile(dir, "pl-2"))

            assertTrue(PlaylistCovers.clearCoversInDir(dir, "pl-2"))
            assertNull(PlaylistCovers.existingCoverFile(dir, "pl-2"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
