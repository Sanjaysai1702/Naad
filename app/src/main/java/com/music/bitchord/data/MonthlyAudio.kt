package com.music.bitchord.data

import android.content.Context
import android.content.SharedPreferences
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Approximate audio payload only. No song, address, network or device identifiers. */
object MonthlyAudio {
    data class Usage(val month: YearMonth, val streamed: Long, val downloaded: Long)
    private val stream = AtomicLong()
    private val downloads = AtomicLong()
    private val _usage = MutableStateFlow(Usage(YearMonth.now(), 0, 0))
    val usage = _usage.asStateFlow()
    private lateinit var prefs: SharedPreferences
    private val io = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val pending = java.util.concurrent.atomic.AtomicBoolean()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("naad_audio_totals", Context.MODE_PRIVATE)
        val month = YearMonth.now()
        if (prefs.getString("month", "") == month.toString()) {
            _usage.value = Usage(month, prefs.getLong("stream", 0), prefs.getLong("downloads", 0))
        }
    }

    private fun record(counter: AtomicLong, bytes: Long) {
        if (bytes <= 0) return
        counter.addAndGet(bytes)
        if (pending.compareAndSet(false, true)) io.launch {
            delay(10_000)
            pending.set(false)
            flush()
        }
    }

    fun streamed(bytes: Int) = record(stream, bytes.toLong())
    fun downloaded(bytes: Long) = record(downloads, bytes)

    @Synchronized
    fun flush() {
        if (!::prefs.isInitialized) return
        val now = YearMonth.now()
        val old = _usage.value.takeIf { it.month == now } ?: Usage(now, 0, 0)
        val update = Usage(now, old.streamed + stream.getAndSet(0), old.downloaded + downloads.getAndSet(0))
        if (_usage.value == update) return
        _usage.value = update
        prefs.edit().putString("month", now.toString()).putLong("stream", update.streamed)
            .putLong("downloads", update.downloaded).apply()
    }
}
