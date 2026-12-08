package io.legado.app.core.host.dancesleeveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DanceSleeveFormHost 单元测试：正常换算、边界（0/1/极大/NaN）、非法入参、
 * 幂等、空态统计、错误码归属。JUnit4。
 */
class DanceSleeveFormHostTest {

    private val host = DanceSleeveFormHost()
    private val stats = DanceSleeveFormStats()

    /** 正常输入：直立步姿，倾角 0，弧长为 0，半径等于袖长加半步。 */
    @Test
    fun normalUpright() {
        val out = host.evaluate(100.0, 0.0, 40.0)
        assertTrue(out.ok)
        assertEquals(0.0, out.arcLength, 1.0E-9)
        assertEquals(120.0, out.radius, 1.0E-9)
        assertTrue(out.followDelay >= 0.15)
    }

    /** 前倾 45 度：弧长 = 袖长 × 弧度，半径取水平投影。 */
    @Test
    fun normalTiltFortyFive() {
        val out = host.evaluate(100.0, 45.0, 20.0)
        assertTrue(out.ok)
        val rad = Math.PI / 4.0
        assertEquals(100.0 * rad, out.arcLength, 1.0E-9)
        assertEquals(100.0 * Math.cos(rad) + 10.0, out.radius, 1.0E-9)
    }

    /** 袖长 1 厘米：下界附近的极小正值仍有效。 */
    @Test
    fun tinySleeveOne() {
        val out = host.evaluate(1.0, 10.0, 1.0)
        assertTrue(out.ok)
        assertTrue(out.radius > 0.0)
    }

    /** 袖长 0：命中袖长非法，几何量回落为 0。 */
    @Test
    fun zeroSleeveRejected() {
        val out = host.evaluate(0.0, 0.0, 0.0)
        assertFalse(out.ok)
        assertEquals(DanceSleeveFormCode.ERR_SLEEVE, out.code)
        assertEquals(0.0, out.arcLength, 1.0E-9)
    }

    /** 负袖长：同样判袖长非法，不抛异常。 */
    @Test
    fun negativeSleeveRejected() {
        val out = host.evaluate(-10.0, 0.0, 0.0)
        assertFalse(out.ok)
        assertEquals(DanceSleeveFormCode.ERR_SLEEVE, out.code)
    }

    /** 袖长 NaN：缺失值走错误码，不传播 NaN。 */
    @Test
    fun nanSleeveRejected() {
        val out = host.evaluate(Double.NaN, 0.0, 0.0)
        assertFalse(out.ok)
        assertEquals(DanceSleeveFormCode.ERR_SLEEVE, out.code)
    }

    /** 倾角下界 -90：闭区间内有效。 */
    @Test
    fun tiltLowerBoundaryAccepted() {
        val out = host.evaluate(100.0, -90.0, 0.0)
        assertTrue(out.ok)
    }

    /** 倾角上界 90：闭区间内有效。 */
    @Test
    fun tiltUpperBoundaryAccepted() {
        val out = host.evaluate(100.0, 90.0, 0.0)
        assertTrue(out.ok)
    }

    /** 倾角越出上界 90.1：判倾角非法。 */
    @Test
    fun tiltAboveUpperRejected() {
        val out = host.evaluate(100.0, 90.1, 0.0)
        assertFalse(out.ok)
        assertEquals(DanceSleeveFormCode.ERR_TILT, out.code)
    }

    /** 倾角越出下界 -90.1：判倾角非法。 */
    @Test
    fun tiltBelowLowerRejected() {
        val out = host.evaluate(100.0, -90.1, 0.0)
        assertFalse(out.ok)
        assertEquals(DanceSleeveFormCode.ERR_TILT, out.code)
    }

    /** 倾角 NaN：判倾角非法。 */
    @Test
    fun nanTiltRejected() {
        val out = host.evaluate(100.0, Double.NaN, 0.0)
        assertFalse(out.ok)
        assertEquals(DanceSleeveFormCode.ERR_TILT, out.code)
    }

    /** 负步距：判步距非法。 */
    @Test
    fun negativeStepRejected() {
        val out = host.evaluate(100.0, 0.0, -5.0)
        assertFalse(out.ok)
        assertEquals(DanceSleeveFormCode.ERR_STEP, out.code)
    }

