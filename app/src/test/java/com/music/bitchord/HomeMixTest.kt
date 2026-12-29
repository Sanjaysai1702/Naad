package com.music.bitchord

import com.music.bitchord.data.model.*
import com.music.bitchord.ui.*
import org.junit.Assert.*
import org.junit.Test

class HomeMixTest {
    @Test fun separateProfilesResetAndArtistRotation() {
        val songs = listOf("a","b").map {
            com.music.bitchord.data.stats.RankedSong(Song(it,it,it,null),999999,200)
        }
        fun profile(id: String) = com.music.bitchord.data.stats.profileSongs(songs,mapOf(id to longArrayOf(50000,1,2000,0,1)))
        assertEquals("a",profile("a").single().song.videoId)
        assertEquals("b",profile("b").single().song.videoId)
        assertEquals(1,profile("b").single().plays)
        assertTrue(com.music.bitchord.data.stats.profileSongs(songs,emptyMap()).isEmpty())
        val mixed = spreadArtists(listOf(item("a"),item("b"),item("c").copy(subtitle="Other")))
        assertEquals(listOf("a","c","b"), mixed.map { it.videoId })
    }
    @Test fun dayPartsRequireHistoryAndUseCurrentTimezone() {
        val rows = (0..9).map { i ->
            com.music.bitchord.data.stats.RankedSong(Song("id$i","title","artist",null),60000,2,
                (if(i<5) 7L else 19L)*3600000L)
        }
        val utc = java.time.ZoneOffset.UTC
        val morning = 32L*3600000
        assertTrue(timeOfDayMatches(rows.take(9), morning, utc).isEmpty())
        assertEquals(rows.take(5).map { it.song.videoId }.toSet(), timeOfDayMatches(rows, morning, utc))
        assertEquals(rows.drop(5).map { it.song.videoId }.toSet(), timeOfDayMatches(rows, morning+12*3600000, utc))
        assertTrue(timeOfDayMatches(rows, morning, java.time.ZoneOffset.ofHours(4)).isEmpty())
    }
    @Test fun timeLikesAndCapsAffectHomeOnly() {
        val a = com.music.bitchord.data.stats.RankedSong(Song("a","Animal","Artist",null), 30000, 2)
        val b = a.copy(song = a.song.copy(videoId="b", title="Animals"), ms=240000)
        fun ranked(likes: Map<String, LikeStatus>) = tasteOrder(listOf(a,b), likes, 1000, emptySet()) { emptyList() }
        assertEquals(b, ranked(emptyMap()).first())
        assertEquals(a, ranked(mapOf("a" to LikeStatus.LIKE)).first())
        val max = a.copy(plays=10)
        assertEquals(max, tasteOrder(listOf(max,b.copy(plays=10000, ms=a.ms)), emptyMap(), 1000, emptySet()) { emptyList() }.first())
        assertEquals(a.song, rankLibrarySongs("Animal", listOf(b.song,a.song)).first())
    }
    @Test fun stablePeriodsAndDistinctReleaseRows() {
        val tracks = (0..30).map { item("track$it") }
        val radar = releasePicks(listOf(tracks[0], tracks[0], tracks[1]), setOf("track1"))
        assertEquals(listOf(tracks.first()), radar)
        assertTrue(releasePicks(emptyList(), emptySet()).isEmpty())
        fun picks(day: Long, pool: List<ShelfItem> = tracks) = periodPicks(pool, setOf("track0"), day)
        assertEquals(picks(1), picks(1, tracks.reversed()))
        assertNotEquals(picks(1), picks(2))
        fun week(day: Long) = picks(Math.floorDiv(day + 3, 7))
        assertEquals(week(4), week(10))
        assertNotEquals(week(10), week(11))
        assertFalse(week(4).contains(tracks[0]))
        assertEquals(listOf(tracks[1]), picks(1, tracks.take(2)))
    }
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
        assertNotEquals(load(), discoveryShelves(pool, setOf("known"), setOf("UC456"), 1))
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
