package io.legado.app.core.host.fiberwashweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序纯 JVM 单测：逐条对照派单判据，贡献分解与名次均断言具体值。
 */
class FiberwashweightHostTest {

    private fun host() = FiberwashweightHost()

    private fun rank(
        h: FiberwashweightHost,
        samples: List<FiberSample>,
        topK: Int,
        scheme: WeightScheme = WeightScheme.BALANCED,
        nowMs: Long = 0L,
    ) {
        h.dispatch(WeightEvent.Rank(samples = samples, topK = topK, scheme = scheme, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.EMPTY_LIST, h.state.reason)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.rankedCount)
    }

    @Test
    fun `single sample scores full marks balanced`() {
        val h = host()
        rank(h, listOf(FiberSample("A", 80, 30)), 5)
        assertTrue(h.state.resolved)
        assertEquals(WeightScheme.BALANCED, h.state.scheme)
        assertEquals("均衡", h.state.schemeLabel)
        assertEquals(5, h.state.weightQ)
        assertEquals(5, h.state.weightB)
        assertEquals(1, h.state.totalCount)
        assertEquals(1, h.state.topK)
        val entry = h.state.entries.first()
        assertEquals("A", entry.sampleId)
        assertEquals(1000, entry.score)
        assertEquals(500, entry.grammageShare)
        assertEquals(500, entry.beatingShare)
        assertEquals(1, entry.rank)
    }

    @Test
    fun `two samples rank descending balanced`() {
        val h = host()
        rank(h, listOf(FiberSample("A", 80, 30), FiberSample("B", 60, 20)), 2)
        assertEquals(2, h.state.entries.size)
        val first = h.state.entries[0]
        val second = h.state.entries[1]
        assertEquals("A", first.sampleId)
        assertEquals(1000, first.score)
        assertEquals(500, first.grammageShare)
        assertEquals(500, first.beatingShare)
        assertEquals("B", second.sampleId)
        assertEquals(708, second.score)
        assertEquals(375, second.grammageShare)
        assertEquals(333, second.beatingShare)
        assertEquals(2, second.rank)
    }

    @Test
    fun `grammage first scheme shifts shares`() {
        val h = host()
        rank(h, listOf(FiberSample("A", 80, 30), FiberSample("B", 60, 20)), 2, WeightScheme.GRAMMAGE_FIRST)
        assertEquals("定量优先", h.state.schemeLabel)
        assertEquals(7, h.state.weightQ)
        assertEquals(3, h.state.weightB)
        val first = h.state.entries[0]
        assertEquals(700, first.grammageShare)
        assertEquals(300, first.beatingShare)
        val second = h.state.entries[1]
        assertEquals(525, second.grammageShare)
        assertEquals(199, second.beatingShare)
        assertEquals(724, second.score)
        assertEquals(1, h.stats.firstCount)
    }

    @Test
    fun `topK truncates entries but keeps total count`() {
        val h = host()
        rank(
            h,
            listOf(FiberSample("C", 70, 25), FiberSample("D", 50, 15), FiberSample("E", 40, 10)),
            2,
        )
        assertEquals(3, h.state.totalCount)
        assertEquals(2, h.state.topK)
        assertEquals(2, h.state.entries.size)
        assertEquals(1, h.state.entries[0].rank)
        assertEquals(2, h.state.entries[1].rank)
    }

