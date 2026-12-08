package io.legado.app.core.host.dictmerge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 多源释义合并单测：逐条对照派单判据，断言均为具体值——改坏优先级 / 去重 / 计数规则即变红。
 */
class DictmergeHostTest {

    private fun host() = DictmergeHost()

    private fun sense(source: String, rank: Int, text: String) =
        SourceSense(source = source, rank = rank, text = text)

    @Test
    fun `priority order wins over input order`() {
        val h = host()
        val r = h.combine(
            listOf(sense("B", 1, "晚春"), sense("A", 0, "春风")),
            1000L,
        )
        assertEquals(listOf("春风", "晚春"), r.merged)
        assertEquals(listOf("A", "B"), r.order)
        assertEquals(2, r.keptCount)
        assertEquals(0, r.droppedCount)
        assertEquals(MergeStage.Ready, h.stage())
    }

    @Test
    fun `duplicate from lower priority source dropped`() {
        val h = host()
        val r = h.combine(
            listOf(sense("A", 0, "释义一"), sense("B", 1, "释义一")),
            1000L,
        )
        assertEquals(1, r.keptCount)
        assertEquals(1, r.droppedCount)
        assertEquals(listOf("释义一"), r.merged)
        assertEquals(MergeStage.Degraded, h.stage())
    }

    @Test
    fun `duplicate within same source dropped`() {
        val h = host()
        val r = h.combine(
            listOf(sense("A", 0, "释义一"), sense("A", 0, "释义一")),
            1000L,
        )
        assertEquals(1, r.keptCount)
        assertEquals(1, r.droppedCount)
    }

    @Test
    fun `source counts reflect kept entries`() {
        val h = host()
        val r = h.combine(
            listOf(sense("A", 0, "释义一"), sense("B", 1, "释义二")),
            1000L,
        )
        assertEquals(1, r.sourceCounts["A"])
        assertEquals(1, r.sourceCounts["B"])
        assertEquals(2, r.sourceCounts.size)
    }

    @Test
    fun `dropped count equals total minus kept`() {
        val h = host()
        val r = h.combine(
            listOf(
                sense("A", 0, "释义一"),
                sense("B", 1, "释义一"),
                sense("C", 2, "释义二"),
            ),
            1000L,
        )
        assertEquals(2, r.keptCount)
        assertEquals(1, r.droppedCount)
        assertEquals(3, r.keptCount + r.droppedCount)
    }

    @Test
    fun `order records sources by first appearance`() {
        val h = host()
        val r = h.combine(
            listOf(sense("C", 2, "释义三"), sense("A", 0, "释义一"), sense("B", 1, "释义二")),
            1000L,
        )
        assertEquals(listOf("A", "B", "C"), r.order)
    }

    @Test
    fun `blank source rejected as invalid`() {
        val h = host()
        val r = h.combine(listOf(sense("  ", 0, "释义一")), 1000L)
        assertEquals(MergeMark.INVALID, r.mark)
        assertEquals(MergeStage.Failed, h.stage())
    }

    @Test
    fun `negative rank rejected as invalid`() {
        val h = host()
        val r = h.combine(listOf(sense("A", -1, "释义一")), 1000L)
        assertEquals(MergeMark.INVALID, r.mark)
        assertEquals(MergeStage.Failed, h.stage())
    }

    @Test
    fun `empty list yields empty`() {
        val h = host()
        val r = h.combine(emptyList(), 1000L)
        assertEquals(MergeMark.EMPTY, r.mark)
        assertEquals(MergeStage.Empty, h.stage())
        assertEquals(0, r.keptCount)
    }

    @Test
    fun `whitespace padded texts count as duplicate`() {
        val h = host()
        val r = h.combine(
            listOf(sense("A", 0, " 释义一 "), sense("B", 1, "释义一")),
            1000L,
        )
        assertEquals(1, r.keptCount)
        assertEquals(1, r.droppedCount)
    }

    @Test
    fun `punctuation wrapped texts count as duplicate`() {
        val h = host()
        val r = h.combine(
            listOf(sense("A", 0, "释义一。"), sense("B", 1, "释义一")),
            1000L,
        )
        assertEquals(1, r.keptCount)
        assertEquals(1, r.droppedCount)
    }

    @Test
    fun `all duplicates keep single entry`() {
        val h = host()
        val r = h.combine(
            listOf(sense("A", 0, "同条"), sense("B", 1, "同条"), sense("C", 2, "同条")),
            1000L,
        )
        assertEquals(1, r.keptCount)
        assertEquals(2, r.droppedCount)
    }

    @Test
    fun `distinct texts all kept`() {
        val h = host()
        val r = h.combine(
            listOf(sense("A", 0, "释义一"), sense("B", 1, "释义二"), sense("C", 2, "释义三")),
            1000L,
        )
        assertEquals(3, r.keptCount)
        assertEquals(0, r.droppedCount)
        assertEquals(MergeStage.Ready, h.stage())
    }

    @Test
    fun `equal rank keeps input order`() {
        val h = host()
        val r = h.combine(
            listOf(sense("A", 0, "先条"), sense("B", 0, "后条")),
            1000L,
        )
        assertEquals(listOf("先条", "后条"), r.merged)
    }

    @Test
    fun `merged text is normalized trimmed`() {
        val h = host()
        val r = h.combine(listOf(sense("A", 0, "  释义一。  ")), 1000L)
        assertEquals("释义一", r.merged[0])
    }

    @Test
    fun `nowMs carried through combine`() {
        val h = host()
        h.combine(listOf(sense("A", 0, "释义一")), 1700000000000L)
        assertEquals(1700000000000L, h.lastNowMs())
    }

    @Test
    fun `stats count combine kept dropped`() {
        val h = host()
        h.combine(listOf(sense("A", 0, "释义一"), sense("B", 1, "释义一")), 1000L)
        h.combine(emptyList(), 1000L)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>（DictmergeStats:33）
        assertEquals(2L, snap["combines"])
        assertEquals(1L, snap["kept"])
        assertEquals(1L, snap["dropped"])
        assertEquals(1L, snap["empty"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.combine(listOf(sense("A", 0, "释义一")), 1000L)
        h.accept(MergeEvent.Reset)
        assertEquals(MergeStage.Empty, h.stage())
        assertTrue(h.state().merged.isEmpty())
    }

    // 对账 · 非法入参登记 invalid，合并次数同样计入 combines。
    @Test
    fun `invalid recorded in stats`() {
        val h = host()
        h.combine(listOf(sense("A", -1, "释义一")), 1000L)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["invalid"])
        assertEquals(1L, snap["combines"])
    }

    // 对账 · 复位只清轨迹，累计合并与保留条数保留。
    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        h.combine(listOf(sense("A", 0, "释义一")), 1000L)
        h.accept(MergeEvent.Reset)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["combines"])
        assertEquals(1L, snap["kept"])
    }
}
