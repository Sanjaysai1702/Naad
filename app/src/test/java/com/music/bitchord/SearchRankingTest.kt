package com.music.bitchord

import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.searchFallback
import com.music.bitchord.ui.boundedSearch
import com.music.bitchord.ui.rankLibrarySongs
import com.music.bitchord.ui.rankSearchRows
import com.music.bitchord.ui.supplementSongMatches
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchRankingTest {
    @Test fun newestEditCancelsSlowLookup() = runTest {
        val shown = mutableListOf<String>()
        kotlinx.coroutines.flow.flow { emit("old"); delay(10); emit("new") }.collectLatest { query ->
            val result = boundedSearch { if (query == "old") delay(5000); Result.success(query) }
            shown.add(result.getOrThrow())
        }
        assertEquals(listOf("new"), shown)
    }
    @Test fun providerFallbackRetainsOnlyMatchingLocalAndCachedRecordings() = runTest {
        val a = song("one", "Animal")
        val b = song("two", "Animal")
        val invalid = song("", "Animal")
        val local = listOf(a.song, b.song, song("c", "Unrelated").song)
        assertEquals(listOf(a,b), searchFallback("Animal", listOf(a, invalid), local))
        assertEquals(listOf(a,b), searchFallback("Animal", null, local))
        assertEquals(listOf(a), supplementSongMatches("another", listOf(a)) { error("broken") })
        assertEquals(emptyList<SearchResult>(), searchFallback("", listOf(a), local))
    }
    @Test fun boundedSearchStopsStaleAndMalformedLookups() = runTest {
        val slow = boundedSearch { delay(9000); Result.success("late") }
        assertEquals(true, slow.exceptionOrNull() is java.net.SocketTimeoutException)
        assertEquals(true, boundedSearch<String> { error("malformed") }.isFailure)
        assertEquals("new", boundedSearch { Result.success("new") }.getOrNull())
        val cancelled = runCatching { boundedSearch<String> { throw kotlinx.coroutines.CancellationException() } }
        assertEquals(true, cancelled.exceptionOrNull() is kotlinx.coroutines.CancellationException)
        assertEquals(emptyList<Song>(), rankLibrarySongs("", listOf(song("1", "One").song)))
    }
    @Test fun explicitLanguageBreaksTiesBeforeLocalHistory() {
        val tracks = listOf("Hindi", "Telugu", "English").map { song(it, "Animal", album = "Film ($it)") }
        val rows = listOf(song("hit", "Animals")) + tracks
        val plays = mapOf("hit" to 50000, "English" to 500)
        for (track in tracks) {
            val query = "Animal " + track.song.videoId
            assertEquals(track, rankSearchRows(query, rows).first())
            assertEquals(track, rankSearchRows(query, rows, plays).first())
            assertEquals(track.song, rankLibrarySongs(query, rows.map { it.song }).first())
        }
        assertEquals(tracks.first(), rankSearchRows("Animal", rows).first())
        assertEquals(tracks.last(), rankSearchRows("Animal", rows, plays).first())
    }
    @Test fun composerIsIndependentOfVocalist() {
        val instrumental = song("score", "Theme", "Orchestra").song.copy(composer = "A. R. Rahman")
        val singer = song("vocal", "Song", "AR Rahman").song
        val rows = listOf(singer, instrumental)
        for (name in listOf("A. R. Rahman", "AR Rahman", "AR Rehman")) {
            assertEquals(listOf(instrumental), rankLibrarySongs("music director $name", rows))
            assertEquals(listOf(instrumental), rankLibrarySongs("composer $name", rows))
            assertEquals(listOf(instrumental), rankLibrarySongs(name, listOf(instrumental)))
        }
    }
    @Test fun localActorCreditsMatchOnlyKnownFilms() {
        val shared = song("rrr", "Naatu Naatu", album = "RRR (Original Motion Picture Soundtrack)")
        val other = song("solo", "Chuttamalle", album = "Devara Part 1 (2024)")
        val wrong = song("wrong", "Theme", album = "RRR (1990)")
        val list = listOf(wrong, other, shared)
        val library = list.map { it.song }
        for (alias in listOf("Ram Charan", "Ramcharan")) {
            assertEquals(listOf(shared.song), rankLibrarySongs(alias, library))
            assertEquals(shared, rankSearchRows(alias, list).first())
        }
        for (alias in listOf("Jr. NTR", "NTR Jr")) {
            assertEquals(listOf(other.song, shared.song), rankLibrarySongs(alias, library))
        }
        assertEquals(emptyList<Song>(), rankLibrarySongs("Unknown Actor", library))
    }
    @Test fun regionalFilmAliasesAndRemakesUseMetadata() {
        fun album(id: String, name: String, date: String) =
            SearchResult.Browse(BrowseItem(id, name, date, null, BrowseType.ALBUM))
        val regional = album("regional", "బాహుబలి / Baahubali (Original Motion Picture Soundtrack)", "2015")
        val fan = song("fan", "Baahubali movie fan mix")
        for (query in listOf("Baahu Bali movie", "బాహుబలి soundtrack", "film Baahubali")) {
            assertEquals(regional, rankSearchRows(query, listOf(fan, regional)).first())
        }
        val old = album("old", "Don", "Soundtrack · 1978")
        val remake = album("new", "Don (Original Film Soundtrack)", "2006")
        assertEquals(remake, rankSearchRows("Don movie 2006", listOf(old, remake)).first())
        assertEquals(old, rankSearchRows("Don 1978 OST", listOf(remake, old)).first())
        val track = song("song", "Theme", "Composer", "Don (2006) Original Soundtrack").song
        assertEquals(listOf(track), rankLibrarySongs("Don 2006 film", listOf(track)))
    }

    @Test fun albumVersionsCannotDisplaceAnOriginalOrHideItFromSupplement() = runTest {
        val original = song("studio", "Cinnamon Girl", "Lana Del Rey", "Norman")
        for (kind in listOf("Cover", "Karaoke", "Live", "Slowed", "Remix", "Instrumental")) {
            val other = song("other", "Cinnamon Girl", "Lana Del Rey", "Cinnamon Girl ($kind)")
            val rows = listOf(other, original)
            for (q in listOf("Cinnamon Girl", "Cinnamon Girl Lana Del Rey")) {
                assertEquals(original, rankSearchRows(q, rows, mapOf("other" to 9999)).first())
                assertEquals(original.song, rankLibrarySongs(q, rows.map { it.song }).first())
                assertEquals(rows, supplementSongMatches(q, listOf(other)) { Result.success(listOf(original)) })
            }
            assertEquals(other, rankSearchRows("Cinnamon Girl $kind", rows).first())
        }
    }

    @Test fun repeatedVideoIsShownOnceWithoutMergingDistinctRecordings() {
        val studio = song("a", "Animal")
        val other = song("b", "Animal")
        assertEquals(listOf(studio, other), rankSearchRows("animal", listOf(studio, studio, other)))
    }

    @Test
    fun initialsWithDotsOrSpacesFindTheSameArtist() {
        val track = song("one", "Jai Ho", "A.R. Rahman").song
        for (q in listOf("ar rahman", "A R Rahman", "a.r. rahman")) {
            assertEquals(q, listOf(track), rankLibrarySongs(q, listOf(track)))
        }
    }

    @Test
    fun twoTyposInALongWordStillFindTheTrack() {
        val track = song("one", "Cinnamon Girl", "Lana Del Rey").song
        assertEquals(listOf(track), rankLibrarySongs("cinnmaom girl", listOf(track)))
        assertEquals(emptyList<Song>(), rankLibrarySongs("sai", listOf(song("two", "Sia").song)))
    }

    @Test
    fun partialTitleAndArtistWorkTogether() {
        val track = song("one", "Cinnamon Girl", "Lana Del Rey").song
        assertEquals(listOf(track), rankLibrarySongs("cinn gir lan", listOf(track)))
    }

    @Test
    fun shorterCompletionBeatsLongerPrefixInSameTier() {
        val near = song("one", "Animal")
        val far = song("two", "Animal Instinct")
        assertEquals(near, rankSearchRows("anim", listOf(far, near), mapOf("two" to 99)).first())
    }

    @Test
    fun artistCreditBeatsAlbumOnlyMatch() {
        val artist = song("one", "Song A", "Arijit Singh")
        val album = song("two", "Song B", "Other", "Arijit Singh")
        assertEquals(artist, rankSearchRows("arijit singh", listOf(album, artist)).first())
    }

    @Test
    fun artistIntentDoesNotPinADifferentSongAboveTheArtist() {
        val artist = SearchResult.Browse(BrowseItem("artist", "Arijit Singh", "", null, BrowseType.ARTIST))
        val track = song("one", "Chaleya", "Arijit Singh")
        assertEquals(listOf(artist, track), rankSearchRows("Arijit Singh", listOf(SearchResult.TopTrack(track.song), artist)))
    }

    @Test
    fun movieIntentRaisesTheMatchingSoundtrack() {
        val album = SearchResult.Browse(BrowseItem("album", "Animal", "Soundtrack", null, BrowseType.ALBUM))
        val track = song("one", "Animal Movie Fan Mix")
        assertEquals(album, rankSearchRows("animal movie", listOf(track, album)).first())
    }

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
    fun titleAndArtistCanBeTypedInEitherOrderWithOneTypoOrAPartialWord() {
        val wanted = song("one", "Cinnamon Girl", "Lana Del Rey")
        val other = song("two", "Cinnamon Girl", "Neil Young")
        for (query in listOf("Lana Del Rey Cinnamon Girl", "cinnamon girl lana", "lana cinnmaon girl", "lana del rey cinn")) {
            assertEquals(query, wanted, rankSearchRows(query, listOf(other, wanted), mapOf("two" to 500)).first())
        }
    }

    @Test
    fun explicitVersionsAreRespectedAndUnwantedVersionsDoNotWinOnPlayCount() {
        val original = song("one", "Snowman", "Sia")
        val karaoke = song("two", "Snowman", "Sia", "Karaoke Hits")
        val remix = song("three", "Snowman (Remix)", "Sia")
        val cover = song("four", "Snowman (Cover)", "Other")
        val rows = listOf(karaoke, remix, cover, original)
        val plays = mapOf("two" to 200, "three" to 100, "four" to 50)
        assertEquals(original, rankSearchRows("Snownman", rows, plays).first())
        assertEquals(original, rankSearchRows("Snowman", rows, plays).first())
        assertEquals(remix, rankSearchRows("Snowman remix", rows, plays).first())
        assertEquals(cover, rankSearchRows("snowman cover", rows, plays).first())
        assertEquals(karaoke, rankSearchRows("snowman karaoke", rows, plays).first())
    }

    @Test
    fun incidentalPodcastDoesNotDisplaceSongsButCanBeRequested() {
        val song = song("one", "Animals", "Maroon 5")
        val episode = SearchResult.Track(Song("two", "Animal rescue podcast", "Interview", null, isPodcast = true))
        val rows = listOf(episode, song)
        assertEquals(song, rankSearchRows("Animal", rows, mapOf("two" to 700)).first())
        assertEquals(episode, rankSearchRows("Animal podcast", rows).first())
    }

    @Test
    fun typedAccentsPunctuationAndIndicVowelsKeepTheCorrectRecording() {
        val wanted = song("one", "Don’t Stop", "Beyoncé")
        val other = song("two", "Dont Stop")
        assertEquals(wanted, rankSearchRows("beyonce dont stop", listOf(other, wanted)).first())
        val hindi = song("three", "दिल")
        assertEquals(hindi, rankSearchRows("दिल", listOf(song("four", "दल"), hindi)).first())
        val telugu = song("five", "పాట")
        assertEquals(telugu, rankSearchRows("పాట", listOf(song("six", "పిట"), telugu)).first())
    }

    @Test
    fun deviceSearchIncludesGuestCreditsAndAlbumWithoutUnrelatedRows() {
        val wanted = song("one", "Snowman", "Sia", "Everyday Is Christmas").song.copy(
            artists = listOf(ArtistRef("Guest Singer")),
        )
        val songs = listOf(song("two", "Unrelated").song, wanted)
        for (query in listOf("guest singer snowman", "snownman sia", "everyday is christmas")) {
            assertEquals(listOf(wanted), rankLibrarySongs(query, songs))
        }
    }

    @Test
    fun missingSongCanReplacePromotedNearMatchWithoutDuplicatingRows() = runTest {
        val near = song("one", "Animals")
        val exact = song("two", "Animal")
        val album = SearchResult.Browse(BrowseItem("album", "Animal", "", null, BrowseType.ALBUM))
        val mixed = listOf(SearchResult.TopTrack(near.song), album)
        val supplemented = supplementSongMatches("animal", mixed) {
            Result.success(listOf(near, exact, exact, song("unrelated", "Elsewhere")))
        }
        val ranked = rankSearchRows("Animal", supplemented, mapOf("one" to 999))
        assertEquals(listOf(album, SearchResult.TopTrack(exact.song), near), ranked)
        assertEquals(listOf(album, exact, near), rankSearchRows("Animal", supplemented, showTopCard = false))
    }

    @Test
    fun strongOrShortQueriesSkipExtraRequestsAndFailedLookupsKeepTheMixedPage() = runTest {
        val rows = listOf(song("one", "Snowman", "Sia"))
        for (query in listOf("Sia Snowman", "Snowman", "S", "")) {
            assertEquals(rows, supplementSongMatches(query, rows) { error("Unexpected extra lookup") })
        }
        assertEquals(rows, supplementSongMatches("Animal", rows) { Result.failure(IllegalStateException()) })
        assertEquals(rows, supplementSongMatches("Animal", rows) {
            delay(10_000)
            Result.success(listOf(song("two", "Animal")))
        })
    }

    @Test
    fun localPlayCountBreaksExactTitleTies() {
        val first = song("one", "Animal")
        val second = song("two", "Animal")
        assertEquals(second, rankSearchRows("Animal", listOf(first, second), mapOf("two" to 7)).first())
    }
}
