package io.legado.app.core.host.compassdialform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CompassDialFormHost 单元测试：几何推算、越界错误码、除零保护、幂等、
 * 空态统计与快照默认值。JUnit4。
 */
class CompassDialFormHostTest {

    private val host = CompassDialFormHost()

    /** 正常件：直径 10 毫米，半径 5，面积 = π × 25。 */
    @Test
    fun computesArea() {
        val result = host.evaluate(CompassDialFormSpec(10.0, 5, 36))
        assertTrue(result.ok)
        assertEquals(kotlin.math.PI * 25.0, result.measure.dialAreaMm2, 1e-9)
    }

    /** 每刻弧长：周长 ÷ 刻度数，直径 10、36 刻时为 10π / 36。 */
    @Test
    fun computesArcPerTick() {
        val result = host.evaluate(CompassDialFormSpec(10.0, 5, 36))
        assertTrue(result.ok)
        val expected = kotlin.math.PI * 10.0 / 36.0
        assertEquals(expected, result.measure.arcPerTickMm, 1e-9)
    }

    /** 字圈环宽：半径 ÷ 圈数，直径 10、5 圈时环宽 1 毫米。 */
    @Test
    fun computesRingWidth() {
        val result = host.evaluate(CompassDialFormSpec(10.0, 5, 36))
        assertTrue(result.ok)
        assertEquals(1.0, result.measure.ringWidthMm, 1e-9)
    }

    /** 边界：盘径为零，构不成圆面，回非正错误码。 */
    @Test
    fun zeroDiameterRejected() {
        val result = host.evaluate(CompassDialFormSpec(0.0, 5, 36))
        assertFalse(result.ok)
        assertEquals(CompassDialFormCode.ERR_DIAMETER_NONPOS.code, result.code)
    }

    /** 非法入参：负盘径回非正错误码，不抛异常。 */
    @Test
    fun negativeDiameterRejected() {
        val result = host.evaluate(CompassDialFormSpec(-4.0, 5, 36))
        assertFalse(result.ok)
        assertEquals(CompassDialFormCode.ERR_DIAMETER_NONPOS.code, result.code)
    }

    /** 非法入参：盘径 NaN 单独收口，不进入几何运算。 */
    @Test
    fun nanDiameterRejected() {
        val result = host.evaluate(CompassDialFormSpec(Double.NaN, 5, 36))
        assertFalse(result.ok)
        assertEquals(CompassDialFormCode.ERR_DIAMETER_NAN.code, result.code)
    }

    /** 非法入参：盘径低于工艺下限（极微件），回落非正错误码。 */
    @Test
    fun subMinDiameterRejected() {
        val result = host.evaluate(
            CompassDialFormSpec(CompassDialFormConstants.MIN_DIAMETER_MM / 2.0, 5, 36)
        )
        assertFalse(result.ok)
        assertEquals(CompassDialFormCode.ERR_DIAMETER_NONPOS.code, result.code)
    }

    /** 非法入参：盘径无穷大收口为 Inf 错误码。 */
    @Test
    fun infiniteDiameterRejected() {
        val result = host.evaluate(CompassDialFormSpec(Double.POSITIVE_INFINITY, 5, 36))
        assertFalse(result.ok)
        assertEquals(CompassDialFormCode.ERR_DIAMETER_INF.code, result.code)
    }

    /** 除零保护：圈数为零在除法之前拦截。 */
    @Test
    fun zeroRingCountRejected() {
        val result = host.evaluate(CompassDialFormSpec(10.0, 0, 36))
        assertFalse(result.ok)
        assertEquals(CompassDialFormCode.ERR_RING_INVALID.code, result.code)
    }

    /** 非法入参：负圈数回圈数非法码。 */
    @Test
    fun negativeRingCountRejected() {
        val result = host.evaluate(CompassDialFormSpec(10.0, -3, 36))
        assertFalse(result.ok)
        assertEquals(CompassDialFormCode.ERR_RING_INVALID.code, result.code)
    }

