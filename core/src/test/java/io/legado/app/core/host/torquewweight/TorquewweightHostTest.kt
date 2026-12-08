package io.legado.app.core.host.torquewweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序宿主测试：覆盖两套方案、TopK、贡献分解、归一化边界、非法入参与空态。
 */
class TorquewweightHostTest {

    private val host = TorquewweightHost()
    private val stats = TorquewweightStats()

    private fun sampleRecords() = listOf(
        WellLiftRecord("A", 0.9, 2.0),
        WellLiftRecord("B", 0.5, 1.0),
        WellLiftRecord("C", 0.2, 5.0)
    )

    @Test
    fun balanced_topOne_isA() {
        // A 出力最高且绳耗居中，均衡方案下综合分第一
        val ranked = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val top = ranked.first { it.isOk }
        assertEquals("A", top.record.id)
        assertEquals(1, top.rank)
    }

    @Test
    fun balanced_ranksOneToThree() {
        // 三条有效记录名次连续为 1、2、3
        val ranked = host.rank(sampleRecords(), WeightScheme.BALANCED, 3).filter { it.isOk }
        assertEquals(3, ranked.size)
        assertEquals(1, ranked[0].rank)
        assertEquals(2, ranked[1].rank)
        assertEquals(3, ranked[2].rank)
    }

    @Test
    fun topK_returnsTwoItems() {
        // TopK=2 只取前两名，第三名不入列
        val top = host.topK(sampleRecords(), WeightScheme.BALANCED, 2)
        assertEquals(2, top.size)
        assertEquals("A", top[0].record.id)
    }

    @Test
    fun decompositionSharesSumToOne() {
        // 两段贡献占比之和为 1，综合分非零口径下禁止除零残差
        val ranked = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val top = ranked.first { it.isOk }
        assertEquals(1.0, top.outputShare + top.ropeShare, 1e-9)
        assertTrue(top.outputShare >= 0.0)
        assertTrue(top.ropeShare >= 0.0)
    }

    @Test
    fun laborSaving_weightsFavorOutput() {
        // 省力优先方案出力权重 0.7、绳耗权重 0.3，权重和恒为 1
        assertEquals(0.7, WeightScheme.LABOR_SAVING.outputWeight, 1e-9)
        assertEquals(0.3, WeightScheme.LABOR_SAVING.ropeWeight, 1e-9)
        assertEquals(1.0, WeightScheme.LABOR_SAVING.weightSum(), 1e-9)
    }

    @Test
    fun laborSaving_ranksAhead() {
        // 两套方案下 A 均居首；省力方案综合分偏向出力高者
        val ranked = host.rank(sampleRecords(), WeightScheme.LABOR_SAVING, 3)
        assertEquals("A", ranked.first { it.isOk }.record.id)
    }

    @Test
    fun invalidOutputRange_error4002() {
        // 出力比超出 0 到 1 记 4002，名次 -1，不参与排序
        val records = listOf(WellLiftRecord("X", 1.5, 2.0))
        val ranked = host.rank(records, WeightScheme.BALANCED, 3)
        assertFalse(ranked[0].isOk)
        assertEquals(4002, ranked[0].errorCode)
        assertEquals(-1, ranked[0].rank)
    }

    @Test
    fun nanRecord_error4001() {
        // 含 NaN 记 4001，归一化阶段之前拦截
        val records = listOf(WellLiftRecord("Y", Double.NaN, 2.0))
        val ranked = host.rank(records, WeightScheme.BALANCED, 3)
        assertEquals(4001, ranked[0].errorCode)
    }

    @Test
    fun negativeRope_error4003() {
        // 绳耗为负记 4003，按残误兜底
        val records = listOf(WellLiftRecord("Z", 0.6, -1.0))
        val ranked = host.rank(records, WeightScheme.BALANCED, 3)
        assertEquals(4003, ranked[0].errorCode)
    }

    @Test
    fun emptyList_safe() {
        // 空清单：排序返回空，统计全零，不抛异常
        val ranked = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertTrue(ranked.isEmpty())
        val summary = stats.empty(WeightScheme.BALANCED)
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.averageScore, 1e-9)
    }

    @Test
    fun zeroRange_normalizesToOne() {
        // 全员两项指标持平：量程为零，归一化取中性满分 1.0，综合分相等
        val records = listOf(
            WellLiftRecord("P", 0.5, 2.0),
            WellLiftRecord("Q", 0.5, 2.0)
        )
        val ranked = host.rank(records, WeightScheme.BALANCED, 3).filter { it.isOk }
        assertEquals(1.0, ranked[0].normOutput, 1e-9)
        assertEquals(1.0, ranked[0].ropeScore, 1e-9)
        assertEquals(ranked[0].score, ranked[1].score, 1e-9)
    }

    @Test
    fun schemeOf_roundTripAndUnknown() {
        // 方案码反查：已知码取回方案，未知码回落均衡方案
        assertEquals(WeightScheme.LABOR_SAVING, host.schemeOf("labor_saving"))
        assertEquals(WeightScheme.BALANCED, host.resolveScheme("no_such_scheme"))
    }

    @Test
    fun lowerRope_winsWhenOutputEqual() {
        // 出力相同条件下绳耗低者综合分靠前
        val records = listOf(
            WellLiftRecord("L", 0.6, 3.0),
            WellLiftRecord("M", 0.6, 1.0)
        )
        val ranked = host.rank(records, WeightScheme.BALANCED, 2).filter { it.isOk }
        assertEquals("M", ranked[0].record.id)
    }

    @Test
    fun rankTwice_isIdempotent() {
        // 幂等：同一清单两次排名，名次与综合分一致
        val first = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val second = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        assertEquals(first.map { it.rank }, second.map { it.rank })
        assertEquals(first.size, second.size)
        first.zip(second).forEach { (a, b) ->
            assertEquals(a.score, b.score, 1e-9)
        }
    }

    @Test
    fun stats_topId_isA() {
        // 统计汇总：榜首标识为 A，有效 3 条
        val ranked = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val summary = stats.summarize(ranked, WeightScheme.BALANCED)
        assertEquals(3, summary.validCount)
        assertEquals("A", summary.topId)
        assertTrue(summary.averageScore > 0.0)
    }

    @Test
    fun standaloneScore_validPositive() {
        // 单条示意分：有效记录综合分为正，非法记录返回 0.0
        val valid = WellLiftRecord("S", 0.8, 1.0)
        assertTrue(host.standaloneScore(valid, WeightScheme.BALANCED) > 0.0)
        val invalid = WellLiftRecord("T", 2.0, 1.0)
        assertEquals(0.0, host.standaloneScore(invalid, WeightScheme.BALANCED), 1e-9)
    }
}