    @Test
    fun `empty list lands empty stage`() {
        val h = host()
        rank(h, emptyList(), 5)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.EMPTY_LIST, h.state.reason)
        assertEquals("", h.state.messageKey)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(WeightMark.EMPTY_LIST, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative grammage fails`() {
        val h = host()
        rank(h, listOf(FiberSample("A", -1, 30)), 5)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("fiberwashweight-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.stats.negativeCount)
    }

    @Test
    fun `negative beating fails`() {
        val h = host()
        rank(h, listOf(FiberSample("A", 80, -2)), 5)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `blank sample id fails`() {
        val h = host()
        rank(h, listOf(FiberSample("  ", 80, 30)), 5)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.stats.blankIdCount)
    }

    @Test
    fun `topK zero fails`() {
        val h = host()
        rank(h, listOf(FiberSample("A", 80, 30)), 0)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.stats.topKCount)
    }

    @Test
    fun `all zero samples score zero without divide crash`() {
        val h = host()
        rank(h, listOf(FiberSample("Z", 0, 0), FiberSample("Y", 0, 0)), 5)
        assertTrue(h.state.resolved)
        assertEquals(0, h.state.maxGrammage)
        assertEquals(0, h.state.maxBeating)
        assertEquals(0, h.state.entries.first().score)
        assertEquals(2, h.state.entries.size)
    }

    @Test
    fun `reset clears board but keeps stats`() {
        val h = host()
        rank(h, listOf(FiberSample("A", 80, 30)), 5)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.rankedCount)
    }

    @Test
    fun `scheme counts accumulate`() {
        val h = host()
        rank(h, listOf(FiberSample("A", 80, 30)), 5, WeightScheme.BALANCED)
        rank(h, listOf(FiberSample("B", 60, 20)), 5, WeightScheme.GRAMMAGE_FIRST)
        assertEquals(1, h.stats.balancedCount)
        assertEquals(1, h.stats.firstCount)
        assertEquals(2, h.stats.rankedCount)
    }

    @Test
    fun `same input yields same order idempotently`() {
        val first = host()
        rank(first, listOf(FiberSample("A", 80, 30), FiberSample("B", 60, 20)), 2)
        val second = host()
        rank(second, listOf(FiberSample("A", 80, 30), FiberSample("B", 60, 20)), 2)
        assertEquals(first.state.entries.map { it.sampleId }, second.state.entries.map { it.sampleId })
        assertEquals(first.state.entries.map { it.score }, second.state.entries.map { it.score })
    }

    @Test
    fun `tie breaks by sample id ascending`() {
        val h = host()
        rank(h, listOf(FiberSample("X", 50, 50), FiberSample("Y", 50, 50)), 5)
        assertEquals("X", h.state.entries[0].sampleId)
        assertEquals("Y", h.state.entries[1].sampleId)
        assertEquals(1, h.stats.tieCount)
    }

    @Test
    fun `shares sum equals score`() {
        val h = host()
        rank(h, listOf(FiberSample("A", 75, 22), FiberSample("B", 48, 19)), 2)
        h.state.entries.forEach { entry ->
            assertEquals(entry.score, entry.grammageShare + entry.beatingShare)
        }
    }

    @Test
    fun `scheme table exposes two weight pairs`() {
        val h = host()
        val table = h.schemeTable()
        assertEquals(2, table.size)
        assertEquals(WeightScheme.BALANCED, table[0].scheme)
        assertEquals(5, table[0].wQ)
        assertEquals(5, table[0].wB)
        assertEquals(WeightScheme.GRAMMAGE_FIRST, table[1].scheme)
        assertEquals(7, table[1].wQ)
        assertEquals(3, table[1].wB)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        rank(h, listOf(FiberSample("A", 80, 30)), 5)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["rankedCount"])
        assertEquals(1, snap["balancedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["tieCount"])
    }

    @Test
    fun `TopK 超出样数夹取且快照键集合完整`() {
        val h = host()
        rank(h, listOf(FiberSample("C", 70, 25), FiberSample("D", 50, 15)), 99)
        assertEquals(2, h.state.topK)
        assertEquals(2, h.state.entries.size)
        assertEquals(10, h.stats.snapshot().size)
    }

    @Test
    fun `叩解度负值归入负量桶方案表标签齐`() {
        val h = host()
        rank(h, listOf(FiberSample("A", 80, -2)), 5)
        assertEquals(1, h.stats.negativeCount)
        val table = h.schemeTable()
        assertEquals("均衡", table[0].label)
        assertEquals("定量优先", table[1].label)
    }
}
