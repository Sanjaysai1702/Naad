package com.music.bitchord
import com.music.bitchord.playback.*
import org.junit.Assert.assertEquals
import org.junit.Test

class SpatialRouteTest {
    @Test fun nativeAndStereoProcessingNeverStack() {
        for (route in AudioRouting.Kind.entries) {
            assertEquals(SpatialMode.OFF, spatialMode(false,false,route,true))
            assertEquals(SpatialMode.ORIGINAL, spatialMode(true,true,route,true))
            assertEquals(SpatialMode.SYSTEM, spatialMode(true,false,route,true))
        }
        assertEquals(SpatialMode.STEREO, spatialMode(true,false,AudioRouting.Kind.WIRED,false))
        assertEquals(SpatialMode.STEREO, spatialMode(true,false,AudioRouting.Kind.BLUETOOTH,false))
        assertEquals(SpatialMode.EQUALIZER, spatialMode(true,false,AudioRouting.Kind.OTHER,false))
    }
}
