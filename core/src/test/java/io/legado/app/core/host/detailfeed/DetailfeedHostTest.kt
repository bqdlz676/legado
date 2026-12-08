package io.legado.app.core.host.detailfeed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 条目流装配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DetailfeedHostTest {

    @Test
    fun `fresh host starts empty with zero accepted weight`() {
        val h = DetailfeedHost()
        assertEquals(DetailfeedStage.Empty, h.stage)
        assertEquals(0, h.state.accepted)
        assertEquals(0, h.state.totalWeight)
        assertTrue(h.state.items.isEmpty())
    }

    @Test
    fun `single valid entry becomes ready with rank one`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("c1", FeedKind.Chapter, 50, "第一章"))
        assertEquals(DetailfeedStage.Ready, h.stage)
        assertEquals(1, h.state.items.size)
        assertEquals(1, h.state.items[0].rank)
        assertEquals(50, h.state.items[0].entry.weight)
    }

    @Test
    fun `entries are sorted descending by weight`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("c1", FeedKind.Chapter, 5, "章节"))
        h.dispatch(DetailfeedEvent.AddEntry("t1", FeedKind.Tag, 90, "标签"))
        h.dispatch(DetailfeedEvent.AddEntry("s1", FeedKind.Synopsis, 70, "简介"))
        assertEquals("t1", h.state.items[0].entry.id)
        assertEquals("s1", h.state.items[1].entry.id)
        assertEquals("c1", h.state.items[2].entry.id)
        assertEquals(1, h.state.items[0].rank)
        assertEquals(2, h.state.items[1].rank)
        assertEquals(3, h.state.items[2].rank)
    }

    @Test
    fun `equal weight keeps insertion order stably`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("a", FeedKind.Tag, 10, "甲"))
        h.dispatch(DetailfeedEvent.AddEntry("b", FeedKind.Tag, 10, "乙"))
        h.dispatch(DetailfeedEvent.AddEntry("c", FeedKind.Tag, 10, "丙"))
        assertEquals("a", h.state.items[0].entry.id)
        assertEquals("b", h.state.items[1].entry.id)
        assertEquals("c", h.state.items[2].entry.id)
    }

    @Test
    fun `out of range weights are clamped and degrade stage`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("low", FeedKind.Tag, -40, "低位"))
        h.dispatch(DetailfeedEvent.AddEntry("high", FeedKind.Tag, 5000, "高位"))
        assertEquals(1000, h.state.items[0].entry.weight)
        assertEquals(0, h.state.items[1].entry.weight)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(DetailfeedStage.Degraded, h.stage)
    }

    @Test
    fun `blank id and blank title are rejected and dropped`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("  ", FeedKind.Tag, 10, "有标题"))
        h.dispatch(DetailfeedEvent.AddEntry("ok", FeedKind.Tag, 10, "  "))
        assertEquals(0, h.state.accepted)
        assertEquals(2, h.stats.droppedCount)
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(DetailfeedMark.REJECTED, h.lastMark)
        assertEquals(DetailfeedStage.Empty, h.stage)
    }

    @Test
    fun `total weight sums accepted entries only`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("c1", FeedKind.Chapter, 30, "章节"))
        h.dispatch(DetailfeedEvent.AddEntry("s1", FeedKind.Synopsis, 40, "简介"))
        h.dispatch(DetailfeedEvent.AddEntry("bad", FeedKind.Tag, 999, "  "))
        assertEquals(70, h.state.totalWeight)
    }

    @Test
    fun `replace all swaps flow and drops invalid entries`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("old", FeedKind.Tag, 1, "旧条目"))
        h.dispatch(
            DetailfeedEvent.ReplaceAll(
                listOf(
                    FeedEntry("n1", FeedKind.Chapter, 60, "新章节"),
                    FeedEntry("n2", FeedKind.Tag, 80, "新标签"),
                    FeedEntry("  ", FeedKind.Synopsis, 20, "坏条目"),
                ),
            ),
        )
        assertEquals(2, h.state.accepted)
        assertEquals(1, h.stats.droppedCount)
        assertEquals("n2", h.state.items[0].entry.id)
    }

    @Test
    fun `replace all with empty list returns empty stage`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("x", FeedKind.Tag, 10, "条目"))
        h.dispatch(DetailfeedEvent.ReplaceAll(emptyList()))
        assertEquals(DetailfeedStage.Empty, h.stage)
        assertEquals(0, h.state.items.size)
    }

    @Test
    fun `reset clears flow back to empty`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("a", FeedKind.Tag, 10, "甲"))
        h.dispatch(DetailfeedEvent.AddEntry("b", FeedKind.Tag, 20, "乙"))
        h.dispatch(DetailfeedEvent.Reset)
        assertEquals(DetailfeedStage.Empty, h.stage)
        assertEquals(0, h.state.accepted)
        assertEquals(0, h.state.totalWeight)
    }

    @Test
    fun `rejected entry after valid one leaves valid intact`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("keep", FeedKind.Chapter, 33, "保留"))
        h.dispatch(DetailfeedEvent.AddEntry("", FeedKind.Tag, 50, "丢弃"))
        assertEquals(1, h.state.accepted)
        assertEquals("keep", h.state.items[0].entry.id)
    }

    @Test
    fun `ranks are contiguous from one to count`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("a", FeedKind.Tag, 3, "甲"))
        h.dispatch(DetailfeedEvent.AddEntry("b", FeedKind.Tag, 9, "乙"))
        h.dispatch(DetailfeedEvent.AddEntry("c", FeedKind.Tag, 6, "丙"))
        val ranks = h.state.items.map { it.rank }
        assertEquals(listOf(1, 2, 3), ranks)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("a", FeedKind.Tag, 10, "甲"))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["assembledCount"])
        val emptySnap = DetailfeedStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `reset retains cumulative counters but clears flow`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("keep", FeedKind.Chapter, 33, "保留"))
        h.dispatch(DetailfeedEvent.AddEntry("", FeedKind.Tag, 50, "丢弃"))
        h.dispatch(DetailfeedEvent.Reset)
        assertEquals(1, h.stats.snapshot()["successCount"])
        assertEquals(1, h.stats.snapshot()["rejectedCount"])
        assertEquals(1, h.stats.snapshot()["droppedCount"])
        assertEquals(0, h.state.accepted)
        assertEquals(0, h.state.totalWeight)
    }

    @Test
    fun `mixed batch tallies event success clamped rejected assembled`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("ok1", FeedKind.Tag, 10, "甲"))
        h.dispatch(DetailfeedEvent.AddEntry("low", FeedKind.Tag, -40, "低位"))
        h.dispatch(DetailfeedEvent.AddEntry("", FeedKind.Tag, 50, "丢弃"))
        h.dispatch(DetailfeedEvent.ReplaceAll(listOf(FeedEntry("n1", FeedKind.Chapter, 60, "新章节"))))
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(3, snap["successCount"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["rejectedCount"])
        assertEquals(1, snap["droppedCount"])
        assertEquals(1, snap["assembledCount"])
    }

    @Test
    fun `replace all with clamped entry keeps degraded and clamped count`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.ReplaceAll(listOf(FeedEntry("n1", FeedKind.Tag, 5000, "高位"))))
        assertEquals(DetailfeedStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1000, h.state.items[0].entry.weight)
    }

    @Test
    fun `empty replace batch leaves total weight at zero`() {
        val h = DetailfeedHost()
        h.dispatch(DetailfeedEvent.AddEntry("x", FeedKind.Tag, 10, "条目"))
        h.dispatch(DetailfeedEvent.ReplaceAll(emptyList()))
        assertEquals(0, h.state.totalWeight)
        assertEquals(0, h.state.accepted)
    }
}
