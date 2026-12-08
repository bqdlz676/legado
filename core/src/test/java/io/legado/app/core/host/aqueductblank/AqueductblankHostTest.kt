package io.legado.app.core.host.aqueductblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底测试：六类场景各归一档，safe 字段全有限、非 null、不崩；
 * 另覆盖严重度、建议文案、幂等与混合脏值。
 */
class AqueductblankHostTest {

    private fun reportOf(state: AqueductblankState): AqueductblankReport {
        assertTrue("应为 Ready", state is AqueductblankState.Ready)
        return (state as AqueductblankState.Ready).report
    }

    private fun spec(
        diameter: Double = 1.0,
        depth: Double = 10.0,
        capacity: Double = 20.0,
        rope: Double = 12.0,
        ratio: Double = 0.5
    ) = AqueductblankSpec(diameter, depth, capacity, rope, ratio)

    @Test
    fun `空井归 EmptyWell 档`() {
        val report = reportOf(AqueductblankHost.inspect(spec(ratio = 0.0)))
        assertEquals(AqueductblankScenario.EmptyWell, report.scenario)
    }

    @Test
    fun `零井深归 ZeroDepth 档`() {
        val report = reportOf(AqueductblankHost.inspect(spec(depth = 0.0)))
        assertEquals(AqueductblankScenario.ZeroDepth, report.scenario)
    }

    @Test
    fun `负桶容归 NegativeCapacity 档`() {
        val report = reportOf(AqueductblankHost.inspect(spec(capacity = -5.0)))
        assertEquals(AqueductblankScenario.NegativeCapacity, report.scenario)
    }

    @Test
    fun `全 NaN 归 AllNaN 档且 safe 全有限`() {
        val report = reportOf(
            AqueductblankHost.inspect(
                spec(
                    diameter = Double.NaN,
                    depth = Double.NaN,
                    capacity = Double.NaN,
                    rope = Double.NaN,
                    ratio = Double.NaN
                )
            )
        )
        assertEquals(AqueductblankScenario.AllNaN, report.scenario)
        assertTrue(report.safeDiameterM.isFinite())
        assertTrue(report.safeDepthM.isFinite())
        assertTrue(report.safeCapacityL.isFinite())
        assertTrue(report.safeRopeMarginM.isFinite())
        assertTrue(report.safeRatio.isFinite())
    }

    @Test
    fun `极巨入参归 ExtremeHuge 档且不落无穷`() {
        val report = reportOf(AqueductblankHost.inspect(spec(diameter = Double.MAX_VALUE)))
        assertEquals(AqueductblankScenario.ExtremeHuge, report.scenario)
        assertFalse(report.safeDiameterM.isInfinite())
    }

    @Test
    fun `极微入参归 ExtremeMicro 档`() {
        val report = reportOf(AqueductblankHost.inspect(spec(diameter = 1e-13)))
        assertEquals(AqueductblankScenario.ExtremeMicro, report.scenario)
    }

    @Test
    fun `正常入参归 Ok 档`() {
        val report = reportOf(AqueductblankHost.inspect(spec()))
        assertEquals(AqueductblankScenario.Ok, report.scenario)
    }

    @Test
    fun `六类检查结果均为确定对象非 null`() {
        val scenarios = listOf(
            AqueductblankHost.inspect(spec(ratio = 0.0)),
            AqueductblankHost.inspect(spec(depth = 0.0)),
            AqueductblankHost.inspect(spec(capacity = -1.0)),
            AqueductblankHost.inspect(spec(Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN)),
            AqueductblankHost.inspect(spec(depth = Double.MAX_VALUE)),
            AqueductblankHost.inspect(spec(rope = 1e-13))
        )
        for (state in scenarios) {
            assertTrue(state is AqueductblankState.Ready)
            assertNotNull((state as AqueductblankState.Ready).report)
        }
    }

    @Test
    fun `safe 字段不出现 NaN 或无穷`() {
        val report = reportOf(
            AqueductblankHost.inspect(spec(depth = Double.POSITIVE_INFINITY, capacity = Double.NaN))
        )
        assertTrue(report.safeDepthM.isFinite())
        assertTrue(report.safeCapacityL.isFinite())
        assertTrue(report.safeRatio in 0.0..1.0)
    }

