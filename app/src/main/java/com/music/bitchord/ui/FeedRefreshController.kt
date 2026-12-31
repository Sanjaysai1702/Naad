package com.music.bitchord.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared production refresh coordinator for Home, Library, and Charts.
 *
 * Guarantees per-`(feed, accountId)` in-flight coalescing, cache-freshness suppression,
 * Battery Saver / metered-network deferral for automatic work, offline suppression,
 * bounded retries, cancellation on account switch, and full bypass for manual refreshes.
 */
internal class FeedRefreshController(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val isOnline: () -> Boolean = { true },
    private val isPowerSaveMode: () -> Boolean = { false },
    private val isMetered: () -> Boolean = { false },
    private val maxRetries: Int = 2,
) {
    internal enum class Kind(val freshnessMs: Long) {
        HOME(3_600_000L),
        LIBRARY(300_000L),
        CHARTS(3_600_000L),
    }

    private data class Key(val kind: Kind, val accountId: String?)

    private data class State(
        var inFlight: Job? = null,
        var lastSuccessMs: Long = Long.MIN_VALUE,
        var failureCount: Int = 0,
        var retryAt: Long = 0,
    )

    private val states = ConcurrentHashMap<Key, State>()
    private val lock = Any()

    /**
     * Requests a refresh for [kind] and [accountId].
     *
     * @return the active [Job] when a new network operation was launched, or `null` when
     *   suppressed (already in flight, fresh cache, offline, Battery Saver/metered, or retry cap).
     */
    // A first screen has no cached content to fall back to. Power policy only
    // defers background refreshes. Offline, empty and stalled loads must settle.
    fun loadScreen(
        scope: CoroutineScope,
        kind: Kind,
        identity: String?,
        cached: Boolean,
        manual: Boolean,
        unavailable: (offline: Boolean) -> Unit,
        load: suspend () -> Boolean,
    ): Job? {
        if (!isOnline()) {
            if (!cached) unavailable(true)
            return null
        }
        return trigger(scope, kind, identity, manual || !cached, cached, onlineChecked = true) {
            val ok = try {
                kotlinx.coroutines.withTimeoutOrNull(12_000L) { load() } == true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (!ok && !cached) unavailable(!isOnline())
            ok
        }
    }

    fun trigger(
        scope: CoroutineScope,
        kind: Kind,
        accountId: String?,
        manual: Boolean = false,
        hasCachedData: Boolean = false,
        onlineChecked: Boolean = false,
        block: suspend () -> Boolean,
    ): Job? {
        if (!manual) {
            if (isPowerSaveMode() || isMetered()) return null
        }
        if (!onlineChecked && !isOnline()) return null

        val key = Key(kind, accountId)
        synchronized(lock) {
            // Cancel any active job belonging to a different account for the same feed.
            states.entries.forEach { (otherKey, otherState) ->
                if (otherKey.kind == kind && otherKey.accountId != accountId) {
                    otherState.inFlight?.cancel()
                    otherState.inFlight = null
                }
            }
            val state = states.getOrPut(key) { State() }
            if (state.inFlight?.isActive == true) return null

            val now = clockMs()
            if (!manual) {
                val isFresh = hasCachedData &&
                    state.lastSuccessMs != Long.MIN_VALUE &&
                    (now - state.lastSuccessMs) in 0 until kind.freshnessMs
                if (isFresh) return null
                if (state.failureCount >= maxRetries) {
                    if (now < state.retryAt) return null
                    state.failureCount = 0
                }
            }

            val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                try {
                    val ok = block()
                    synchronized(lock) {
                        if (ok) {
                            state.lastSuccessMs = clockMs()
                            state.failureCount = 0
                        } else {
                            state.failureCount += 1
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    synchronized(lock) { state.failureCount += 1 }
                } finally {
                    synchronized(lock) {
                        if (state.failureCount >= maxRetries) state.retryAt = clockMs() + 60_000L
                        if (state.inFlight === coroutineContext[Job]) {
                            state.inFlight = null
                        }
                    }
                }
            }
            state.inFlight = job
            job.start()
            return job
        }
    }

    /** Clears retry counters after connectivity returns so automatic refreshes can resume. */
    fun onReconnect() {
        synchronized(lock) {
            states.values.forEach { it.failureCount = 0 }
        }
    }

    /** Cancels and releases any active refresh state for [kind]. */
    fun cancel(kind: Kind) {
        synchronized(lock) {
            states.entries.forEach { (key, state) ->
                if (key.kind == kind) {
                    state.inFlight?.cancel()
                    state.inFlight = null
                }
            }
        }
    }

    /** Whether an equivalent refresh is currently active for [kind] and [accountId]. */
    fun isInFlight(kind: Kind, accountId: String?): Boolean =
        synchronized(lock) { states[Key(kind, accountId)]?.inFlight?.isActive == true }
}
