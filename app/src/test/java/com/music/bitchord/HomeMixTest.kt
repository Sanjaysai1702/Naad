package com.music.bitchord

import com.music.bitchord.data.model.*
import com.music.bitchord.ui.*
import org.junit.Assert.*
import org.junit.Test

class HomeMixTest {
    private fun item(id: String) = ShelfItem(id, "Artist", null, id, null)
    @Test fun seedMustBePlayedAndRecent() {
        val seed = Song("a", "Actual song", "Artist", null)
        val recents = listOf(item("a"))
        val candidates = listOf(item("a"), item("b"), item("b"), item("c"))
        assertNull(becauseShelf(recents, emptyList(), candidates, emptySet()))
        val row = becauseShelf(recents, listOf(seed), candidates, setOf("c"))!!
        assertEquals(seed.title, row.subtitle)
        assertEquals(listOf(item("b")), row.items)
        val cleared = withoutReason(listOf(HomeShelf("Recents", recents), row), "a")
        assertTrue(cleared.isEmpty())
        assertNull(becauseShelf(emptyList(), listOf(seed), candidates, emptySet()))
    }
}
