package com.music.bitchord
import com.music.bitchord.playback.stableConnection
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ReconnectTest {
    @Test fun handoverMustSettle() = runTest {
        val network = MutableStateFlow<Boolean?>(null)
        val waiting = async { stableConnection(network) }
        delay(100)
        network.value = true
        delay(200)
        network.value = null
        delay(600)
        assertFalse(waiting.isCompleted)
        network.value = false
        delay(501)
        assertTrue(waiting.await())
    }
    @Test fun pauseCancelsRetryAndOfflineTimesOut() = runTest {
        val network = MutableStateFlow<Boolean?>(null)
        val waiting = async { stableConnection(network) }
        delay(50)
        waiting.cancelAndJoin()
        assertTrue(waiting.isCancelled)
        assertFalse(stableConnection(network))
    }
}
