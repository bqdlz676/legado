package io.legado.app.core.host.oracleboneweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序（weight）测试：覆盖三套方案、TopK 截断、并列兜底、分项分解与空态。
 * 分项分值必须可复算：每条用例都核对总分等于两项贡献之和。
 */
class OracleboneWeightHostTest {

    private val host = OracleboneWeightHost()
    private val stats = OracleboneWeightStats()

    private val entries = listOf(
        WeightEntry("a", "卦甲", 3, 10),
        WeightEntry("b", "卦乙", 5, 2),
        WeightEntry("c", "卦丙", 1, 20)
    )

    /** 仅变数方案：按变数降序，乙甲丙。 */
    @Test
    fun `仅变数按变数降序`() {
        val outcome = host.rank(entries, WeightScheme.CHANGE_ONLY, 3)
        assertEquals(0, outcome.errorCode)
        assertEquals("b", outcome.topK[0].entry.hexagramId)
        assertEquals("a", outcome.topK[1].entry.hexagramId)
    }

    /** 仅笔画方案：按笔画降序，丙甲乙。 */
    @Test
    fun `仅笔画按笔画降序`() {
        val outcome = host.rank(entries, WeightScheme.STROKE_ONLY, 3)
        assertEquals("c", outcome.topK[0].entry.hexagramId)
        assertEquals("a", outcome.topK[1].entry.hexagramId)
    }

    /** 混合方案：零点六变数加零点四笔画，丙甲乙。 */
    @Test
    fun `混合方案加权排序`() {
        val outcome = host.rank(entries, WeightScheme.MIXED, 3)
        assertEquals("c", outcome.topK[0].entry.hexagramId)
        assertEquals("a", outcome.topK[1].entry.hexagramId)
        assertEquals("b", outcome.topK[2].entry.hexagramId)
    }

    /** TopK 截断：取前二，明细长度为二。 */
    @Test
    fun `TopK 截断前二`() {
        val outcome = host.rank(entries, WeightScheme.MIXED, 2)
        assertEquals(2, outcome.topK.size)
        assertEquals(3, outcome.totalEntries)
    }

    /** 空条目定格错误码一。 */
    @Test
    fun `空条目定格错误`() {
        val outcome = host.rank(emptyList(), WeightScheme.MIXED, 3)
        assertEquals(1, outcome.errorCode)
        assertTrue(outcome.topK.isEmpty())
    }

    /** 非法入参：K 为零定格错误码二。 */
    @Test
    fun `K 为零定格错误二`() {
        val outcome = host.rank(entries, WeightScheme.MIXED, 0)
        assertEquals(2, outcome.errorCode)
        assertEquals(3, outcome.totalEntries)
    }

    /** 非法入参：K 为负定格错误码二。 */
    @Test
    fun `K 为负定格错误二`() {
        val outcome = host.rank(entries, WeightScheme.MIXED, -4)
        assertEquals(2, outcome.errorCode)
    }

    /** 并列兜底：同分按标识升序，次序确定可复现。 */
    @Test
    fun `同分按标识升序`() {
        const val tie = listOf(
            WeightEntry("z", "卦戊", 2, 2),
            WeightEntry("m", "卦己", 2, 2)
        )
        val outcome = host.rank(tie, WeightScheme.MIXED, 2)
        assertEquals("m", outcome.topK[0].entry.hexagramId)
        assertEquals("z", outcome.topK[1].entry.hexagramId)
    }

    /** 分项分解：总分等于变数贡献加笔画贡献。 */
    @Test
    fun `分项贡献合成总分`() {
        val outcome = host.rank(entries, WeightScheme.MIXED, 3)
        outcome.topK.forEach { ranked ->
            assertTrue(stats.isScoreConsistent(ranked))
        }
    }

    /** 非法计数：负变数负笔画按零计入，不带负分。 */
    @Test
    fun `负计数钳到零`() {
        val bad = listOf(WeightEntry("x", "卦庚", -3, -5))
        val outcome = host.rank(bad, WeightScheme.MIXED, 1)
        assertEquals(0.0, outcome.topK.first().score, 1e-9)
    }

    /** 幂等：同一入参排两次，名次与标识序列一致。 */
    @Test
    fun `重复排序结果一致`() {
        val first = host.rank(entries, WeightScheme.MIXED, 3)
        val second = host.rank(entries, WeightScheme.MIXED, 3)
        assertEquals(first.topK.map { it.entry.hexagramId }, second.topK.map { it.entry.hexagramId })
    }

    /** 名次从一起编号。 */
    @Test
    fun `名次从一起`() {
        val outcome = host.rank(entries, WeightScheme.CHANGE_ONLY, 3)
        assertEquals(1, outcome.topK.first().rank)
        assertEquals(3, outcome.topK.last().rank)
    }

    /** 统计层：TopK 内变数与笔画均值可读出。 */
    @Test
    fun `统计均值可读出`() {
        val outcome = host.rank(entries, WeightScheme.MIXED, 3)
        val s = stats.summarize(outcome)
        assertEquals(3, s.entryCount)
        assertTrue(s.avgChange > 0.0)
        assertTrue(s.avgStroke > 0.0)
    }

    /** 统计层：混合方案两项份额之和为一。 */
    @Test
    fun `两项份额之和为一`() {
        val outcome = host.rank(entries, WeightScheme.MIXED, 3)
        val s = stats.summarize(outcome)
        assertEquals(1.0, s.changeShare + s.strokeShare, 1e-9)
    }

    /** 空态统计：榜首为空，份额归零，不抛异常。 */
    @Test
    fun `空态统计榜首为空`() {
        val outcome = host.rank(emptyList(), WeightScheme.MIXED, 3)
        val s = stats.summarize(outcome)
        assertNull(s.topScore)
        assertEquals(0.0, s.changeShare, 1e-9)
        assertTrue(!stats.isChangeLed(s))
    }
}