    /** 除零保护：刻度数为零在弧长除法之前拦截。 */
    @Test
    fun zeroTickCountRejected() {
        val result = host.evaluate(CompassDialFormSpec(10.0, 5, 0))
        assertFalse(result.ok)
        assertEquals(CompassDialFormCode.ERR_TICK_INVALID.code, result.code)
    }

    /** 边界：盘径超上限回极巨件错误码。 */
    @Test
    fun oversizedDiameterRejected() {
        val result = host.evaluate(
            CompassDialFormSpec(CompassDialFormConstants.MAX_DIAMETER_MM + 1.0, 5, 36)
        )
        assertFalse(result.ok)
        assertEquals(CompassDialFormCode.ERR_DIAMETER_TOO_LARGE.code, result.code)
    }

    /** 边界：圈数超上限回圈数过多错误码。 */
    @Test
    fun oversizedRingCountRejected() {
        val result = host.evaluate(
            CompassDialFormSpec(10.0, CompassDialFormConstants.MAX_RING_COUNT + 1, 36)
        )
        assertFalse(result.ok)
        assertEquals(CompassDialFormCode.ERR_RING_TOO_MANY.code, result.code)
    }

    /** 边界：刻度数超上限回刻度过多错误码。 */
    @Test
    fun oversizedTickCountRejected() {
        val result = host.evaluate(
            CompassDialFormSpec(10.0, 5, CompassDialFormConstants.MAX_TICK_COUNT + 1)
        )
        assertFalse(result.ok)
        assertEquals(CompassDialFormCode.ERR_TICK_TOO_MANY.code, result.code)
    }

    /** 幂等：同一入参推算两次，错误码与几何量逐项一致。 */
    @Test
    fun evaluateTwiceIdempotent() {
        val spec = CompassDialFormSpec(12.0, 4, 60)
        assertTrue(host.sameInputTwice(spec))
    }

    /** 空态统计：无提交时成功率与均值全部回落 0.0。 */
    @Test
    fun statsEmptyDefaults() {
        val stats = CompassDialFormStats()
        val snap = stats.snapshot()
        assertTrue(snap.isEmpty())
        assertEquals(0.0, stats.successRate(), 1e-9)
        assertEquals(0.0, stats.averageArea(), 1e-9)
        assertEquals(CompassDialFormStatsSnapshot.Empty, snap)
    }

    /** 派生量：每圈刻度数、字圈占半径比与几何摘要在成功件上可取用。 */
    @Test
    fun derivedHelpersAvailable() {
        val result = host.evaluate(CompassDialFormSpec(10.0, 5, 36))
        assertTrue(result.ok)
        assertEquals(36.0 / 5.0, host.ticksPerRing(result), 1e-9)
        // 依生产件 KDoc：环宽/半径 = (半径÷圈数)/半径 = 1/圈数 = 1/5 = 0.2。
        assertEquals(0.2, host.ringWidthShare(result), 1e-9)
        assertTrue(host.geometrySummary(result).contains("面积"))
    }

    /** 统计：面积极值在多次成功推算间累计。 */
    @Test
    fun statsTrackAreaExtremes() {
        val stats = CompassDialFormStats()
        stats.record(host.evaluate(CompassDialFormSpec(10.0, 5, 36)))
        stats.record(host.evaluate(CompassDialFormSpec(20.0, 4, 60)))
        val small = kotlin.math.PI * 25.0
        val large = kotlin.math.PI * 100.0
        assertEquals(small, stats.minDialArea(), 1e-9)
        assertEquals(large, stats.maxDialArea(), 1e-9)
    }

    /** 统计：成功与失败分别计数，成功率按全量提交为分母。 */
    @Test
    fun statsRecordsSuccessAndError() {
        val stats = CompassDialFormStats()
        stats.record(host.evaluate(CompassDialFormSpec(10.0, 5, 36)))
        stats.record(host.evaluate(CompassDialFormSpec(0.0, 5, 36)))
        val snap = stats.snapshot()
        assertEquals(2, snap.submissions)
        assertEquals(1, snap.successCount)
        assertEquals(1, snap.errorCount)
        assertEquals(0.5, snap.successRate, 1e-9)
    }
}
