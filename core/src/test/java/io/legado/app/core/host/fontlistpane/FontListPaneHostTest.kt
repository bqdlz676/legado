package io.legado.app.core.host.fontlistpane

import io.legado.app.core.host.fontlistpane.FontItem
import io.legado.app.core.host.fontlistpane.FontListPaneEvent
import io.legado.app.core.host.fontlistpane.FontListPaneHost
import io.legado.app.core.host.fontlistpane.FontListPaneMark
import io.legado.app.core.host.fontlistpane.FontListPaneStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体列表面板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FontListPaneHostTest {

    private fun seededHost(): FontListPaneHost {
        val h = FontListPaneHost()
        h.dispatch(
            FontListPaneEvent.DataReady(
                listOf(
                    FontItem("Songti SC", "/fonts/song.ttf", 1024L, selected = false),
                    FontItem("Heiti SC", "/fonts/hei.ttf", 2048L, selected = false),
                    FontItem("Kaiti SC", "/fonts/kai.ttf", 512L, selected = false),
                ),
            ),
        )
        return h
    }

    @Test
    fun `dataReady with fonts reaches ready stage`() {
        val h = seededHost()
        assertEquals(FontListPaneStage.Ready, h.stage)
        assertEquals(3, h.state.items.size)
    }

    @Test
    fun `filter matches family case insensitively`() {
        val h = seededHost()
        h.dispatch(FontListPaneEvent.SetFilter("song"))
        val visible = h.visibleItems()
        assertEquals(1, visible.size)
        assertEquals("Songti SC", visible.first().family)
    }

    @Test
    fun `empty filter shows every font`() {
        val h = seededHost()
        h.dispatch(FontListPaneEvent.SetFilter("   "))
        assertEquals(3, h.visibleItems().size)
    }

    @Test
    fun `select is exclusive to target`() {
        val h = seededHost()
        h.dispatch(FontListPaneEvent.Select("Heiti SC"))
        val selected = h.state.items.filter { it.selected }
        assertEquals(1, selected.size)
        assertEquals("Heiti SC", selected.first().family)
        assertEquals(1, h.stats.exclusiveCount)
        assertEquals(FontListPaneMark.EXCLUSIVE, h.lastMark)
    }

    @Test
    fun `select unknown family counts rejected`() {
        val h = seededHost()
        h.dispatch(FontListPaneEvent.Select("Ghost Font"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FontListPaneMark.REJECTED, h.lastMark)
    }

    @Test
    fun `markMissing keeps entry in items but removes from visible`() {
        val h = seededHost()
        h.dispatch(FontListPaneEvent.MarkMissing(listOf("Kaiti SC")))
        assertTrue(h.state.items.any { it.family == "Kaiti SC" })
        assertFalse(h.visibleItems().any { it.family == "Kaiti SC" })
    }

    @Test
    fun `markMissing counts newly missing fonts`() {
        val h = seededHost()
        h.dispatch(FontListPaneEvent.MarkMissing(listOf("Songti SC", "Kaiti SC")))
        assertEquals(2, h.stats.missingCount)
        assertEquals(FontListPaneMark.MISSING, h.lastMark)
    }

    @Test
    fun `negative sizeBytes normalizes to zero and counts invalid`() {
        val h = FontListPaneHost()
        h.dispatch(
            FontListPaneEvent.DataReady(
                listOf(FontItem("Songti SC", "/fonts/song.ttf", -10L, selected = false)),
            ),
        )
        assertEquals(0L, h.state.items.first().sizeBytes)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(FontListPaneStage.Degraded, h.stage)
    }

    @Test
    fun `select missing family is rejected`() {
        val h = seededHost()
        h.dispatch(FontListPaneEvent.MarkMissing(listOf("Kaiti SC")))
        h.dispatch(FontListPaneEvent.Select("Kaiti SC"))
        assertEquals(1, h.stats.rejectedCount)
        assertFalse(h.state.items.any { it.selected })
    }

    @Test
    fun `reset clears fonts and filter`() {
        val h = seededHost()
        h.dispatch(FontListPaneEvent.SetFilter("song"))
        h.dispatch(FontListPaneEvent.Reset)
        assertEquals(FontListPaneStage.Empty, h.stage)
        assertTrue(h.state.items.isEmpty())
        assertTrue(h.state.missing.isEmpty())
    }

    @Test
    fun `filter text is trimmed before matching`() {
        val h = seededHost()
        h.dispatch(FontListPaneEvent.SetFilter("  hei  "))
        assertEquals(1, h.visibleItems().size)
        assertEquals("Heiti SC", h.visibleItems().first().family)
    }

    @Test
    fun `second select switches exclusive selection`() {
        val h = seededHost()
        h.dispatch(FontListPaneEvent.Select("Songti SC"))
        h.dispatch(FontListPaneEvent.Select("Kaiti SC"))
        val selected = h.state.items.filter { it.selected }
        assertEquals(1, selected.size)
        assertEquals("Kaiti SC", selected.first().family)
        assertEquals(2, h.stats.exclusiveCount)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = seededHost()
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["missingCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `筛选不命中返回空集多条负尺寸归一计数`() {
        val h = FontListPaneHost()
        h.dispatch(
            FontListPaneEvent.DataReady(
                listOf(
                    FontItem("Songti SC", "/fonts/song.ttf", -1L, selected = false),
                    FontItem("Heiti SC", "/fonts/hei.ttf", -2L, selected = false),
                ),
            ),
        )
        h.dispatch(FontListPaneEvent.SetFilter("ghost"))
        assertTrue(h.visibleItems().isEmpty())
        assertEquals(2, h.stats.invalidCount)
        assertEquals(0L, h.state.items[0].sizeBytes)
        assertEquals(0L, h.state.items[1].sizeBytes)
    }

    @Test
    fun `综合批次独占缺失拒收非法计数复位保留统计`() {
        val h = FontListPaneHost()
        h.dispatch(
            FontListPaneEvent.DataReady(
                listOf(
                    FontItem("Songti SC", "/fonts/song.ttf", 1024L, selected = false),
                    FontItem("Heiti SC", "/fonts/hei.ttf", -10L, selected = false),
                    FontItem("Kaiti SC", "/fonts/kai.ttf", 512L, selected = false),
                ),
            ),
        )
        h.dispatch(FontListPaneEvent.Select("Heiti SC"))
        h.dispatch(FontListPaneEvent.MarkMissing(listOf("Kaiti SC")))
        h.dispatch(FontListPaneEvent.Select("Kaiti SC"))
        h.dispatch(FontListPaneEvent.Select("Ghost Font"))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.exclusiveCount)
        assertEquals(1, s.missingCount)
        assertEquals(1, s.invalidCount)
        assertEquals(2, s.rejectedCount)

        h.dispatch(FontListPaneEvent.Reset)
        assertEquals(5, h.stats.eventTotal)
        assertEquals(FontListPaneStage.Empty, h.stage)
    }
}