    @Test
    fun `严重度与场景配套`() {
        assertEquals(AqueductblankSeverity.Fatal, reportOf(AqueductblankHost.inspect(spec(
            Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN
        ))).severity)
        assertEquals(AqueductblankSeverity.Error, reportOf(AqueductblankHost.inspect(spec(depth = 0.0))).severity)
        assertEquals(AqueductblankSeverity.Warn, reportOf(AqueductblankHost.inspect(spec(rope = Double.MAX_VALUE))).severity)
        assertEquals(AqueductblankSeverity.Info, reportOf(AqueductblankHost.inspect(spec())).severity)
    }

    @Test
    fun `每档建议文案非空`() {
        val report = reportOf(AqueductblankHost.inspect(spec(capacity = -1.0)))
        assertTrue(report.suggestion.isNotBlank())
    }

    @Test
    fun `同参两次检查报告一致幂等`() {
        val first = reportOf(AqueductblankHost.inspect(spec(capacity = -1.0)))
        val second = reportOf(AqueductblankHost.inspect(spec(capacity = -1.0)))
        assertEquals(first, second)
    }

    @Test
    fun `混合脏值仍返确定对象且不抛异常`() {
        val report = reportOf(
            AqueductblankHost.inspect(spec(diameter = Double.NaN, capacity = -3.0, ratio = 2.0))
        )
        assertTrue(report.safeDiameterM.isFinite())
        assertTrue(report.safeCapacityL == 0.0)
        assertTrue(report.safeRatio in 0.0..1.0)
    }

    @Test
    fun `零井深清洗后 safeDepth 落零`() {
        val report = reportOf(AqueductblankHost.inspect(spec(depth = 0.0)))
        assertEquals(0.0, report.safeDepthM, 1e-9)
    }

    @Test
    fun `极巨入参不产生 NaN 余量`() {
        val report = reportOf(AqueductblankHost.inspect(spec(rope = Double.MAX_VALUE, depth = 10.0)))
        assertTrue(report.safeRopeMarginM.isFinite())
    }

    @Test
    fun `统计件空档与快照一致`() {
        val stats = AqueductblankStats.Empty
        assertEquals(0, stats.inspected)
        assertEquals(stats, stats.snapshot())
    }

    @Test
    fun `五参重载与 spec 入口同口径`() {
        val report = reportOf(AqueductblankHost.inspect(1.0, 10.0, 20.0, 12.0, 0.5))
        assertEquals(AqueductblankScenario.Ok, report.scenario)
        assertEquals(5, report.finiteFields)
    }

    @Test
    fun `场景与严重度标签直读`() {
        assertEquals("正常", AqueductblankHost.labelOf(AqueductblankScenario.Ok))
        assertEquals("全缺测", AqueductblankHost.labelOf(AqueductblankScenario.AllNaN))
        assertEquals("提示", AqueductblankHost.labelOf(AqueductblankSeverity.Info))
        assertEquals("致命", AqueductblankHost.labelOf(AqueductblankSeverity.Fatal))
    }

    @Test
    fun `describe 拼出严重度场景与建议一行成文`() {
        val report = reportOf(AqueductblankHost.inspect(spec()))
        assertEquals("[提示] 正常：入参在界内，可直接进入折算", AqueductblankHost.describe(report))
    }

    @Test
    fun `统计件按场景分栏累计正常与致命`() {
        var stats = AqueductblankStats.Empty
        stats = stats.record(AqueductblankHost.inspect(spec()))
        stats = stats.record(
            AqueductblankHost.inspect(Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(2, stats.inspected)
        assertEquals(1, stats.ok)
        assertEquals(1, stats.allNaN)
        assertEquals(1, stats.fatalCount)
        assertEquals(5, stats.totalFiniteFields)
    }

    private fun assertNotNull(value: Any?) {
        assertTrue("报告对象不应为 null", value != null)
    }
}
