package com.music.bitchord
import com.music.bitchord.ui.player.acceptsArtworkLike
import org.junit.Assert.*
import org.junit.Test

class ArtworkTapTest {
    @Test fun rejectSingleTapBounceHoldAndSwipe() {
        fun tap(a: Long,b: Long,d: Float = 0f) = acceptsArtworkLike(a,b,d,8f,40,300)
        assertFalse(tap(-1,100))
        assertFalse(tap(100,110))
        assertFalse(tap(100,600))
        assertFalse(tap(100,250,70f))
        assertTrue(tap(100,250,8f))
    }
}
