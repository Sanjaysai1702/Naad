package com.music.bitchord

import com.music.bitchord.data.lyrics.LyricAlignment
import com.music.bitchord.data.lyrics.LyricEdits
import org.junit.Assert.*
import org.junit.Test

class LyricEditsTest {
    @Test fun boundedImportAndEditing() {
        val raw = LyricEdits.importText("\uFEFF[00:02.00]A &amp; B &apos;C&apos; &#x27;D&#x27;".byteInputStream())
        assertEquals("A & B 'C' 'D'", LyricEdits.parse(raw)!!.first { !it.isGap }.text)
        assertEquals("Edited", LyricEdits.parse("Edited")!!.single().text)
        assertEquals("Plain & text", LyricEdits.parse("Plain &amp; text")!!.single().text)
        val duet = LyricEdits.parse("[00:01.00]v1: Hello\n[00:03.00]v2: World")!!.filterNot { it.isGap }
        assertEquals(listOf("Hello", "World"), duet.map { it.text })
        assertEquals(listOf(LyricAlignment.Start, LyricAlignment.End), duet.map { it.alignment })
        val indic = LyricEdits.parse("[00:01.00]నాదం &amp; संगीत")!!.first { !it.isGap }.text
        assertEquals("నాదం & संगीत", indic)
        assertNull(LyricEdits.parse("[00:88.00]bad"))
        assertNull(LyricEdits.parse("[00:01.00]<00:70.00>bad"))
        assertNull(LyricEdits.parse(""))
        assertNull(LyricEdits.parse("   "))
        assertTrue(runCatching { LyricEdits.importText(ByteArray(65537).inputStream()) }.isFailure)
    }
}
