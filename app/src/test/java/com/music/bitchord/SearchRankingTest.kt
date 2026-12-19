package com.music.bitchord

import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.rankSearchRows
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchRankingTest {
    private fun song(id: String, title: String, artist: String = "", album: String? = null) =
        SearchResult.Track(Song(id, title, artist, null, albumName = album))

    @Test
    fun exactTitleBeatsPopularPrefixAndNearMatch() {
        val exact = song("one", "Animal")
        val prefix = song("two", "Animals")
        val typo = song("three", "Animl")
        assertEquals(listOf(exact, prefix, typo), rankSearchRows("Animal", listOf(typo, prefix, exact), mapOf("two" to 500)))
    }

    @Test
    fun typoArtistAndSoundtrackMetadataCanRaiseCandidates() {
        val match = song("one", "Animal", "Example Singer", "Example Movie")
        val other = song("two", "Unrelated")
        for (query in listOf("Aniaml", "Example Singer", "Example Movie")) {
            assertEquals(match, rankSearchRows(query, listOf(other, match)).first())
        }
    }

    @Test
    fun localPlayCountBreaksExactTitleTies() {
        val first = song("one", "Animal")
        val second = song("two", "Animal")
        assertEquals(second, rankSearchRows("Animal", listOf(first, second), mapOf("two" to 7)).first())
    }
}
