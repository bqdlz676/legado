package io.legado.app.core.host.furrowblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底 Host 单测：覆盖六类异常入参、默认回落、不抛异常、幂等、resolved 标记与聚合。
 */
class FurrowBlankHostTest {

    private val host = FurrowBlankHost()

    @Test
    fun `空磨盘识别为 BLANK_DISK`() {
        val outcome = host.resolve(BlankSpec(null, 2.0, 24.0))
        assertEquals(BlankCase.BLANK_DISK, outcome.case)
        assertFalse(outcome.resolved)
    }

    @Test
    fun `零齿深识别为 ZERO_DEPTH`() {
        val outcome = host.resolve(BlankSpec(60.0, 0.0, 24.0))
        assertEquals(BlankCase.ZERO_DEPTH, outcome.case)
    }

    @Test
    fun `负直径识别为 NEG_DIAMETER`() {
        val outcome = host.resolve(BlankSpec(-5.0, 2.0, 24.0))
        assertEquals(BlankCase.NEG_DIAMETER, outcome.case)
    }

    @Test
    fun `参数全 NaN 识别为 ALL_NAN`() {
        val outcome = host.resolve(BlankSpec(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankCase.ALL_NAN, outcome.case)
    }

    @Test
    fun `极巨直径识别为 OVERSIZE`() {
        val outcome = host.resolve(BlankSpec(9999.0, 2.0, 24.0))
        assertEquals(BlankCase.OVERSIZE, outcome.case)
    }

    @Test
    fun `极微直径识别为 UNDERSIZE`() {
        val outcome = host.resolve(BlankSpec(1.0, 2.0, 24.0))
        assertEquals(BlankCase.UNDERSIZE, outcome.case)
    }

    @Test
    fun `正常入参识别为 NORMAL 且 resolved 为真`() {
        val outcome = host.resolve(BlankSpec(60.0, 2.0, 24.0))
        assertEquals(BlankCase.NORMAL, outcome.case)
        assertTrue(outcome.resolved)
    }

    @Test
    fun `空磨盘回落默认盘径`() {
        val outcome = host.resolve(BlankSpec(null, 2.0, 24.0))
        assertEquals(BlankDefaults.DIAMETER_CM, outcome.diameterCm, 1e-9)
    }

    @Test
    fun `零齿深回落默认齿深`() {
        val outcome = host.resolve(BlankSpec(60.0, 0.0, 24.0))
        assertEquals(BlankDefaults.DEPTH_MM, outcome.toothDepthMm, 1e-9)
    }

    @Test
    fun `深度 NaN 不抛异常并回落默认齿深`() {
        val outcome = host.resolve(BlankSpec(60.0, Double.NaN, 24.0))
        assertNotNull(outcome)
        assertEquals(BlankDefaults.DEPTH_MM, outcome.toothDepthMm, 1e-9)
    }

    @Test
    fun `转速缺失回落默认转速`() {
        val outcome = host.resolve(BlankSpec(60.0, 2.0, null))
        assertEquals(BlankDefaults.RPM, outcome.rpm, 1e-9)
    }

    @Test
    fun `同一入参两次解析一致（幂等）`() {
        val spec = BlankSpec(-5.0, 0.0, null)
        assertEquals(host.resolve(spec), host.resolve(spec))
    }

    @Test
    fun `六类案例结果对象全部非空`() {
        val specs = listOf(
            BlankSpec(null, 2.0, 24.0),
            BlankSpec(60.0, 0.0, 24.0),
            BlankSpec(-5.0, 2.0, 24.0),
            BlankSpec(Double.NaN, Double.NaN, Double.NaN),
            BlankSpec(9999.0, 2.0, 24.0),
            BlankSpec(1.0, 2.0, 24.0)
        )
        specs.forEach { assertNotNull(host.resolve(it)) }
    }

    @Test
    fun `异常案例 resolved 标记为假`() {
        val outcome = host.resolve(BlankSpec(9999.0, 2.0, 24.0))
        assertFalse(outcome.resolved)
    }

    @Test
    fun `极巨转速识别为 OVERSIZE`() {
        val outcome = host.resolve(BlankSpec(60.0, 2.0, 9999.0))
        assertEquals(BlankCase.OVERSIZE, outcome.case)
    }

    @Test
    fun `负齿深回落默认齿深不报错`() {
        val outcome = host.resolve(BlankSpec(60.0, -1.0, 24.0))
        assertEquals(BlankDefaults.DEPTH_MM, outcome.toothDepthMm, 1e-9)
    }

    @Test
    fun `聚合器空态计数为零`() {
        val stats = BlankStatsAggregator().summarize()
        assertEquals(0, stats.total)
        assertTrue(stats.countsByCase.isEmpty())
    }

    @Test
    fun `聚合器按案例累计命中条数`() {
        val aggregator = BlankStatsAggregator()
        aggregator.add(host.resolve(BlankSpec(null, 2.0, 24.0)))
        aggregator.add(host.resolve(BlankSpec(60.0, 0.0, 24.0)))
        aggregator.add(host.resolve(BlankSpec(60.0, 2.0, 24.0)))
        val stats = aggregator.summarize()
        assertEquals(3, stats.total)
        assertEquals(1, aggregator.countOf(BlankCase.BLANK_DISK))
        assertEquals(1, aggregator.countOf(BlankCase.ZERO_DEPTH))
        assertEquals(1, stats.resolvedCount)
    }

    @Test
    fun `边界等值入参正常字段报告状态归类`() {
        val lo = host.resolve(BlankSpec(10.0, 0.5, 1.0))
        assertEquals(BlankCase.NORMAL, lo.case)
        val hi = host.resolve(BlankSpec(500.0, 30.0, 300.0))
        assertEquals(BlankCase.NORMAL, hi.case)

        val reports = host.fieldReports(BlankSpec(null, Double.NaN, 0.0))
        assertEquals(FieldState.MISSING, reports[0].state)
        assertEquals(FieldState.NON_FINITE, reports[1].state)
        assertEquals(FieldState.NON_POSITIVE, reports[2].state)
    }

    @Test
    fun `混合批次回落占比字段分布与去重案例清单复算`() {
        val outcomes = host.resolveBatch(
            listOf(
                BlankSpec(60.0, 2.0, 24.0),
                BlankSpec(null, 2.0, 24.0),
                BlankSpec(60.0, 0.0, 24.0),
                BlankSpec(9999.0, 2.0, 24.0)
            )
        )
        val aggregator = BlankStatsAggregator()
        aggregator.addAll(outcomes)
        val stats = aggregator.summarize()
        assertEquals(4, stats.total)
        assertEquals(1, stats.resolvedCount)
        assertEquals(3, stats.fallbackCount)
        assertEquals(0.75, stats.fallbackRatio, 1e-9)
        assertEquals(2, aggregator.fallbackFieldTotal())
        assertEquals(1, aggregator.countOfField(BlankField.DIAMETER))
        assertEquals(1, aggregator.countOfField(BlankField.DEPTH))
        assertEquals(
            listOf(BlankCase.BLANK_DISK, BlankCase.ZERO_DEPTH, BlankCase.OVERSIZE),
            host.fallbackCasesHit(outcomes)
        )
    }
}
