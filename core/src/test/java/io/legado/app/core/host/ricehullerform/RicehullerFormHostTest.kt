package io.legado.app.core.host.ricehullerform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 砻盘形制宿主测试：覆盖正常折算、边界（0/1/极大/NaN）、非法入参、幂等、空态与贴边降级。
 * 断言给具体数值或具体错误码，不做只判 true 的占位断言。
 */
class RicehullerFormHostTest {

    private fun normalSpec(): RicehullerFormSpec = RicehullerFormSpec(
        diameterMm = 600.0,
        layerThicknessMm = 5.0,
        rotationRpm = 600.0
    )

    @Test
    fun `正常参数进入 Ready 态`() {
        val host = RicehullerFormHost()
        val state = host.evaluate(normalSpec())
        assertTrue(state is RicehullerFormState.Ready)
    }

    @Test
    fun `正常参数三项出参均为正`() {
        val host = RicehullerFormHost()
        val state = host.evaluate(normalSpec()) as RicehullerFormState.Ready
        assertTrue(state.outcome.capacityIndex > 1.0)
        assertTrue(state.outcome.batchKg > 0.6)
        assertTrue(state.outcome.powerKw > 0.1)
    }

    @Test
    fun `正常折算错误码为零`() {
        val host = RicehullerFormHost()
        val state = host.evaluate(normalSpec()) as RicehullerFormState.Ready
        assertEquals(RicehullerFormErr.OK.code, state.outcome.errCode)
    }

    @Test
    fun `盘径过小判直径越界`() {
        val host = RicehullerFormHost()
        val state = host.evaluate(RicehullerFormSpec(60.0, 5.0, 600.0))
        assertTrue(state is RicehullerFormState.Failed)
        assertEquals(RicehullerFormErr.ERR_DIAMETER.code, (state as RicehullerFormState.Failed).errCode)
    }

    @Test
    fun `盘径过大判直径越界`() {
        val host = RicehullerFormHost()
        val state = host.evaluate(RicehullerFormSpec(1600.0, 5.0, 600.0))
        assertEquals(RicehullerFormErr.ERR_DIAMETER.code, (state as RicehullerFormState.Failed).errCode)
    }

    @Test
    fun `谷层厚为零判层厚越界`() {
        val host = RicehullerFormHost()
        val state = host.evaluate(RicehullerFormSpec(600.0, 0.0, 600.0))
        assertEquals(RicehullerFormErr.ERR_LAYER.code, (state as RicehullerFormState.Failed).errCode)
    }

    @Test
    fun `谷层厚为负判层厚越界`() {
        val host = RicehullerFormHost()
        val state = host.evaluate(RicehullerFormSpec(600.0, -2.0, 600.0))
        assertEquals(RicehullerFormErr.ERR_LAYER.code, (state as RicehullerFormState.Failed).errCode)
    }

    @Test
    fun `转速为负判转速越界`() {
        val host = RicehullerFormHost()
        val state = host.evaluate(RicehullerFormSpec(600.0, 5.0, -120.0))
        assertEquals(RicehullerFormErr.ERR_RPM.code, (state as RicehullerFormState.Failed).errCode)
    }

    @Test
    fun `单项 NaN 判非数值`() {
        val host = RicehullerFormHost()
        val state = host.evaluate(RicehullerFormSpec(Double.NaN, 5.0, 600.0))
        assertEquals(RicehullerFormErr.ERR_NAN.code, (state as RicehullerFormState.Failed).errCode)
    }

