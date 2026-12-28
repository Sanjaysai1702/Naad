package com.music.bitchord

import com.music.bitchord.data.model.*
import com.music.bitchord.ui.*
import org.junit.Assert.*
import org.junit.Test

class HomeMixTest {
    @Test fun likesFollowAccountAndLayoutAcrossReloads() {
        val a = Song("12345678901", "First", "Artist", null)
        val b = a.copy(videoId = "22345678902", title = "Second")
        val quick = HomeShelf("Recents", listOf(item("replay")))
        fun show(signedIn: Boolean, liked: List<Song>, status: LikeStatus) =
            withHomeLikes(listOf(quick), signedIn, liked, listOf(b), mapOf(a.videoId to status), null)
        val first = show(true, listOf(a), LikeStatus.LIKE)
        assertEquals("First", first.first().items.single().title)
        assertEquals(first, show(true, listOf(a), LikeStatus.LIKE))
        assertEquals(listOf(quick), show(true, listOf(a), LikeStatus.INDIFFERENT))
        assertEquals("Second", show(false, listOf(a), LikeStatus.LIKE).first().items.single().title)
        assertEquals("Second", show(true, listOf(b), LikeStatus.INDIFFERENT).first().items.single().title)
        assertEquals(quick, first.last())
        val layoutRows = first.map { HomeSectionPref(HomeLayout.keyForShelf(it.title), it.title) }
        val saved = HomeLayout(layoutRows.reversed())
        val json = kotlinx.serialization.json.Json
        val restored = json.decodeFromString(HomeLayout.serializer(), json.encodeToString(HomeLayout.serializer(), saved))
        assertEquals(layoutRows.reversed(), restored.arrange(layoutRows))
        assertEquals(listOf(layoutRows.last()), HomeLayout(listOf(layoutRows.first().copy(visible = false))).arrange(layoutRows))
    }
    @Test fun discoveryKeepsUnheardDistinctArtistsStable() {
        val artist = ShelfItem("New artist", "Artist", null, null, "UC123")
        val pool = listOf(artist, artist, artist.copy(browseId = "UC456", title = "Known"),
            item("known"), item("new"), item("new"), item("same artist"), item("different").copy(subtitle = "Other"))
        fun load() = discoveryShelves(pool, setOf("known"), setOf("UC456"))
        assertEquals(load(), load())
        assertEquals(listOf("new","different"), load().first().items.map { it.videoId })
        assertEquals(listOf(artist), load().last().items)
        assertTrue(discoveryShelves(emptyList(), emptySet(), emptySet()).isEmpty())
        assertEquals(1, discoveryShelves(listOf(item("only")), emptySet(), emptySet()).single().items.size)
    }
    @Test fun rediscoverRequiresOldRepeatListens() {
        val now = 40L * 86400000L
        val old = com.music.bitchord.data.stats.RankedSong(Song("12345678901", "Old", "Artist", null), 80000, 2, now - 30L * 86400000L)
        assertNull(rediscover(emptyList(), now, emptySet()))
        assertNull(rediscover(listOf(old.copy(lastPlayedMs = now), old.copy(lastPlayedMs = 0), old.copy(plays = 1)), now, emptySet()))
        assertNull(rediscover(listOf(old), now, setOf(old.song.videoId)))
        assertEquals("Old", rediscover(listOf(old, old), now, emptySet())!!.items.single().title)
    }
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
