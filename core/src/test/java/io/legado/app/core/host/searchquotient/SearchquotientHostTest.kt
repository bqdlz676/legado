package io.legado.app.core.host.searchquotient

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** searchquotient 搜索质量指标纯 JVM 单测；纯函数入参，断言均为具体值。 */
class SearchquotientHostTest {

    private fun seededHost(hits: Int, total: Int, rank: Int?): SearchquotientHost {
        val host = SearchquotientHost()
        host.accept(QuotientEvent.DataReady(QuotientInput(hits = hits, total = total, rank = rank)))
        return host
    }

    @Test
    fun `ready input computes recall and reciprocal rank`() {
        val host = seededHost(3, 10, 1)
        val result = host.accept(QuotientEvent.Compile)
        assertEquals(QuotientMark.Ok, result.mark)
        assertEquals(QuotientStage.Ready, host.stage())
        assertEquals(0.3f, result.summary.recall, 1e-6f)
        assertEquals(1f, result.summary.reciprocalRank, 1e-6f)
    }

    @Test
    fun `rank two gives reciprocal rank half`() {
        val summary = seededHost(2, 8, 2).accept(QuotientEvent.Compile).summary
        assertEquals(0.25f, summary.recall, 1e-6f)
        assertEquals(0.5f, summary.reciprocalRank, 1e-6f)
    }

    @Test
    fun `recall of one over two is half`() {
        val summary = seededHost(1, 2, 3).accept(QuotientEvent.Compile).summary
        assertEquals(0.5f, summary.recall, 1e-6f)
        assertEquals(1f / 3f, summary.reciprocalRank, 1e-6f)
    }

    @Test
    fun `zero total goes to empty stage`() {
        val host = seededHost(0, 0, null)
        val result = host.accept(QuotientEvent.Compile)
        assertEquals(QuotientMark.EmptySource, result.mark)
        assertEquals(QuotientStage.Empty, host.stage())
        assertEquals(0f, result.summary.recall, 1e-6f)
    }

    @Test
    fun `negative hits fail`() {
        val host = seededHost(-1, 10, 1)
        val result = host.accept(QuotientEvent.Compile)
        assertEquals(QuotientMark.Invalid, result.mark)
        assertEquals(QuotientStage.Failed, host.stage())
    }

    @Test
    fun `negative total fails`() {
        val host = seededHost(1, -5, 1)
        val result = host.accept(QuotientEvent.Compile)
        assertEquals(QuotientMark.Invalid, result.mark)
        assertEquals(QuotientStage.Failed, host.stage())
    }

    @Test
    fun `missing rank degrades with zero reciprocal`() {
        val host = seededHost(4, 10, null)
        val result = host.accept(QuotientEvent.Compile)
        assertEquals(QuotientMark.Degraded, result.mark)
        assertEquals(QuotientStage.Degraded, host.stage())
        assertEquals(0.4f, result.summary.recall, 1e-6f)
        assertEquals(0f, result.summary.reciprocalRank, 1e-6f)
    }

    @Test
    fun `rank zero is out of range and degrades`() {
        val host = seededHost(2, 10, 0)
        val result = host.accept(QuotientEvent.Compile)
        assertEquals(QuotientMark.Degraded, result.mark)
        assertEquals(0f, result.summary.reciprocalRank, 1e-6f)
    }

    @Test
    fun `hits exceeding total degrades`() {
        val host = seededHost(12, 10, 1)
        val result = host.accept(QuotientEvent.Compile)
        assertEquals(QuotientMark.Degraded, result.mark)
        assertTrue(result.summary.recall > 1f)
    }

    @Test
    fun `reset clears summary`() {
        val host = seededHost(3, 10, 1)
        host.accept(QuotientEvent.Compile)
        host.accept(QuotientEvent.Reset)
        assertEquals(0f, host.summary().recall, 1e-6f)
        assertEquals(QuotientStage.Empty, host.stage())
    }

    @Test
    fun `stats bucket counts`() {
        val host = seededHost(4, 10, null)
        host.accept(QuotientEvent.Compile)
        val s = host.stats().snapshot()
        assertEquals(1, s["computed"])
        assertEquals(1, s["missingRank"])
        assertEquals(0, s["invalid"])
    }

    @Test
    fun `evaluate guards zero total without crash`() {
        val summary = SearchquotientHost().evaluate(QuotientInput(hits = 5, total = 0, rank = 2))
        assertEquals(0f, summary.recall, 1e-6f)
        assertEquals(0.5f, summary.reciprocalRank, 1e-6f)
    }

    @Test
    fun `full recall is one`() {
        val summary = seededHost(10, 10, 1).accept(QuotientEvent.Compile).summary
        assertEquals(1f, summary.recall, 1e-6f)
    }

    // 主路径：evaluate 直调，召回 3/10 为 0.3，首条位次倒数为 1.0。
    @Test
    fun `evaluate direct computes recall and reciprocal`() {
        val summary = SearchquotientHost().evaluate(QuotientInput(hits = 3, total = 10, rank = 1))
        assertEquals(0.3f, summary.recall, 1e-6f)
        assertEquals(1f, summary.reciprocalRank, 1e-6f)
    }

    // 边界：位次为负不成立，倒数排名记 0。
    @Test
    fun `negative rank guards reciprocal to zero`() {
        val summary = SearchquotientHost().evaluate(QuotientInput(hits = 2, total = 8, rank = -1))
        assertEquals(0f, summary.reciprocalRank, 1e-6f)
    }
}
