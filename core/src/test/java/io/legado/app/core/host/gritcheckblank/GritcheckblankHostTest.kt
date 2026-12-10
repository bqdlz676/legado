package io.legado.app.core.host.gritcheckblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GritcheckblankHost 单测：覆盖六种兜底模式、正常态、边界 0/负值/NaN/极巨/极微、
 * 回填安全量契约、幂等、空态汇总与待复核清单。
 */
class GritcheckblankHostTest {

    private val host = GritcheckblankHost()
    private val stats = GritcheckblankStats()

    @Test
    fun `正常输入判 NORMAL 且原值回写不回填`() {
        val outcome = host.resolve(BlankInput(60.0, 12.0, 10.0))
        assertEquals(BlankMode.NORMAL, outcome.mode)
        assertFalse(outcome.recovered)
        assertEquals(60.0, outcome.safeLength, 1e-9)
        assertEquals(12.0, outcome.safeWidth, 1e-9)
        assertEquals(10.0, outcome.safeDiameter, 1e-9)
    }

    @Test
    fun `槽长为零判空碾槽`() {
        val outcome = host.resolve(BlankInput(0.0, 12.0, 10.0))
        assertEquals(BlankMode.EMPTY_TROUGH, outcome.mode)
        assertTrue(outcome.recovered)
    }

    @Test
    fun `负槽长判空碾槽`() {
        val outcome = host.resolve(BlankInput(-8.0, 12.0, 10.0))
        assertEquals(BlankMode.EMPTY_TROUGH, outcome.mode)
    }

    @Test
    fun `槽口宽为零判零槽口`() {
        val outcome = host.resolve(BlankInput(60.0, 0.0, 10.0))
        assertEquals(BlankMode.ZERO_MOUTH, outcome.mode)
        assertTrue(outcome.recovered)
    }

    @Test
    fun `碾轮径为负判负碾轮`() {
        val outcome = host.resolve(BlankInput(60.0, 12.0, -4.0))
        assertEquals(BlankMode.NEGATIVE_ROLLER, outcome.mode)
        assertTrue(outcome.recovered)
    }

