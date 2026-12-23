package io.legado.app.core.sourcescore

import io.legado.app.core.sourcescore.rank.RankReason
import io.legado.app.core.sourcescore.rank.SourceEntry
import io.legado.app.core.sourcescore.rank.SourceRanker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rank 子包单测（纯 JVM，只用 org.junit）。
 * 覆盖：总分降序、同分源名升序、阈值边界、无名 / 非法分剔除、原因留痕、稳定序、空回执。
 */
class SourceRankerTest {

    private fun entry(name: String, total: Double, completeness: Double = 0.0): SourceEntry =
        SourceEntry(sourceName = name, total = total, success = 0.0, latency = 0.0, completeness = completeness)

    @Test
    fun `入选按总分降序`() {
        val report = SourceRanker.rank(
            listOf(entry("a", 0.3), entry("b", 0.9), entry("c", 0.6)),
            threshold = 0.0,
        )
        assertEquals(listOf("b", "c", "a"), report.accepted.map { it.sourceName })
    }

    @Test
    fun `同分按源名字典序升序`() {
        val report = SourceRanker.rank(listOf(entry("b", 0.8), entry("a", 0.8)), threshold = 0.0)
        assertEquals(listOf("a", "b"), report.accepted.map { it.sourceName })
    }

    @Test
    fun `低于阈值条目剔除并留原因`() {
        val report = SourceRanker.rank(listOf(entry("甲", 0.6), entry("乙", 0.4)), threshold = 0.5)
        assertEquals(1, report.acceptedCount)
        assertEquals(1, report.droppedCount)
        assertEquals(RankReason.BELOW_THRESHOLD, report.dropped.first().reason)
    }

    @Test
    fun `总分等于阈值视为达标`() {
        val report = SourceRanker.rank(listOf(entry("甲", 0.5)), threshold = 0.5)
        assertEquals(1, report.acceptedCount)
        assertTrue(report.dropped.isEmpty())
    }

    @Test
    fun `空白源名剔除`() {
        val report = SourceRanker.rank(listOf(entry("   ", 0.9)), threshold = 0.0)
        assertEquals(RankReason.EMPTY_NAME, report.dropped.first().reason)
        assertEquals(0, report.acceptedCount)
    }

    @Test
    fun `非有限总分剔除为非法分`() {
        val report = SourceRanker.rank(listOf(entry("甲", Double.NaN)), threshold = 0.0)
        assertEquals(RankReason.INVALID_SCORE, report.dropped.first().reason)
        assertEquals(0, report.acceptedCount)
    }

    @Test
    fun `入选源名去除首尾空白`() {
        val report = SourceRanker.rank(listOf(entry("  甲  ", 0.9)), threshold = 0.0)
        assertEquals("甲", report.accepted.first().sourceName)
    }

    @Test
    fun `回执入选剔除计数`() {
        val report = SourceRanker.rank(
            listOf(entry("甲", 0.9), entry("乙", 0.8), entry("   ", 0.7), entry("丙", 0.2)),
            threshold = 0.5,
        )
        assertEquals(2, report.acceptedCount)
        assertEquals(2, report.droppedCount)
    }

    @Test
    fun `剔除原因分组留痕`() {
        val report = SourceRanker.rank(
            listOf(entry("   ", 0.9), entry("丙", 0.2)),
            threshold = 0.5,
        )
        val byReason = report.droppedByReason()
        assertTrue(byReason.containsKey(RankReason.EMPTY_NAME))
        assertTrue(byReason.containsKey(RankReason.BELOW_THRESHOLD))
    }

    @Test
    fun `同名同分保留入参先后`() {
        val first = entry("同名", 0.7, completeness = 0.1)
        val second = entry("同名", 0.7, completeness = 0.2)
        val report = SourceRanker.rank(listOf(first, second), threshold = 0.0)
        assertEquals(0.1, report.accepted.first().completeness, 1e-9)
        assertEquals(0.2, report.accepted.last().completeness, 1e-9)
    }

    @Test
    fun `空输入返回空回执`() {
        val report = SourceRanker.rank(emptyList(), threshold = 0.5)
        assertTrue(report.accepted.isEmpty())
        assertTrue(report.dropped.isEmpty())
        assertTrue(report.droppedByReason().isEmpty())
    }

    @Test
    fun `阈值非有限按零处理`() {
        val report = SourceRanker.rank(listOf(entry("甲", 0.1)), threshold = Double.NaN)
        assertEquals(1, report.acceptedCount)
        assertTrue(report.dropped.isEmpty())
    }
}
