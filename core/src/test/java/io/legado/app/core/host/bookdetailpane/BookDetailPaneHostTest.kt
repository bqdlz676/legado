package io.legado.app.core.host.bookdetailpane

import io.legado.app.core.host.bookdetailpane.BookDetailPaneHost
import io.legado.app.core.host.bookdetailpane.BookDetailPaneStats
import io.legado.app.core.host.bookdetailpane.DetailEvent
import io.legado.app.core.host.bookdetailpane.DetailField
import io.legado.app.core.host.bookdetailpane.DetailMark
import io.legado.app.core.host.bookdetailpane.DetailStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书籍详情面板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BookDetailPaneHostTest {

    private fun host() = BookDetailPaneHost()

    private fun field(key: String, value: String?) = DetailField(key = key, value = value)

    @Test
    fun `fresh host starts in empty stage`() {
        val h = host()
        assertEquals(DetailStage.Empty, h.stage)
        assertTrue(h.state.fields.isEmpty())
        assertNull(h.state.coverPath)
        assertFalse(h.state.collapsed)
    }

    @Test
    fun `data ready with two nonblank fields lands ready`() {
        val h = host()
        h.dispatch(
            DetailEvent.DataReady(
                title = "长夜难明",
                fields = listOf(field("author", "紫金陈"), field("genre", "悬疑")),
                coverPath = null,
            ),
        )
        assertEquals(DetailStage.Ready, h.stage)
        assertEquals(2, h.state.fields.size)
        assertEquals(1, h.stats.eventTotal)
        assertEquals(0, h.stats.fallbackCount)
    }

    @Test
    fun `null or blank value falls back to unknown placeholder`() {
        val h = host()
        h.dispatch(
            DetailEvent.DataReady(
                title = "简·记",
                fields = listOf(field("publisher", null), field("isbn", "   "), field("page", "312")),
                coverPath = "covers/a.jpg",
            ),
        )
        assertEquals(DetailStage.Degraded, h.stage)
        assertEquals(2, h.stats.fallbackCount)
        assertEquals("未知", h.displayValue(field("publisher", null)))
        assertEquals("未知", h.displayValue(field("isbn", "   ")))
        assertEquals("312", h.displayValue(field("page", "312")))
    }

    @Test
    fun `duplicate key later write overwrites earlier and counts overwrite`() {
        val h = host()
        h.dispatch(
            DetailEvent.DataReady(
                title = "辞典",
                fields = listOf(field("edition", "第一版"), field("edition", "第三版"), field("year", "1998")),
                coverPath = null,
            ),
        )
        assertEquals(2, h.state.fields.size)
        assertEquals(1, h.stats.overwriteCount)
        assertEquals("第三版", h.state.fields.first { it.key == "edition" }.value)
        assertEquals(DetailMark.OVERWRITE, h.lastMark)
    }

    @Test
    fun `toggle collapse flips flag without losing fields`() {
        val h = host()
        h.dispatch(
            DetailEvent.DataReady(
                title = "档案",
                fields = listOf(field("a", "甲"), field("b", "乙")),
                coverPath = null,
            ),
        )
        h.dispatch(DetailEvent.ToggleCollapse)
        assertTrue(h.state.collapsed)
        assertEquals(2, h.state.fields.size)
        h.dispatch(DetailEvent.ToggleCollapse)
        assertFalse(h.state.collapsed)
        assertEquals(2, h.state.fields.size)
    }

    @Test
    fun `collapsed view capped at six rows while expanded shows all`() {
        val h = host()
        val eight = (1..8).map { field("k$it", "v$it") }
        h.dispatch(DetailEvent.DataReady(title = "八字段", fields = eight, coverPath = null))
        h.dispatch(DetailEvent.ToggleCollapse)
        assertEquals(6, h.visibleFields().size)
        h.dispatch(DetailEvent.ToggleCollapse)
        assertEquals(8, h.visibleFields().size)
    }

    @Test
    fun `copy existing nonblank field accepted`() {
        val h = host()
        h.dispatch(
            DetailEvent.DataReady(
                title = "篇目",
                fields = listOf(field("title", "赤壁赋"), field("author", "苏轼")),
                coverPath = null,
            ),
        )
        h.dispatch(DetailEvent.CopyField("author"))
        assertEquals("author", h.lastCopiedKey)
        assertEquals("COPIED", h.lastHint)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `copy unknown field rejected without throwing`() {
        val h = host()
        h.dispatch(
            DetailEvent.DataReady(
                title = "篇目",
                fields = listOf(field("title", "赤壁赋")),
                coverPath = null,
            ),
        )
        h.dispatch(DetailEvent.CopyField("ghost"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(DetailMark.REJECTED, h.lastMark)
        assertEquals("COPY_UNAVAILABLE", h.lastHint)
        assertNull(h.lastCopiedKey)
    }

    @Test
    fun `copy placeholder field rejected`() {
        val h = host()
        h.dispatch(
            DetailEvent.DataReady(
                title = "篇目",
                fields = listOf(field("publisher", null), field("title", "赤壁赋")),
                coverPath = null,
            ),
        )
        h.dispatch(DetailEvent.CopyField("publisher"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("COPY_UNAVAILABLE", h.lastHint)
        assertEquals(1, h.state.fields.size)
    }

    @Test
    fun `data missing with existing data fails and keeps fields`() {
        val h = host()
        h.dispatch(
            DetailEvent.DataReady(
                title = "篇目",
                fields = listOf(field("title", "赤壁赋"), field("author", "苏轼")),
                coverPath = null,
            ),
        )
        h.dispatch(DetailEvent.DataMissing("network down"))
        assertEquals(DetailStage.Failed, h.stage)
        assertEquals(2, h.state.fields.size)
        assertEquals("network down", h.reason)
    }

    @Test
    fun `data missing without data lands empty`() {
        val h = host()
        h.dispatch(DetailEvent.DataMissing("offline"))
        assertEquals(DetailStage.Empty, h.stage)
        assertEquals("offline", h.reason)
    }

    @Test
    fun `data ready empty list lands empty not failed`() {
        val h = host()
        h.dispatch(DetailEvent.DataReady(title = "空册", fields = emptyList(), coverPath = null))
        assertEquals(DetailStage.Empty, h.stage)
    }

    @Test
    fun `reset returns empty snapshot but keeps cumulative stats`() {
        val h = host()
        h.dispatch(
            DetailEvent.DataReady(
                title = "篇目",
                fields = listOf(field("title", "赤壁赋"), field("author", "苏轼")),
                coverPath = null,
            ),
        )
        h.dispatch(DetailEvent.CopyField("ghost"))
        h.dispatch(DetailEvent.Reset)
        assertEquals(DetailStage.Empty, h.stage)
        assertTrue(h.state.fields.isEmpty())
        assertNull(h.state.coverPath)
        // dispatch 每事件 eventTotal+1（Host:53），DataReady + CopyField + Reset 共 3 事件
        assertEquals(3, h.stats.eventTotal)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `overwrite and fallback both present degrades with overwrite mark`() {
        val h = host()
        h.dispatch(
            DetailEvent.DataReady(
                title = "混档",
                fields = listOf(field("a", "一"), field("a", "二"), field("b", null)),
                coverPath = null,
            ),
        )
        assertEquals(DetailStage.Degraded, h.stage)
        assertEquals(1, h.stats.overwriteCount)
        assertEquals(1, h.stats.fallbackCount)
        assertEquals(DetailMark.OVERWRITE, h.lastMark)
    }

    @Test
    fun `stats snapshot carries stable keys and empty is zero`() {
        val h = host()
        h.dispatch(
            DetailEvent.DataReady(
                title = "篇目",
                fields = listOf(field("title", "赤壁赋")),
                coverPath = null,
            ),
        )
        val snap: Map<String, Int> = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["fallbackCount"])
        assertEquals(0, snap["overwriteCount"])
        assertEquals(0, BookDetailPaneStats.Empty.eventTotal)
        assertNull(h.reason)
    }

    @Test
    fun `failed keeps reason and copy still accepts existing field`() {
        val h = host()
        h.dispatch(
            DetailEvent.DataReady(
                title = "篇目",
                fields = listOf(field("title", "赤壁赋"), field("author", "苏轼")),
                coverPath = null,
            ),
        )
        h.dispatch(DetailEvent.DataMissing("network down"))
        h.dispatch(DetailEvent.CopyField("author"))
        assertEquals(DetailStage.Failed, h.stage)
        assertEquals("network down", h.reason)
        assertEquals("author", h.lastCopiedKey)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `mixed snapshot counters and reset clears copied key`() {
        val h = host()
        h.dispatch(
            DetailEvent.DataReady(
                title = "混档",
                fields = listOf(field("a", "一"), field("a", "二"), field("b", null)),
                coverPath = null,
            ),
        )
        h.dispatch(DetailEvent.CopyField("a"))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["overwriteCount"])
        assertEquals(1, snap["fallbackCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals("a", h.lastCopiedKey)
        h.dispatch(DetailEvent.Reset)
        assertNull(h.lastCopiedKey)
        assertTrue(h.visibleFields().isEmpty())
        assertEquals(3, h.stats.eventTotal)
    }
}
