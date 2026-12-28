package com.music.bitchord.ui

import com.music.bitchord.data.matchesSearch
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.ui.screens.languageTag
import com.music.bitchord.ui.screens.musicLanguageTag
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.withTimeoutOrNull

private val separators = Regex("""[^\p{L}\p{M}\p{N}]+""")
private val initials = Regex("""\b[a-z](?: [a-z]){1,3}\b""")
private val alternateCredits = setOf("karaoke", "tribute", "covers", "instrumental")
private val alternateTakes = setOf(
    "karaoke", "cover", "covers", "tribute", "instrumental", "remix", "remixes", "slowed", "sped", "nightcore", "acoustic", "live",
)

// Keep vowel marks in Indian scripts. Fold Latin accents only for local comparisons.
private fun normalize(value: String): String {
    val text = Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
    val clean = TrackMatcher.foldLatin(text).replace("’", "").replace("'", "")
        .replace(separators, " ").trim()
    return initials.replace(clean) { it.value.replace(" ", "") }
}

// Use only names, transliterations and release dates supplied by the catalogue.
private val filmMarker = Regex("""\b(?:original (?:motion picture |film )?soundtrack|soundtrack|ost|movie|film)\b""")
private val releaseYear = Regex("""\b(?:19|20)\d{2}\b""")
private val aliasBoundary = Regex("""\s+(?:aka|a k a|[-–—])\s+|[()/|]""", RegexOption.IGNORE_CASE)

private class FilmQuery(query: String) {
    private val year = releaseYear.find(query)?.value
    private fun key(name: String) = filmMarker.replace(releaseYear.replace(name, ""), "")
        .filterNot { it.isWhitespace() }
    private val wanted = key(query)

    fun matches(raw: String, credit: String = ""): Boolean {
        if (wanted.isEmpty()) return false
        val date = releaseYear.find(raw)?.value ?: releaseYear.find(credit)?.value
        if (year != null && date != year) return false
        return key(normalize(raw)) == wanted ||
            aliasBoundary.split(raw).any { key(normalize(it)) == wanted }
    }
}

private enum class Match {
    INCIDENTAL_PODCAST, NONE, SUBSTRING, ALTERNATE, TWO_EDITS, TYPO, WORDS, PREFIX, PHRASE,
    ALBUM, CREDIT, TITLE_AND_CREDIT, TITLE, ENTITY,
}

// Local cast credits. Netflix title IDs 81476453 (RRR) and 81728598 (Devara).
// Match whole album names only. A mention in a track title isn't a cast credit.
private val castFilms = mapOf(
    "ram charan" to setOf("rrr"),
    "ramcharan" to setOf("rrr"),
    "alia bhatt" to setOf("rrr"),
    "ajay devgn" to setOf("rrr"),
    "janhvi kapoor" to setOf("devara", "devara part 1"),
    "saif ali khan" to setOf("devara", "devara part 1"),
    "jr ntr" to setOf("rrr", "devara", "devara part 1"),
    "ntr jr" to setOf("rrr", "devara", "devara part 1"),
)

private class SearchTerms(query: String) {

    private fun castMatch(album: String?): Boolean {
        if (films == null || album == null) return false
        val name = filmMarker.replace(album, "").trim()
        val year = releaseYear.find(name)?.value
        val film = releaseYear.replace(name, "").trim()
        return film in films && (year == null || year == if (film == "rrr") "2022" else "2024")
    }
    private val rawQuery = normalize(query)
    private val language = languageTag.find(rawQuery)?.value?.takeIf {
        rawQuery.endsWith(" $it")
    }
    val text = language?.let { rawQuery.removeSuffix(" $it") } ?: rawQuery
    fun preferred(song: Song?): Boolean = language != null && song != null &&
        musicLanguageTag(song)?.equals(language, ignoreCase = true) == true
    private val films = castFilms[text]
    private val words = text.split(' ')
    private val requestedVersions = words.mapTo(mutableSetOf()) { versionLabel(it) }
    private fun versionLabel(word: String) = when (word) {
        "remixes" -> "remix"
        "covers" -> "cover"
        else -> word
    }

    private fun unwantedVersion(value: String, labels: Set<String>) =
        value.splitToSequence(' ').any { it in labels && versionLabel(it) !in requestedVersions }

    private val movie = if (filmMarker.containsMatchIn(text)) FilmQuery(text) else null
    private val wantsPodcast = words.any { it == "podcast" || it == "podcasts" || it == "episode" }

    fun match(row: SearchResult): Match = when (row) {
        is SearchResult.TopTrack -> match(row.song)
        is SearchResult.Track -> match(row.song)
        is SearchResult.Browse -> {
            val title = normalize(row.item.title)
            when {
                row.item.type == BrowseType.ALBUM && castMatch(title) -> Match.ALBUM
                row.item.type == BrowseType.ARTIST && title == text -> Match.ENTITY
                row.item.type == BrowseType.ALBUM && movie?.matches(row.item.title, row.item.subtitle) == true -> Match.ENTITY
                else -> match(title, listOf(normalize(row.item.subtitle)))
            }
        }
    }

