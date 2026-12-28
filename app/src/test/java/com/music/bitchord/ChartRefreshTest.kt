package com.music.bitchord

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.ui.*
import org.junit.Assert.*
import org.junit.Test

class ChartRefreshTest {
    @Test fun filtersOnlyExplicitChartMetadata() {
        val rows = listOf("India · Telugu", "India · Hindi", "United States · English", "Untitled")
            .map { ShelfItem("Top Songs", it, null, null, it) }
        val options = com.music.bitchord.ui.screens.ChartOptions(HomeShelf("Charts", rows))
        assertEquals(listOf("India","United States"), options.regions)
        assertEquals(rows.take(2), options.select("India", null))
        assertEquals(rows.take(1), options.select("India", "Telugu"))
        assertTrue(options.select("United States", "Hindi").isEmpty())
        assertTrue(options.select("France", null).isEmpty())
        assertEquals(rows, options.select(null, null))
    }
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
