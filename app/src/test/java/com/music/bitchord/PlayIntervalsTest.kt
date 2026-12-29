package com.music.bitchord
import com.music.bitchord.data.stats.PlayIntervals
import org.junit.Assert.*
import org.junit.Test

class PlayIntervalsTest {
    @Test fun pauseCallAndStallDoNotAddTime() {
        val clock = PlayIntervals()
        clock.tick("one",0,60000)
        assertEquals(5000L,clock.tick("one",5000,60000).ms)
        clock.pause()
        assertEquals(0L, clock.tick("one",20000,60000).ms)
        assertEquals(0L, clock.tick("one",40000,60000).ms)
        assertFalse(clock.finish(false))
    }
    @Test fun manualSkipIsDifferentFromSeekAndError() {
        for (interrupted in listOf(true,false)) {
            val clock = PlayIntervals()
            clock.tick("a",0,200000)
            clock.tick("a",4000,200000)
            if (interrupted) clock.interrupt()
            assertEquals(!interrupted, clock.finish(true))
        }
    }
    @Test fun shortLongAndRepeatCountOncePerPass() {
        val clock = PlayIntervals()
        for (duration in listOf(10000L,600000L,600000L)) {
            val samples = (0L..duration step 1000L).map { clock.tick("a", it, duration) }
            assertEquals(1, samples.count { it.completed })
            assertEquals(1, samples.count { it.play })
            assertFalse(clock.finish(false))
        }
    }
}
