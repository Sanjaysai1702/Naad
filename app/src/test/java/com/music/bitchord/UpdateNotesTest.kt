package com.music.bitchord

import com.music.bitchord.ui.components.compactUpdateNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateNotesTest {
    @Test fun onlyUserFacingChanges() {
        val text = "# Build\nGitHub Actions\n- **Better search**\n- Better search\n- https://discord.gg/example\n2. New player"
        assertEquals("• Better search\n• New player", compactUpdateNotes(text))
    }

    @Test fun plainNotesAndLengthLimits() {
        assertEquals("• Fixed playback", compactUpdateNotes("Fixed playback"))
        assertTrue(compactUpdateNotes(null).isEmpty())
        val lines = compactUpdateNotes((1..8).joinToString("\n") { "- $it" + "a".repeat(98) }).lines()
        assertEquals(5, lines.size)
        assertTrue(lines.all { it.length <= 88 })
    }
}