    @Test
    fun `三参全 NaN 判全缺参兜底`() {
        val outcome = host.resolve(BlankInput(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankMode.ALL_NAN, outcome.mode)
        assertTrue(outcome.recovered)
    }

    @Test
    fun `单字段 NaN 并入缺参兜底`() {
        val outcome = host.resolve(BlankInput(Double.NaN, 12.0, 10.0))
        assertEquals(BlankMode.ALL_NAN, outcome.mode)
    }

    @Test
    fun `槽长超上限判极巨并钳到上限`() {
        val outcome = host.resolve(BlankInput(400.0, 12.0, 10.0))
        assertEquals(BlankMode.OVERSIZED, outcome.mode)
        assertEquals(BlankLimits.MAX_LENGTH_CM, outcome.safeLength, 1e-9)
    }

    @Test
    fun `槽口宽超上限判极巨并钳到上限`() {
        val outcome = host.resolve(BlankInput(60.0, 100.0, 10.0))
        assertEquals(BlankMode.OVERSIZED, outcome.mode)
        assertEquals(BlankLimits.MAX_WIDTH_CM, outcome.safeWidth, 1e-9)
    }

    @Test
    fun `槽长低于下限判极微并钳到下限`() {
        val outcome = host.resolve(BlankInput(5.0, 12.0, 10.0))
        assertEquals(BlankMode.UNDERSIZED, outcome.mode)
        assertEquals(BlankLimits.MIN_LENGTH_CM, outcome.safeLength, 1e-9)
    }

    @Test
    fun `碾轮径低于下限判极微并钳到下限`() {
        val outcome = host.resolve(BlankInput(60.0, 12.0, 1.0))
        assertEquals(BlankMode.UNDERSIZED, outcome.mode)
        assertEquals(BlankLimits.MIN_DIAMETER_CM, outcome.safeDiameter, 1e-9)
    }

    @Test
    fun `所有兜底结果安全量均为有限正数`() {
        val inputs = listOf(
            BlankInput(0.0, 0.0, -1.0),
            BlankInput(Double.NaN, Double.NaN, Double.NaN),
            BlankInput(400.0, 100.0, 50.0),
            BlankInput(5.0, 1.0, 1.0)
        )
        val outcomes = host.resolveAll(inputs)
        assertEquals(0, stats.unsafeCount(outcomes))
    }

    @Test
    fun `同一输入两次兜底结果幂等相等`() {
        val first = host.resolve(BlankInput(400.0, 12.0, 10.0))
        val second = host.resolve(BlankInput(400.0, 12.0, 10.0))
        assertEquals(first.mode, second.mode)
        assertEquals(first.safeLength, second.safeLength, 1e-9)
        assertEquals(first.safeWidth, second.safeWidth, 1e-9)
        assertEquals(first.safeDiameter, second.safeDiameter, 1e-9)
    }

    @Test
    fun `空批次汇总回全零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(0, summary.recoveredCount)
        assertEquals(0.0, summary.recoveredRate, 1e-9)
        assertEquals(0, summary.reviewCount)
    }

    @Test
    fun `汇总按兜底模式分桶计数`() {
        val outcomes = host.resolveAll(
            listOf(
                BlankInput(60.0, 12.0, 10.0),
                BlankInput(0.0, 12.0, 10.0),
                BlankInput(60.0, 0.0, 10.0)
            )
        )
        val summary = stats.summarize(outcomes)
        assertEquals(3, summary.totalCount)
        assertEquals(1, summary.modeCounts[BlankMode.NORMAL])
        assertEquals(1, summary.modeCounts[BlankMode.EMPTY_TROUGH])
        assertEquals(1, summary.modeCounts[BlankMode.ZERO_MOUTH])
    }

    @Test
    fun `回填率按已回填批次口径计算`() {
        val outcomes = host.resolveAll(
            listOf(
                BlankInput(60.0, 12.0, 10.0),
                BlankInput(-3.0, 12.0, 10.0)
            )
        )
        assertEquals(0.5, stats.summarize(outcomes).recoveredRate, 1e-9)
    }

    @Test
    fun `待复核清单只含非正常态`() {
        val outcomes = host.resolveAll(
            listOf(
                BlankInput(60.0, 12.0, 10.0),
                BlankInput(60.0, 12.0, -5.0)
            )
        )
        val review = stats.reviewList(outcomes)
        assertEquals(1, review.size)
        assertEquals(BlankMode.NEGATIVE_ROLLER, review.first().mode)
    }

    @Test
    fun `正常批次安全量自检条数为零`() {
        val outcomes = host.resolveAll(listOf(BlankInput(60.0, 12.0, 10.0)))
        assertEquals(0, stats.unsafeCount(outcomes))
    }

    @Test
    fun `批量兜底不抛异常且条数守恒`() {
        val inputs = listOf(
            BlankInput(60.0, 12.0, 10.0),
            BlankInput(0.0, 0.0, 0.0),
            BlankInput(Double.NaN, 12.0, 10.0)
        )
        val outcomes = host.resolveAll(inputs)
        assertEquals(inputs.size, outcomes.size)
    }

    @Test
    fun `回填默认值全部落在工艺区间内`() {
        val outcome = host.resolve(BlankInput(0.0, 0.0, -1.0))
        assertTrue(outcome.safeLength in BlankLimits.MIN_LENGTH_CM..BlankLimits.MAX_LENGTH_CM)
        assertTrue(outcome.safeWidth in BlankLimits.MIN_WIDTH_CM..BlankLimits.MAX_WIDTH_CM)
        assertTrue(outcome.safeDiameter in BlankLimits.MIN_DIAMETER_CM..BlankLimits.MAX_DIAMETER_CM)
    }

    // 对账 · 逐字段体检按状态分桶，缺参/零值/欠量各计一。
    @Test
    fun `diagnose counts per field status`() {
        val diagnoses = host.diagnose(BlankInput(Double.NaN, 0.0, 1.0))
        val counts = stats.diagnoseCounts(diagnoses)
        assertEquals(1, counts[FieldStatus.MISSING])
        assertEquals(1, counts[FieldStatus.ZERO])
        assertEquals(1, counts[FieldStatus.UNDER])
        assertEquals(0, counts[FieldStatus.OK])
    }

    // 边界 · 整槽换默认值计一条，正常条不计。
    @Test
    fun `default fallback count separates whole-slot replacement`() {
        val outcomes = host.resolveAll(
            listOf(
                BlankInput(0.0, 12.0, 10.0),
                BlankInput(60.0, 12.0, 10.0)
            )
        )
        assertEquals(1, stats.defaultFallbackCount(outcomes))
    }
}
