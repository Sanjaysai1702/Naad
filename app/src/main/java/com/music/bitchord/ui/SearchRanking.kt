package com.music.bitchord.ui

import com.music.bitchord.data.model.SearchResult
import java.util.Locale

internal fun rankSearchRows(query: String, rows: List<SearchResult>, plays: Map<String, Int> = emptyMap()): List<SearchResult> {
    fun normalize(value: String) = value.lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    val term = normalize(query)
    if (term.isEmpty()) return rows

    fun oneEdit(left: String, right: String): Boolean {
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

    fun relevance(row: SearchResult): Int {
        val song = when (row) {
            is SearchResult.TopTrack -> row.song
            is SearchResult.Track -> row.song
            is SearchResult.Browse -> null
        }
        val title = normalize(song?.title ?: (row as SearchResult.Browse).item.title)
        val metadata = normalize(
            if (row is SearchResult.Browse) row.item.subtitle
            else listOfNotNull(song?.title, song?.artist, song?.albumName)
                .plus(song?.artists.orEmpty().map { it.name }).joinToString(" "),
        )
        return when {
            title == term -> 5
            title.startsWith("$term ") -> 4
            title.startsWith(term) -> 3
            term.length in 4..64 && oneEdit(term, title) -> 2
            term in metadata -> 1
            else -> 0
        }
    }
    fun playCount(row: SearchResult): Int = when (row) {
        is SearchResult.TopTrack -> plays[row.song.videoId] ?: 0
        is SearchResult.Track -> plays[row.song.videoId] ?: 0
        is SearchResult.Browse -> 0
    }

    val ranked = rows.sortedWith(compareByDescending<SearchResult>(::relevance).thenByDescending(::playCount))
    if (ranked.none { it is SearchResult.TopTrack }) return ranked
    val top = ranked.firstOrNull { it is SearchResult.Track || it is SearchResult.TopTrack }
    return ranked.map { row ->
        when {
            row === top && row is SearchResult.Track -> SearchResult.TopTrack(row.song)
            row !== top && row is SearchResult.TopTrack -> SearchResult.Track(row.song)
            else -> row
        }
    }
}