    fun completion(match: Match, title: String): Int =
        if (match == Match.PREFIX || match == Match.PHRASE) normalize(title).length - text.length else 0

    private val roleName = text.removePrefix("music director ").removePrefix("composer ")
    private val composerOnly = roleName != text

    private fun composerName(name: String) = when (name) {
        "ar rehman", "a r rehman", "allah rakha rahman" -> "ar rahman"
        else -> name
    }

    fun match(song: Song): Match {
        val composerMatch = song.composer?.split(';', ',', '&')?.any {
            composerName(normalize(it)) == composerName(roleName)
        } == true
        if (composerOnly) return if (composerMatch) Match.CREDIT else Match.NONE
        val title = normalize(song.title)
        val album = song.albumName?.let(::normalize)
        val credits = buildList {
            add(normalize(song.artist))
            song.artists.forEach { add(normalize(it.name)) }
            album?.let { add(it) }
        }
        val field = if (title == rawQuery) Match.TITLE else match(title, credits)
        val match = when {
            composerMatch && field < Match.CREDIT -> Match.CREDIT
            field < Match.ALBUM && castMatch(album) -> Match.ALBUM
            field < Match.ALBUM && movie?.matches(song.albumName.orEmpty()) == true -> Match.ALBUM
            field == Match.CREDIT && album == text && credits.indexOf(text) == credits.lastIndex -> Match.ALBUM
            else -> field
        }
        if (song.isPodcast && !wantsPodcast && match != Match.TITLE && match != Match.TITLE_AND_CREDIT) {
            return if (match == Match.NONE) Match.NONE else Match.INCIDENTAL_PODCAST
        }
        if (match <= Match.ALTERNATE) return match

        // Some karaoke albums and cover artists list the exact studio title.
        // Never penalize a version the listener explicitly asked for.
        val alternate = unwantedVersion(title, alternateTakes) ||
            (album != null && unwantedVersion(album, alternateTakes)) ||
            credits.any { unwantedVersion(it, alternateCredits) }
        return if (alternate) Match.ALTERNATE else match
    }

    private fun match(title: String, credits: List<String>): Match {
        if (text == title) return Match.TITLE
        if (credits.any { text == "$title $it" || text == "$it $title" }) return Match.TITLE_AND_CREDIT
        if (text in credits) return Match.CREDIT
        if (title.startsWith("$text ")) return Match.PHRASE
        if (title.startsWith(text)) return Match.PREFIX
        val partial = text in title || credits.any { text in it }
        if (words.size > 12 || text.length > 128) return if (partial) Match.SUBSTRING else Match.NONE

        // Bound the total error budget. Short names like Sia must stay distinct.
        val fields = title.split(' ') + credits.flatMap { it.split(' ') }
        var edits = 0
        for ((index, word) in words.withIndex()) {
            if (word in fields) continue
            if ((index == words.lastIndex || word.length >= 3) && fields.any { it.startsWith(word) }) continue
            if (edits == 0 && word.length in 4..64 && fields.any { oneEdit(word, it) }) {
                edits = 1
            } else if (edits == 0 && word.length in 8..64 && fields.any { twoEdits(word, it) }) {
                edits = 2
            } else {
                return if (partial) Match.SUBSTRING else Match.NONE
            }
        }
        return when (edits) {
            1 -> Match.TYPO
            2 -> Match.TWO_EDITS
            else -> Match.WORDS
        }
    }
}

// Spend one edit at the first difference, then reuse the linear single-edit check.
private fun twoEdits(a: String, b: String): Boolean {
    if (kotlin.math.abs(a.length - b.length) > 2) return false
    var i = 0
    while (i < minOf(a.length, b.length) && a[i] == b[i]) i++
    if (i == minOf(a.length, b.length)) return true
    return oneEdit(a.substring(i + 1), b.substring(i + 1)) ||
        oneEdit(a.substring(i), b.substring(i + 1)) ||
        oneEdit(a.substring(i + 1), b.substring(i)) ||
        (i + 1 < minOf(a.length, b.length) && a[i] == b[i + 1] && a[i + 1] == b[i] &&
            oneEdit(a.substring(i + 2), b.substring(i + 2)))
}

private fun oneEdit(left: String, right: String): Boolean {
    if (kotlin.math.abs(left.length - right.length) > 1) return false
    val short = if (left.length <= right.length) left else right
    val long = if (left.length <= right.length) right else left
    if (left.length == right.length) {
        val first = left.indices.firstOrNull { left[it] != right[it] }
        if (first != null && first + 1 < left.length &&
            left[first] == right[first + 1] && left[first + 1] == right[first] &&
            left.substring(first + 2) == right.substring(first + 2)
        ) return true
    }
    var i = 0
    var j = 0
    var edits = 0
    while (i < short.length && j < long.length) {
        if (short[i] == long[j]) {
            i++
            j++
        } else {
            if (++edits > 1) return false
            if (short.length == long.length) i++
            j++
        }
    }
    return edits + long.length - j <= 1
}

