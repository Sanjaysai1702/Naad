package com.music.bitchord

import com.music.bitchord.ui.FeedRefreshController
import com.music.bitchord.ui.FeedRefreshController.Kind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class E2FeedRefreshTest {

    @Test
    fun `1 to 4 ten overlapping identical Home, Library, and Charts refreshes produce 1 call each`() = runTest {
        val controller = FeedRefreshController(clockMs = { 10_000L })
        val homeCalls = AtomicInteger(0)
        val libraryCalls = AtomicInteger(0)
        val chartCalls = AtomicInteger(0)
        val gate = CompletableDeferred<Boolean>()

        repeat(10) {
            controller.trigger(this, Kind.HOME, "acct-1") {
                homeCalls.incrementAndGet()
                gate.await()
            }
            controller.trigger(this, Kind.LIBRARY, "acct-1") {
                libraryCalls.incrementAndGet()
                gate.await()
            }
            controller.trigger(this, Kind.CHARTS, "acct-1") {
                chartCalls.incrementAndGet()
                gate.await()
            }
        }
        advanceUntilIdle()
        assertEquals(1, homeCalls.get())
        assertEquals(1, libraryCalls.get())
        assertEquals(1, chartCalls.get())
        assertTrue(controller.isInFlight(Kind.HOME, "acct-1"))
        assertTrue(controller.isInFlight(Kind.LIBRARY, "acct-1"))
        assertTrue(controller.isInFlight(Kind.CHARTS, "acct-1"))

        gate.complete(true)
        advanceUntilIdle()
        assertFalse(controller.isInFlight(Kind.HOME, "acct-1"))
        assertFalse(controller.isInFlight(Kind.LIBRARY, "acct-1"))
        assertFalse(controller.isInFlight(Kind.CHARTS, "acct-1"))
    }

    @Test
    fun `5 Battery Saver and metered network suppress automatic work but preserve manual refresh`() = runTest {
        var powerSave = true
        var metered = false
        val controller = FeedRefreshController(
            clockMs = { 10_000L },
            isPowerSaveMode = { powerSave },
            isMetered = { metered },
        )
        val calls = AtomicInteger(0)

        assertNull(controller.trigger(this, Kind.HOME, "acct-1", manual = false) { calls.incrementAndGet(); true })
        assertNull(controller.trigger(this, Kind.CHARTS, "acct-1", manual = false) { calls.incrementAndGet(); true })
        advanceUntilIdle()
        assertEquals(0, calls.get())

        powerSave = false
        metered = true
        assertNull(controller.trigger(this, Kind.LIBRARY, "acct-1", manual = false) { calls.incrementAndGet(); true })
        advanceUntilIdle()
        assertEquals(0, calls.get())

        // Manual refresh still works under Battery Saver / metered network.
        powerSave = true
        val manualJob = controller.trigger(this, Kind.HOME, "acct-1", manual = true) { calls.incrementAndGet(); true }
        assertNotNull(manualJob)
        advanceUntilIdle()
        assertEquals(1, calls.get())
    }

    @Test
    fun `6 fresh cached data suppresses redundant automatic requests until stale`() = runTest {
        var now = 1_000L
        val controller = FeedRefreshController(clockMs = { now })
        val calls = AtomicInteger(0)

        controller.trigger(this, Kind.CHARTS, "acct-1", hasCachedData = false) { calls.incrementAndGet(); true }
        advanceUntilIdle()
        assertEquals(1, calls.get())

        now += 60_000L // within 1h freshness
        assertNull(controller.trigger(this, Kind.CHARTS, "acct-1", hasCachedData = true) { calls.incrementAndGet(); true })
        assertEquals(1, calls.get())

        // Manual refresh bypasses freshness.
        assertNotNull(controller.trigger(this, Kind.CHARTS, "acct-1", manual = true, hasCachedData = true) { calls.incrementAndGet(); true })
        advanceUntilIdle()
        assertEquals(2, calls.get())

        now += Kind.CHARTS.freshnessMs + 1L
        assertNotNull(controller.trigger(this, Kind.CHARTS, "acct-1", hasCachedData = true) { calls.incrementAndGet(); true })
        advanceUntilIdle()
        assertEquals(3, calls.get())
    }

    @Test
    fun `7 offline mode sends zero requests and retries are bounded until reconnect`() = runTest {
        var online = false
        val controller = FeedRefreshController(
            clockMs = { 1_000L },
            isOnline = { online },
            maxRetries = 2,
        )
        val calls = AtomicInteger(0)

        // Offline: 0 requests
        assertNull(controller.trigger(this, Kind.HOME, "acct-1") { calls.incrementAndGet(); false })
        assertNull(controller.trigger(this, Kind.HOME, "acct-1", manual = true) { calls.incrementAndGet(); false })
        advanceUntilIdle()
        assertEquals(0, calls.get())

        // Back online, server fails repeatedly: bounded at maxRetries = 2
        online = true
        repeat(5) {
            controller.trigger(this, Kind.HOME, "acct-1") { calls.incrementAndGet(); false }
            advanceUntilIdle()
        }
        assertEquals(2, calls.get())

        // Reconnect resets retry budget
        controller.onReconnect()
        controller.trigger(this, Kind.HOME, "acct-1") { calls.incrementAndGet(); true }
        advanceUntilIdle()
        assertEquals(3, calls.get())
    }

    @Test
    fun `9 cancellation and account switching isolate in-flight jobs per account`() = runTest {
        val controller = FeedRefreshController(clockMs = { 1_000L })
        val gateA = CompletableDeferred<Boolean>()
        val gateB = CompletableDeferred<Boolean>()
        val calls = AtomicInteger(0)

        val jobA = controller.trigger(this, Kind.LIBRARY, "acct-A") { calls.incrementAndGet(); gateA.await() }
        assertNotNull(jobA)
        advanceUntilIdle()
        assertTrue(jobA!!.isActive)

        // Switching to acct-B cancels acct-A's active job for LIBRARY
        val jobB = controller.trigger(this, Kind.LIBRARY, "acct-B") { calls.incrementAndGet(); gateB.await() }
        assertNotNull(jobB)
        advanceUntilIdle()
        assertTrue(jobA.isCancelled)
        assertTrue(jobB!!.isActive)
        assertEquals(2, calls.get())

        controller.cancel(Kind.LIBRARY)
        advanceUntilIdle()
        assertTrue(jobB.isCancelled)
        assertFalse(controller.isInFlight(Kind.LIBRARY, "acct-B"))
        gateA.complete(true)
        gateB.complete(true)
    }
}
