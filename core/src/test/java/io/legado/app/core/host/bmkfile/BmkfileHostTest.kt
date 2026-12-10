package io.legado.app.core.host.bmkfile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文件名规划单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BmkfileHostTest {

    private fun host() = BmkfileHost()

    private fun rule(prefix: String, ext: String = "txt", size: Int = 500) =
        BmkfileRule(prefix = prefix, extension = ext, maxLinesPerBatch = size)

    private fun textOf(lineCount: Int): String {
        val builder = StringBuilder()
        for (index in 0 until lineCount) {
            if (index > 0) {
                builder.append('\n')
            }
            builder.append("0|")
            builder.append(index.toString())
            builder.append("|标题")
        }
        return builder.toString()
    }

    @Test
    fun `initial state is empty with placeholder plan`() {
        val h = host()
        assertEquals(BmkfileHostState.Empty, h.hostState)
        assertEquals("", h.state.latest.fileName)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `single batch plan produces file name with date segment`() {
        val h = host()
        h.dispatch(BmkfileEvent.Plan(textOf(3), rule("book"), 100L, 0))
        assertEquals(BmkfileHostState.Ready, h.hostState)
        assertEquals("book-19700101.txt", h.state.latest.fileName)
        assertEquals("19700101", h.state.latest.dateSegment)
        assertFalse(h.state.latest.needBatch)
        assertEquals(1, h.state.latest.batchCount)
    }

    @Test
    fun `blank extension defaults to txt`() {
        val h = host()
        h.dispatch(BmkfileEvent.Plan(textOf(2), rule("note", ext = ""), 200L, 0))
        // 第 3/4 轮 was 为旧主件行为（文件名空），当前实现已修正：扩展名留空归一为默认 txt（BmkfileHost:134-137、:266），文件名 note-19700101.txt
        assertEquals("note-19700101.txt", h.state.latest.fileName)
    }

    @Test
    fun `day index zero maps to epoch date`() {
        val h = host()
        h.dispatch(BmkfileEvent.Plan(textOf(1), rule("a"), 300L, 0))
        assertEquals("19700101", h.state.latest.dateSegment)
    }

    @Test
    fun `over size text needs batch with two batches`() {
        val h = host()
        h.dispatch(BmkfileEvent.Plan(textOf(6), rule("book", size = 5), 700L, 0))
        assertEquals(BmkfileHostState.Degraded, h.hostState)
        assertTrue(h.state.latest.needBatch)
        assertEquals(2, h.state.latest.batchCount)
        assertEquals(5, h.state.latest.batchSize)
    }

    @Test
    fun `batch boundaries align to batch size and total lines`() {
        val h = host()
        h.dispatch(BmkfileEvent.Plan(textOf(6), rule("book", size = 5), 800L, 0))
        // 第 3/4 轮 was 为旧主件行为（边界空），当前实现已修正：6 行 / 批 5 行 → 2 批，边界 [5, 6]，末位对齐总行数（BmkfileHost:77-79、:143-153）
        assertEquals(listOf(5, 6), h.state.latest.boundaries)
        assertEquals(6, h.state.latest.lineCount)
    }

    @Test
    fun `multi batch file name carries first batch suffix`() {
        val h = host()
        h.dispatch(BmkfileEvent.Plan(textOf(12), rule("novel", size = 5), 1000L, 2))
        assertEquals("novel-19700103-1.txt", h.state.latest.fileName)
        assertEquals(3, h.state.latest.batchCount)
    }

    @Test
    fun `blank prefix fails rule validation`() {
        val h = host()
        h.dispatch(BmkfileEvent.Plan(textOf(2), rule("   "), 1100L, 0))
        assertEquals(BmkfileHostState.Failed, h.hostState)
        assertTrue(h.state.latest.invalid)
        assertEquals("file.rule.prefix-blank", h.state.latest.invalidReason)
        assertEquals(1, h.stats.invalidRuleCount)
    }

    @Test
    fun `illegal char in prefix fails rule validation`() {
        val h = host()
        h.dispatch(BmkfileEvent.Plan(textOf(2), rule("book/name"), 1200L, 0))
        assertEquals(BmkfileHostState.Failed, h.hostState)
        assertEquals("file.rule.prefix-illegal", h.state.latest.invalidReason)
    }

    @Test
    fun `zero batch size fails rule validation`() {
        val h = host()
        h.dispatch(BmkfileEvent.Plan(textOf(2), rule("book", size = 0), 1300L, 0))
        assertEquals("file.rule.batch-size", h.state.latest.invalidReason)
    }

    @Test
    fun `extension outside whitelist fails rule validation`() {
        val h = host()
        h.dispatch(BmkfileEvent.Plan(textOf(2), rule("book", ext = "exe"), 1400L, 0))
        assertEquals("file.rule.ext-illegal", h.state.latest.invalidReason)
    }

    @Test
    fun `empty text lands in empty state`() {
        val h = host()
        h.dispatch(BmkfileEvent.Plan("", rule("book"), 1500L, 0))
        assertEquals(BmkfileHostState.Empty, h.hostState)
        assertEquals(1, h.stats.emptyTextCount)
        assertEquals(0, h.state.latest.lineCount)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        h.dispatch(BmkfileEvent.Plan(textOf(2), rule("book"), 1600L, 0))
        h.dispatch(BmkfileEvent.Plan(textOf(12), rule("book", size = 5), 1700L, 0))
        h.dispatch(BmkfileEvent.Reset)
        assertTrue(h.state.history.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.batchPlanCount)
        assertEquals(1, h.stats.resetCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(BmkfileEvent.Plan(textOf(2), rule("book"), 1800L, 0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["plannedCount"])
        assertEquals(0, snap["batchPlanCount"])
        assertEquals(1, snap["singlePlanCount"])
        assertEquals(0, snap["invalidRuleCount"])
        assertEquals(0, snap["emptyTextCount"])
        assertEquals(0, snap["resetCount"])
    }

    @Test
    fun `lastHint 随结论落码覆盖单批分批空文失败`() {
        val ready = host()
        ready.dispatch(BmkfileEvent.Plan(textOf(3), rule("book"), 1900L, 0))
        assertEquals("file.ok", ready.lastHint)

        val batch = host()
        batch.dispatch(BmkfileEvent.Plan(textOf(6), rule("book", size = 5), 1901L, 0))
        assertEquals("file.need-batch", batch.lastHint)

        val empty = host()
        empty.dispatch(BmkfileEvent.Plan("", rule("book"), 1902L, 0))
        assertEquals("file.empty-text", empty.lastHint)

        val failed = host()
        failed.dispatch(BmkfileEvent.Plan(textOf(2), rule("   "), 1903L, 0))
        assertEquals("file.rule.prefix-blank", failed.lastHint)
    }
}
