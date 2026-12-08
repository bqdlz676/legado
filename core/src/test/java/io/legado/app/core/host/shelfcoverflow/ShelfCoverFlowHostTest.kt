package io.legado.app.core.host.shelfcoverflow

import io.legado.app.core.host.shelfcoverflow.CoverFlowEvent
import io.legado.app.core.host.shelfcoverflow.CoverItem
import io.legado.app.core.host.shelfcoverflow.CoverMark
import io.legado.app.core.host.shelfcoverflow.CoverStage
import io.legado.app.core.host.shelfcoverflow.ColumnCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架封面流布局状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfCoverFlowHostTest {

    private fun host() = ShelfCoverFlowHost()

    private fun items(n: Int, cover: String = "/cover/$n.jpg"): List<CoverItem> =
        (0 until n).map { CoverItem(id = "book-$it", title = "书目 $it", coverPath = cover) }

    @Test
    fun `initial empty stage and empty range`() {
        val h = host()
        assertTrue(h.state.items.isEmpty())
        assertEquals(0..-1, h.state.visibleRange)
        assertEquals(CoverStage.Empty, h.stage)
    }

    @Test
    fun `data ready populates items and ready stage`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(4)))
        assertEquals(4, h.state.items.size)
        assertEquals(CoverStage.Ready, h.stage)
        assertEquals(ColumnCount.THREE, h.state.columns)
    }

    @Test
    fun `invalid column four falls back three and counts invalid`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(4)))
        h.dispatch(CoverFlowEvent.SetColumns(4))
        assertEquals(ColumnCount.THREE, h.state.columns)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(CoverMark.INVALID, h.lastMark)
    }

    @Test
    fun `invalid column one falls back three`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(4)))
        h.dispatch(CoverFlowEvent.SetColumns(1))
        assertEquals(ColumnCount.THREE, h.state.columns)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `null cover path counts placeholder but keeps slot`() {
        val h = host()
        val list = listOf(
            CoverItem("a", "甲", "/a.jpg"),
            CoverItem("b", "乙", null),
            CoverItem("c", "丙", null),
        )
        h.dispatch(CoverFlowEvent.DataReady(list))
        assertEquals(3, h.state.items.size)
        // 旧 was 为旧主件行为，当前实现已修正：占位项按 coverPath==null 计数（主件 ShelfCoverFlowHost.kt:96），两条 null 共 2。
        assertEquals(2, h.stats.placeholderCount)
        assertEquals(CoverStage.Degraded, h.stage)
        assertEquals(CoverMark.PLACEHOLDER, h.lastMark)
    }

    @Test
    fun `visible range covers six rows times three columns`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(20)))
        assertEquals(0..17, h.state.visibleRange)
    }

    @Test
    fun `visible range clamped at list tail`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(20)))
        h.dispatch(CoverFlowEvent.ScrollTo(15))
        assertEquals(15..19, h.state.visibleRange)
    }

    @Test
    fun `scroll to negative clamps to zero`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(20)))
        h.dispatch(CoverFlowEvent.ScrollTo(-3))
        assertEquals(0, h.state.visibleRange.first)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(CoverMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `scroll beyond last clamps to last index`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(20)))
        h.dispatch(CoverFlowEvent.ScrollTo(99))
        assertEquals(19, h.state.visibleRange.last)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `set columns preserves anchor first visible id`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(20)))
        h.dispatch(CoverFlowEvent.ScrollTo(5))
        val anchorId = h.state.items[5].id
        h.dispatch(CoverFlowEvent.SetColumns(2))
        assertEquals(ColumnCount.TWO, h.state.columns)
        assertEquals(anchorId, h.state.items[h.state.visibleRange.first].id)
        assertEquals(5, h.state.visibleRange.first)
    }

    @Test
    fun `anchor missing on empty list falls back to zero`() {
        val h = host()
        h.dispatch(CoverFlowEvent.SetColumns(2))
        assertEquals(0, h.state.visibleRange.first)
        assertEquals(ColumnCount.TWO, h.state.columns)
    }

    @Test
    fun `data missing keeps existing items and failed stage`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(6)))
        h.dispatch(CoverFlowEvent.DataMissing("network down"))
        assertEquals(6, h.state.items.size)
        assertEquals(CoverStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CoverMark.FAILED, h.lastMark)
        assertEquals("network down", h.reason)
    }

    @Test
    fun `data ready empty clears to empty stage`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(6)))
        h.dispatch(CoverFlowEvent.DataReady(emptyList()))
        assertTrue(h.state.items.isEmpty())
        assertEquals(CoverStage.Empty, h.stage)
        assertEquals(0, h.stats.placeholderCount)
    }

    @Test
    fun `data ready recovers from failed stage`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(6)))
        h.dispatch(CoverFlowEvent.DataMissing("network down"))
        h.dispatch(CoverFlowEvent.DataReady(items(8)))
        assertEquals(8, h.state.items.size)
        assertEquals(CoverStage.Ready, h.stage)
    }

    @Test
    fun `snapshot keeps zero deferred count`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(4)))
        val snap = h.stats.snapshot()
        assertEquals(0, snap["deferredCount"])
        assertEquals(1, snap["eventTotal"])
    }

    // 主路径：列数取合法下限 2 不回落，标记 PLAIN，不计 invalid。
    @Test
    fun `column two is valid and not invalid`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(20)))
        h.dispatch(CoverFlowEvent.SetColumns(2))
        assertEquals(ColumnCount.TWO, h.state.columns)
        assertEquals(CoverMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.invalidCount)
    }

    // 边界：滚动到末项下标等号不越界，不计 clamped。
    @Test
    fun `scroll to last index does not clamp`() {
        val h = host()
        h.dispatch(CoverFlowEvent.DataReady(items(20)))
        h.dispatch(CoverFlowEvent.ScrollTo(19))
        assertEquals(19, h.state.visibleRange.first)
        assertEquals(0, h.stats.clampedCount)
    }
}