    /** 步距 NaN：判步距非法。 */
    @Test
    fun nanStepRejected() {
        val out = host.evaluate(100.0, 0.0, Double.NaN)
        assertFalse(out.ok)
        assertEquals(DanceSleeveFormCode.ERR_STEP, out.code)
    }

    /** 极巨袖长：拦截为 ERR_EXTREME，不参与三角运算。 */
    @Test
    fun extremeSleeveRejected() {
        val out = host.evaluate(2.0E9, 0.0, 0.0)
        assertFalse(out.ok)
        assertEquals(DanceSleeveFormCode.ERR_EXTREME, out.code)
    }

    /** 极巨倾角：同样走极巨拦截。 */
    @Test
    fun extremeTiltRejected() {
        val out = host.evaluate(100.0, 1.5E9, 0.0)
        assertFalse(out.ok)
        assertEquals(DanceSleeveFormCode.ERR_EXTREME, out.code)
    }

    /** 幂等：同一输入连算两次，结果逐项相等。 */
    @Test
    fun evaluateIdempotent() {
        val a = host.evaluate(80.0, 30.0, 25.0)
        val b = host.evaluate(80.0, 30.0, 25.0)
        assertEquals(a.code, b.code)
        assertEquals(a.arcLength, b.arcLength, 1.0E-12)
        assertEquals(a.radius, b.radius, 1.0E-12)
        assertEquals(a.followDelay, b.followDelay, 1.0E-12)
    }

    /** 批量入口：顺序保持，单条失败不牵连其余条目。 */
    @Test
    fun evaluateAllIsolatesFailure() {
        val inputs = listOf(
            DanceSleeveFormInput(100.0, 0.0, 20.0),
            DanceSleeveFormInput(-1.0, 0.0, 20.0),
            DanceSleeveFormInput(90.0, 20.0, 30.0)
        )
        val outs = host.evaluateAll(inputs)
        assertEquals(3, outs.size)
        assertTrue(outs[0].ok)
        assertFalse(outs[1].ok)
        assertTrue(outs[2].ok)
    }

    /** 空批次统计：全零确定对象，不抛、不 null。 */
    @Test
    fun emptySummaryIsZeroed() {
        val s = stats.summarize(emptyList())
        assertTrue(s.isEmpty)
        assertEquals(0, s.total)
        assertEquals(0.0, s.avgArcLength, 1.0E-12)
        assertEquals(0.0, s.validRatio, 1.0E-12)
    }

    /** 统计占比与错误码分桶：有效/无效分别入账。 */
    @Test
    fun summaryBucketsValidAndInvalid() {
        val outs = listOf(
            host.evaluate(100.0, 0.0, 20.0),
            host.evaluate(0.0, 0.0, 20.0),
            host.evaluate(80.0, 15.0, 10.0)
        )
        val s = stats.summarize(outs)
        assertEquals(3, s.total)
        assertEquals(2, s.validCount)
        assertEquals(1, s.invalidCount)
        assertEquals(2.0 / 3.0, s.validRatio, 1.0E-12)
        assertEquals(1, s.byCode[DanceSleeveFormCode.ERR_SLEEVE])
    }

    /** 兜底输入：fallback 直立舞姿必须可算且有效。 */
    @Test
    fun fallbackInputEvaluatesOk() {
        val out = host.evaluate(host.fallbackInput())
        assertTrue(out.ok)
    }

    /** 无效输出 sanitized：几何量清零，错误码保留。 */
    @Test
    fun sanitizeZerosGeometry() {
        val bad = host.evaluate(-1.0, 0.0, 0.0)
        val fixed = bad.sanitized()
        assertFalse(fixed.ok)
        assertEquals(0.0, fixed.arcLength, 1.0E-12)
        assertEquals(0.0, fixed.radius, 1.0E-12)
        assertEquals(0.0, fixed.followDelay, 1.0E-12)
    }

    /** 档位归类：半径与延迟分别落入小/中/大档。 */
    @Test
    fun bandsClassifyRadiusAndDelay() {
        assertEquals("无迹", stats.radiusBand(0.0))
        assertEquals("小袖", stats.radiusBand(30.0))
        assertEquals("中袖", stats.radiusBand(90.0))
        assertEquals("大袖", stats.radiusBand(160.0))
        assertEquals("轻滞后", stats.delayBand(0.3))
        assertEquals("重滞后", stats.delayBand(1.6))
    }

