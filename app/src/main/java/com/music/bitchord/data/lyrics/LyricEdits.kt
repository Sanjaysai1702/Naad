package com.music.bitchord.data.lyrics

import android.content.Context
import java.io.InputStream

internal object LyricEdits {
    const val LIMIT = 65536
    private val invalidSecond = Regex("""[<\[]\d{1,3}:[6-9]\d""")
    private val stamped = Regex("""\[(?:\d{1,3}:[0-5]\d(?:[.:]\d{1,3})?|[a-zA-Z]+:[^\]]*)].*""")
    private fun prefs(context: Context) = context.getSharedPreferences("naad_lyrics", Context.MODE_PRIVATE)
    fun read(context: Context, id: String): String? = prefs(context).getString(id, null)
    fun save(context: Context, id: String, text: String?) {
        require(id.isNotBlank() && (text == null || parse(text) != null))
        prefs(context).edit().putString(id, text).apply()
    }
    fun importText(input: InputStream): String {
        val bytes = ByteArray(LIMIT + 1)
        var n = 0
        while (n < bytes.size) {
            val read = input.read(bytes, n, bytes.size - n)
            if (read < 0) break
            require(read > 0)
            n += read
        }
        require(n <= LIMIT)
        return bytes.decodeToString(0, n, throwOnInvalidSequence = true).removePrefix("\uFEFF")
    }

    fun parse(raw: String): List<LyricLine>? {
        if (raw.isBlank() || raw.length > LIMIT || raw.toByteArray().size > LIMIT || '\u0000' in raw) return null
        if (raw.lineSequence().any { it.length > 2048 }) return null
        if (invalidSecond.containsMatchIn(raw) || raw.lineSequence().any {
            it.trimStart().startsWith("[") && it.contains(':' ) && !it.trimStart().matches(stamped)
        }) return null
        val enhanced = EnhancedLrc.parse(raw)
        if (enhanced.isNotEmpty()) return enhanced
        return EmbeddedLyrics.linesOf(EnhancedLrc.decodeEntities(raw))

    }
}
