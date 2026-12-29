package com.music.bitchord.data.stats

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap


/** Sample only active playback. Pauses break the clock without resetting a play. */
object ListeningRecorder {

    private val intervals = PlayIntervals()
    private var sampled: Song? = null
    private var samplesSinceFlush = 0

    fun onSample(song: Song, durationMs: Long) = sample(song, durationMs) {
        android.os.SystemClock.elapsedRealtime()
    }

    @Synchronized
    internal fun sample(song: Song, durationMs: Long, clock: () -> Long) {
        // Enrichment can start a network request, so a guard in record() alone is too late.
        if (!ListeningStats.personalizationEnabled.value) return
        sampled = song
        val length = durationMs.takeIf { it > 0 } ?: song.durationMillis()
        val sample = intervals.tick(song.videoId, clock(), length)
        if (sample.ms == 0L) return
        ListeningStats.record(enriched(song), sample.ms, sample.play, sample.completed)
        if (++samplesSinceFlush >= FLUSH_EVERY) {
            samplesSinceFlush = 0
            ListeningStats.flush()
        }
    }

    @Synchronized
    internal fun stopPersonalization() {
        intervals.finish(manual = false)
        sampled = null
        samplesSinceFlush = 0
        scope.coroutineContext.cancelChildren()
        asked.clear()
        extras.clear()
    }

    @Synchronized
    fun pause() {
        if (intervals.active) sampled?.let { onSample(it, 0) }
        intervals.pause()
        ListeningStats.flush()
    }

    @Synchronized
    fun interruption() = intervals.interrupt()

    @Synchronized
    fun onStopped(manual: Boolean = false) {
        if (intervals.active) sampled?.let { onSample(it, 0) }
        val song = sampled
        if (intervals.finish(manual) && song != null) ListeningStats.record(song, 0, false, skipped = true)
        sampled = null
        samplesSinceFlush = 0
        ListeningStats.flush()
    }

    // ── Filling in what the queue didn't carry ──────────────────────────────

    /**
     * What a lookup found out about a track, by video id.
     *
     * ## Why a lookup is needed at all
     *
     * Most tracks reach the player without an album. A row off the home feed,
     * a search hit, an AutoPlay suggestion — none of them state one, because
     * nothing on those surfaces draws one. That is invisible everywhere else in
     * the app and fatal here: an album chart counted off what the queue carries
     * is empty for almost everybody, and the artist rows have no page to open.
     *
     * The player already asks this same question, but only while its screen is
     * up (see MainActivity's `links`), so listening with the phone in a pocket —
     * which is most listening — would be exactly the listening that went
     * uncredited.
     *
     * One request per track, kept for the life of the process, and the answer is
     * cached a second time by the repository itself.
     */
    private val extras = ConcurrentHashMap<String, Song>()

    /** Ids already sent for, so a track on repeat is asked about once. */
    private val asked = ConcurrentHashMap.newKeySet<String>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * [song] with whatever the lookup has found so far.
     *
     * Returns the song unchanged while the request is in flight rather than
     * holding the sample back: a few seconds filed without an album is a few
     * seconds missing from the album chart, and blocking the sampler on a
     * network call would be a few seconds missing from everything.
     */
    private fun enriched(song: Song): Song {
        extras[song.videoId]?.let { extra ->
            return song.copy(
                artistId = song.artistId ?: extra.artistId,
                albumId = song.albumId ?: extra.albumId,
                albumName = song.albumName ?: extra.albumName,
                // A queue rebuilt from storage can drop the flag; the track's
                // own watch entry states it again. An episode has no album,
                // so it always reaches this lookup.
                isPodcast = song.isPodcast || extra.isPodcast,
            )
        }
        if (song.albumName != null && song.artistId != null) return song
        // Only tracks YouTube can answer for. A file on the device and a
        // source-module track both carry ids this endpoint has never heard of,
        // and asking would be a failed request per play, forever.
        if (song.localUri != null || song.videoId.length != YOUTUBE_ID_LENGTH) return song
        if (asked.add(song.videoId)) {
            val revision = ListeningStats.personalizationRevision.value
            scope.launch {
                if (!ListeningStats.personalizationEnabled.value ||
                    revision != ListeningStats.personalizationRevision.value) return@launch
                val links = YtMusicRepository.trackLinks(song.videoId).getOrNull() ?: return@launch
                synchronized(this@ListeningRecorder) {
                    if (ListeningStats.personalizationEnabled.value &&
                        revision == ListeningStats.personalizationRevision.value) extras[song.videoId] = links
                }
            }
        }
        return song
    }

    /** Six ticks — about half a minute of listening between disk writes. */
    private const val FLUSH_EVERY = 6

    /** What a YouTube video id looks like, and nothing else this app plays does. */
    private const val YOUTUBE_ID_LENGTH = 11
}

internal class PlayIntervals {
    data class Sample(val ms: Long, val play: Boolean, val completed: Boolean)
    private var id: String? = null
    private var anchor: Long? = null
    private var heard = 0L
    private var length = 0L
    private var counted = false
    private var complete = false
    private var interrupted = false

    fun tick(key: String, now: Long, duration: Long): Sample {
        if (id != key) { finish(false); id = key }
        if (duration > 0) length = duration
        val step = anchor?.let { now - it }?.takeIf { it in 1L..8000L } ?: 0L
        anchor = now
        heard += step
        val threshold = if (length > 0) (length / 2).coerceIn(minOf(length * 9 / 10, 30000L), 240000L) else 30000L
        val play = !counted && step > 0 && heard >= threshold
        val done = !complete && length > 0 && step > 0 && heard >= length * 9 / 10
        counted = counted || play
        complete = complete || done
        return Sample(step, play, done)
    }

    val active get() = anchor != null
    fun pause() { anchor = null }
    fun interrupt() { pause(); interrupted = true }
    fun finish(manual: Boolean): Boolean {
        val skip = manual && !interrupted && !counted && !complete &&
            heard in 1L until (if (length > 0) minOf(30000L, length / 2) else 30000L)
        id = null
        anchor = null
        heard = 0
        length = 0
        counted = false
        complete = false
        interrupted = false
        return skip
    }
}