    /** 错误码释义查表：已知码有中文释义，未知码回落通用文案。 */
    @Test
    fun explainKnownAndUnknownCode() {
        assertEquals("有效", host.explain(DanceSleeveFormCode.OK))
        assertEquals("极巨值拦截", host.explain(DanceSleeveFormCode.ERR_EXTREME))
        assertEquals("未知错误码", host.explain(999))
    }

    /** 预设换算：垂袖直立弧长为零、半径等于袖长加半步；三预设全有效。 */
    @Test
    fun presetsEvaluateAllValid() {
        val presetOut = host.evaluatePreset(DanceSleevePreset.HANG)
        assertTrue(presetOut.ok)
        assertEquals(0.0, presetOut.arcLength, 1.0E-9)
        assertEquals(110.0, presetOut.radius, 1.0E-9)
        val all = host.evaluatePresets()
        assertEquals(3, all.size)
        assertTrue(all.all { it.ok })
    }

    /** 预设按名反查：未知名回落垂袖，调用方拿不到 null。 */
    @Test
    fun presetByNameFallsBackToHang() {
        assertEquals(DanceSleevePreset.HANG, DanceSleevePreset.byName("HANG"))
        assertEquals(DanceSleevePreset.HANG, DanceSleevePreset.byName("no_such"))
    }

    /** 同一条舞姿自比：偏差幅度为零，判同姿。 */
    @Test
    fun compareIdenticalGivesZeroMagnitude() {
        val a = host.evaluate(100.0, 0.0, 40.0)
        val delta = host.compare(a, a)
        assertEquals(0.0, delta.magnitude, 1.0E-9)
        assertEquals("同姿", host.deltaBand(delta))
    }

    /** 偏差档位阈值：30 小变势、70 中变势、150 大变势。 */
    @Test
    fun deltaBandThresholds() {
        assertEquals("小变势", host.deltaBand(DanceSleeveFormDelta(0.0, 0.0, 0.0, 30.0)))
        assertEquals("中变势", host.deltaBand(DanceSleeveFormDelta(0.0, 0.0, 0.0, 70.0)))
        assertEquals("大变势", host.deltaBand(DanceSleeveFormDelta(0.0, 0.0, 0.0, 150.0)))
    }

    /** 可展示判定：有效条目真，无效条目假。 */
    @Test
    fun presentableFiltersInvalid() {
        assertTrue(stats.presentable(host.evaluate(100.0, 0.0, 20.0)))
        assertFalse(stats.presentable(host.evaluate(0.0, 0.0, 20.0)))
    }

    /** 分桶只计有效条目：110 半径落中袖，0.15 延迟落轻滞后。 */
    @Test
    fun bandBucketsCountValidOnly() {
        val outs = listOf(host.evaluate(100.0, 0.0, 20.0))
        assertEquals(1, stats.radiusBands(outs)["中袖"])
        assertEquals(1, stats.delayBands(outs)["轻滞后"])
    }

    /** 最滞后条目：返回延迟最大的有效结果。 */
    @Test
    fun slowestReturnsMaxDelay() {
        val a = host.evaluate(100.0, 0.0, 40.0)
        val b = host.evaluate(100.0, 45.0, 20.0)
        assertEquals(b, stats.slowest(listOf(a, b)))
    }

    /** 汇总极值与延迟合计：两条全有效，最大半径 120，延迟合计约 3.667。 */
    @Test
    fun summaryMaxRadiusDelayAndAllValid() {
        val outs = listOf(host.evaluate(100.0, 0.0, 40.0), host.evaluate(100.0, 45.0, 20.0))
        val s = stats.summarize(outs)
        assertTrue(s.allValid)
        assertEquals(120.0, s.maxRadius, 1.0E-9)
        // 延迟合计 = 0.15（倾角 0）+（0.15 + 100·sin45°/21）= 3.6671751485073685（Model:165-169）
        assertEquals(3.6671751485073685, s.totalFollowDelay, 1.0E-9)
    }
}