private val SearchResult.track: Song?
    get() = when (this) {
        is SearchResult.TopTrack -> song
        is SearchResult.Track -> song
        is SearchResult.Browse -> null
    }

/** The mixed page sometimes contains just a near match or a cover. Try Songs
 * once for the same submitted text, keeping the mixed page if it is slow. */
internal suspend fun supplementSongMatches(
    query: String,
    rows: List<SearchResult>,
    fetchSongs: suspend () -> Result<List<SearchResult>>,
): List<SearchResult> {
    val terms = SearchTerms(query)
    if (terms.text.length < 3) return rows
    // An album or playlist with the same name can still hide a missing song.
    val found = rows.any { row ->
        when (row) {
            is SearchResult.Browse -> terms.match(row) == Match.ENTITY
            else -> terms.match(row) >= Match.TITLE_AND_CREDIT
        }
    }
    if (found) return rows
    val songs = withTimeoutOrNull(1_200L) { boundedSearch(fetchSongs).getOrNull() } ?: return rows
    val seen = rows.mapNotNullTo(mutableSetOf()) { it.track?.videoId }
    val additions = songs.mapNotNull { row ->
        val song = row.track ?: return@mapNotNull null
        if (terms.match(song) >= Match.TWO_EDITS && seen.add(song.videoId)) SearchResult.Track(song) else null
    }
    return rows + additions
}

/** Device search includes partial file tags and keeps punctuation-only titles searchable. */
internal fun rankLibrarySongs(query: String, songs: List<Song>): List<Song> {
    val terms = SearchTerms(query)
    if (query.isBlank()) return emptyList()
    if (terms.text.isEmpty()) return songs.filter { it.matchesSearch(query) }
    return songs.mapNotNull { song ->
        val match = terms.match(song)
        if (match == Match.NONE) null else song to match
    }.sortedWith(compareByDescending<Pair<Song, Match>> { it.second }
        .thenByDescending { terms.preferred(it.first) }
        .thenBy { terms.completion(it.second, it.first.title) }).map { it.first }
}

private data class RankedRow(val row: SearchResult, val match: Match, val completion: Int, val preferred: Boolean, val plays: Int)

internal fun rankSearchRows(
    query: String,
    rows: List<SearchResult>,
    plays: Map<String, Int> = emptyMap(),
    showTopCard: Boolean = true,
): List<SearchResult> {
    val terms = SearchTerms(query)
    val ranked = if (terms.text.isEmpty()) rows else rows.map { row ->
        val match = terms.match(row)
        val count = if (match <= Match.NONE) 0 else row.track?.let { plays[it.videoId] } ?: 0
        val title = row.track?.title ?: (row as SearchResult.Browse).item.title
        RankedRow(row, match, terms.completion(match, title), terms.preferred(row.track), count)
    }.sortedWith(compareByDescending<RankedRow> { it.match }.thenByDescending { it.preferred }.thenBy { it.completion }.thenByDescending { it.plays })
        .map { it.row }

    val unique = distinctSearchRows(ranked)
    if (unique.none { it is SearchResult.TopTrack }) return unique
    val entityFirst = unique.firstOrNull()?.let { it is SearchResult.Browse && terms.match(it) == Match.ENTITY } == true
    val top = if (showTopCard && !entityFirst) unique.firstOrNull { it.track != null } else null
    return unique.map { row ->
        when {
            row === top && row is SearchResult.Track -> SearchResult.TopTrack(row.song)
            row !== top && row is SearchResult.TopTrack -> SearchResult.Track(row.song)
            else -> row
        }
    }
}

/** Keep parent cancellation intact when a newer query supersedes the old one. */
internal suspend fun <T> boundedSearch(fetch: suspend () -> Result<T>): Result<T> = try {
    withTimeoutOrNull(8_000L) { fetch() }
        ?: Result.failure(java.net.SocketTimeoutException("Search timed out"))
} catch (cancelled: kotlinx.coroutines.CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    Result.failure(failure)
}

internal fun distinctSearchRows(rows: List<SearchResult>): List<SearchResult> {
    val tracks = hashSetOf<String>()
    val entities = hashSetOf<String>()
    return rows.filter { row ->
        when (row) {
            is SearchResult.Browse -> row.item.browseId.isNotBlank() && entities.add(row.item.browseId)
            else -> row.track?.let { it.videoId.isNotBlank() && it.title.isNotBlank() && tracks.add(it.videoId) } == true
        }
    }
}

internal fun searchFallback(query: String, cached: List<SearchResult>?, local: List<Song>): List<SearchResult> =
    if (query.isBlank()) emptyList() else distinctSearchRows(
        cached.orEmpty() + rankLibrarySongs(query, local).map { SearchResult.Track(it) }
    )
