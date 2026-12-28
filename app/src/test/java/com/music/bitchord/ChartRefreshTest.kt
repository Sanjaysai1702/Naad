package com.music.bitchord

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.ui.*
import org.junit.Assert.*
import org.junit.Test

class ChartRefreshTest {
    private fun trending(id: String) = HomeShelf("Trending", listOf(ShelfItem(id, "", null, id, null)))

    @Test fun hourlyAndManualRefreshKeepLastGoodUntilReconnect() {
        assertFalse(chartsDue(3599999, 0))
        assertTrue(chartsDue(3600000, 0))
        val first = mergeCharts(emptyList(), listOf(trending("old")), "IN", 0)
        assertTrue(first.single().subtitle.contains("YouTube Music · IN · Cached"))
        val offline = mergeCharts(first, listOf(HomeShelf("Trending", emptyList())), "IN", 1000)
        assertEquals(first, offline)
        val fresh = mergeCharts(offline, listOf(trending("new"), trending("new")), "IN", 3600000)
        assertEquals("new", fresh.single().items.single().videoId)
        assertNotEquals(first.single().subtitle, fresh.single().subtitle)
    }
}
