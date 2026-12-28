package com.music.bitchord.ui.components

private val hiddenNote = Regex("""https?://|www\.|discord|github|bitchord|chordwave|sha256|^\x60""", RegexOption.IGNORE_CASE)
private val bullet = Regex("""^(?:[-*•]|\d+[.)])\s+""")

internal fun compactUpdateNotes(body: String?): String {
    val lines = body.orEmpty().lineSequence().take(100).map { it.trim() }
        .filter { it.isNotBlank() && !it.startsWith('#') && !hiddenNote.containsMatchIn(it) }
        .toList()
    val changes = lines.filter { bullet.containsMatchIn(it) }.ifEmpty { lines.take(2) }
    return changes.asSequence().map { it.replaceFirst(bullet, "").replace("**", "").trim() }
        .filter { it.isNotEmpty() }.distinct().take(5).joinToString("\n") {
            val short = if (it.codePointCount(0, it.length) <= 86) it
                else it.substring(0, it.offsetByCodePoints(0, 85)).substringBeforeLast(' ') + "…"
            "• $short"
        }
}