    @Test
    fun `三项全 NaN 判非数值`() {
        val host = RicehullerFormHost()
        val state = host.evaluate(RicehullerFormSpec(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(RicehullerFormErr.ERR_NAN.code, (state as RicehullerFormState.Failed).errCode)
    }

    @Test
    fun `盘径极巨判直径越界且不抛异常`() {
        val host = RicehullerFormHost()
        val state = host.evaluate(RicehullerFormSpec(1.0e9, 5.0, 600.0))
        assertTrue(state is RicehullerFormState.Failed)
        assertEquals(0.0, (host.latest()).batchKg, 0.0)
    }

    @Test
    fun `盘径极微判直径越界`() {
        val host = RicehullerFormHost()
        val state = host.evaluate(RicehullerFormSpec(1.0e-9, 5.0, 600.0))
        assertEquals(RicehullerFormErr.ERR_DIAMETER.code, (state as RicehullerFormState.Failed).errCode)
    }

    @Test
    fun `非法入参退回零值三项`() {
        val host = RicehullerFormHost()
        host.evaluate(RicehullerFormSpec(600.0, 0.0, 600.0))
        val outcome = host.latest()
        assertEquals(0.0, outcome.capacityIndex, 0.0)
        assertEquals(0.0, outcome.batchKg, 0.0)
        assertEquals(0.0, outcome.powerKw, 0.0)
    }

    @Test
    fun `同一参数重复评估结果幂等相等`() {
        val host = RicehullerFormHost()
        val first = host.evaluate(normalSpec()) as RicehullerFormState.Ready
        val second = host.evaluate(normalSpec()) as RicehullerFormState.Ready
        assertEquals(first.outcome.capacityIndex, second.outcome.capacityIndex, 1.0e-12)
        assertEquals(first.outcome.batchKg, second.outcome.batchKg, 1.0e-12)
        assertEquals(first.outcome.powerKw, second.outcome.powerKw, 1.0e-12)
    }

    @Test
    fun `新宿主统计为空态基线`() {
        val host = RicehullerFormHost()
        val stats = host.stats()
        assertEquals(0, stats.samples)
        assertEquals(0, stats.failedSamples)
        assertEquals(0.0, stats.maxCapacityIndex, 0.0)
        assertEquals(RicehullerFormStats.Empty.samples, stats.samples)
    }

    @Test
    fun `复位后计数与累计清零`() {
        val host = RicehullerFormHost()
        host.evaluate(normalSpec())
        host.evaluate(RicehullerFormSpec(60.0, 5.0, 600.0))
        host.reset()
        assertEquals(0, host.stats().samples)
        assertEquals(0.0, host.stats().totalCapacityIndex, 0.0)
    }

    @Test
    fun `贴边参数降为 Degraded`() {
        val host = RicehullerFormHost()
        val state = host.evaluate(RicehullerFormSpec(FORM_DIAMETER_MIN_MM, 5.0, 600.0))
        assertTrue(state is RicehullerFormState.Degraded)
    }

    @Test
    fun `正常参数逐字段报告全部合法`() {
        val host = RicehullerFormHost()
        host.evaluate(normalSpec())
        val report = host.latestReport()
        assertTrue(report.diameterValid)
        assertTrue(report.layerValid)
        assertTrue(report.rpmValid)
    }

    @Test
    fun `越界参数报告标出非法字段`() {
        val host = RicehullerFormHost()
        host.evaluate(RicehullerFormSpec(60.0, 5.0, 600.0))
        val report = host.latestReport()
        assertEquals(false, report.diameterValid)
        assertTrue(report.layerValid)
    }

    @Test
    fun `非法入参全程不抛异常`() {
        val host = RicehullerFormHost()
        var reached = 0
        try {
            host.evaluate(RicehullerFormSpec(Double.NaN, -1.0, 1.0e9))
            reached += 1
        } catch (t: Throwable) {
            reached -= 1
        }
        assertEquals(1, reached)
    }

    @Test
    fun `layer lower bound equals half millimeter stays accepted`() {
        val host = RicehullerFormHost()
        host.evaluate(RicehullerFormSpec(600.0, FORM_LAYER_MIN_MM, 600.0))
        assertEquals(RicehullerFormErr.OK.code, host.latest().errCode)
        assertTrue(host.latestReport().layerValid)
    }

    @Test
    fun `diameter upper bound equals twelve hundred stays accepted`() {
        val host = RicehullerFormHost()
        host.evaluate(RicehullerFormSpec(FORM_DIAMETER_MAX_MM, 5.0, 600.0))
        assertEquals(RicehullerFormErr.OK.code, host.latest().errCode)
        assertTrue(host.latestReport().diameterValid)
    }
}
