package io.legado.app.core.host.limekilnform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 测试口径：JUnit4，只用 org.junit.Assert；覆盖正常、边界（0/1/极大/NaN）、
// 非法入参、幂等、空态、统计分账。不依赖平台与外部时钟。

class LimekilnFormHostTest {

    private fun newHost() = LimekilnFormHost()

    @Test
    fun `有效规格进入 Ready 且错误码为 Ok`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 10.0)))
        assertTrue(state is LimekilnFormState.Ready)
        val result = (state as LimekilnFormState.Ready).result
        assertEquals(LimekilnFormCode.Ok, result.code)
    }

    @Test
    fun `容积按圆柱近似 π r 平方 h`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 10.0)))
        val result = (state as LimekilnFormState.Ready).result
        val expected = Math.PI * 1.0 * 1.0 * 4.0
        assertEquals(expected, result.volumeCubicM, 1e-9)
    }

    @Test
    fun `燃料量随窑容按单位容积折比放大`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 10.0)))
        val result = (state as LimekilnFormState.Ready).result
        val expected = result.volumeCubicM * LimekilnFormConst.FUEL_PER_CUBIC_M
        assertEquals(expected, result.fuelTons, 1e-9)
    }

    @Test
    fun `出灰量等于装料量乘出灰率`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 10.0)))
        val result = (state as LimekilnFormState.Ready).result
        assertEquals(10.0 * LimekilnFormConst.YIELD_RATIO, result.outputTons, 1e-9)
    }

    @Test
    fun `窑径为 NaN 归入 InvalidDiameter`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(Double.NaN, 4.0, 10.0)))
        assertTrue(state is LimekilnFormState.Failed)
        assertEquals(LimekilnFormCode.InvalidDiameter, (state as LimekilnFormState.Failed).code)
    }

    @Test
    fun `窑径为零归入 InvalidDiameter 且不触发除零`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(0.0, 4.0, 10.0)))
        assertTrue(state is LimekilnFormState.Failed)
        assertEquals(LimekilnFormCode.InvalidDiameter, (state as LimekilnFormState.Failed).code)
    }

    @Test
    fun `窑径为负归入 InvalidDiameter`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(-1.0, 4.0, 10.0)))
        assertTrue(state is LimekilnFormState.Failed)
        assertEquals(LimekilnFormCode.InvalidDiameter, (state as LimekilnFormState.Failed).code)
    }

    @Test
    fun `窑径超上限归入 InvalidDiameter`() {
        val host = newHost()
        val tooBig = LimekilnFormConst.MAX_DIAMETER_M + 1.0
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(tooBig, 4.0, 10.0)))
        assertTrue(state is LimekilnFormState.Failed)
        assertEquals(LimekilnFormCode.InvalidDiameter, (state as LimekilnFormState.Failed).code)
    }

    @Test
    fun `窑高为 NaN 归入 InvalidHeight`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, Double.NaN, 10.0)))
        assertTrue(state is LimekilnFormState.Failed)
        assertEquals(LimekilnFormCode.InvalidHeight, (state as LimekilnFormState.Failed).code)
    }

    @Test
    fun `窑高为零归入 InvalidHeight`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 0.0, 10.0)))
        assertTrue(state is LimekilnFormState.Failed)
        assertEquals(LimekilnFormCode.InvalidHeight, (state as LimekilnFormState.Failed).code)
    }

    @Test
    fun `窑高为负归入 InvalidHeight`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, -3.0, 10.0)))
        assertTrue(state is LimekilnFormState.Failed)
        assertEquals(LimekilnFormCode.InvalidHeight, (state as LimekilnFormState.Failed).code)
    }

    @Test
    fun `装料量为 NaN 归入 InvalidCharge`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, Double.NaN)))
        assertTrue(state is LimekilnFormState.Failed)
        assertEquals(LimekilnFormCode.InvalidCharge, (state as LimekilnFormState.Failed).code)
    }

    @Test
    fun `装料量超上限归入 InvalidCharge`() {
        val host = newHost()
        val tooMuch = LimekilnFormConst.MAX_CHARGE_TONS + 1.0
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, tooMuch)))
        assertTrue(state is LimekilnFormState.Failed)
        assertEquals(LimekilnFormCode.InvalidCharge, (state as LimekilnFormState.Failed).code)
    }

    @Test
    fun `装料量为负归入 InvalidCharge`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, -2.0)))
        assertTrue(state is LimekilnFormState.Failed)
        assertEquals(LimekilnFormCode.InvalidCharge, (state as LimekilnFormState.Failed).code)
    }

    @Test
    fun `复位后回到 Idle 空态`() {
        val host = newHost()
        host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 10.0)))
        val state = host.dispatch(LimekilnFormEvent.Reset)
        assertTrue(state is LimekilnFormState.Idle)
    }

    @Test
    fun `同一规格重复评估结果一致（幂等）`() {
        val host = newHost()
        val spec = LimekilnFormSpec(2.5, 5.0, 12.0)
        val first = host.dispatch(LimekilnFormEvent.Evaluate(spec)) as LimekilnFormState.Ready
        val second = host.dispatch(LimekilnFormEvent.Evaluate(spec)) as LimekilnFormState.Ready
        assertEquals(first.result.volumeCubicM, second.result.volumeCubicM, 1e-12)
        assertEquals(first.result.fuelTons, second.result.fuelTons, 1e-12)
        assertEquals(first.result.outputTons, second.result.outputTons, 1e-12)
    }

    @Test
    fun `非法入参不抛异常且快照照常可读`() {
        val host = newHost()
        host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(0.0, 0.0, Double.NaN)))
        val snap = host.snapshot()
        assertTrue(snap.failedCount >= 1)
        assertEquals(0, snap.readyCount)
    }

    @Test
    fun `失败计数按错误码分账`() {
        val host = newHost()
        host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(0.0, 4.0, 10.0)))
        host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 0.0, 10.0)))
        host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 99999.0)))
        val snap = host.snapshot()
        assertEquals(1, snap.invalidDiameterCount)
        assertEquals(1, snap.invalidHeightCount)
        assertEquals(1, snap.invalidChargeCount)
        assertEquals(3, snap.failedCount)
    }

    @Test
    fun `单窑周期等于基准加窑高附加`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 10.0)))
        val result = (state as LimekilnFormState.Ready).result
        val expected = LimekilnFormConst.CYCLE_BASE_HOURS +
            4.0 * LimekilnFormConst.CYCLE_HOUR_PER_M
        assertEquals(expected, result.cycleHours, 1e-9)
    }

    @Test
    fun `层数至少为一且单层料厚为窑高除以层数`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 10.0)))
        val result = (state as LimekilnFormState.Ready).result
        assertTrue(result.layers >= 1)
        assertEquals(4.0 / result.layers, result.layerThicknessM, 1e-9)
    }

    @Test
    fun `装填比等于装料除以松方石料`() {
        val host = newHost()
        val state = host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 10.0)))
        val result = (state as LimekilnFormState.Ready).result
        val expected = 10.0 / (result.volumeCubicM * LimekilnFormConst.STONE_BULK_DENSITY)
        assertEquals(expected, result.fillRatio, 1e-9)
    }

    @Test
    fun `边界下限取值可用`() {
        val host = newHost()
        val state = host.dispatch(
            LimekilnFormEvent.Evaluate(
                LimekilnFormSpec(
                    LimekilnFormConst.MIN_DIAMETER_M,
                    LimekilnFormConst.MIN_HEIGHT_M,
                    LimekilnFormConst.MIN_CHARGE_TONS
                )
            )
        )
        assertTrue(state is LimekilnFormState.Ready)
    }

    @Test
    fun `复位后成功失败计数一并清零`() {
        val host = newHost()
        host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 10.0)))
        host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(0.0, 4.0, 10.0)))
        host.dispatch(LimekilnFormEvent.Reset)
        val snap = host.snapshot()
        assertEquals(0, snap.readyCount)
        assertEquals(0, snap.failedCount)
    }

    @Test
    fun `空宿主快照计数全零`() {
        val snap = newHost().snapshot()
        assertEquals(0, snap.readyCount)
        assertEquals(0, snap.invalidDiameterCount)
        assertEquals(0, snap.idealDensityCount)
    }

    @Test
    fun `适中密度计入适中档账目`() {
        val host = newHost()
        host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 10.0)))
        assertEquals(1, host.snapshot().idealDensityCount)
    }

    @Test
    fun `年循环窑次为年工时除单窑周期`() {
        val host = newHost()
        val result = (host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 10.0))) as LimekilnFormState.Ready).result
        val expected = LimekilnFormConst.ANNUAL_AVAILABLE_HOURS / result.cycleHours
        assertEquals(expected, result.annualCycles, 1e-9)
    }

    @Test
    fun `灰渣折量等于装料乘渣率`() {
        val host = newHost()
        val result = (host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 10.0))) as LimekilnFormState.Ready).result
        assertEquals(10.0 * LimekilnFormConst.SLAG_RATIO, result.slagTons, 1e-9)
    }

    @Test
    fun `通风截面为底截面乘孔隙率`() {
        val host = newHost()
        val result = (host.dispatch(LimekilnFormEvent.Evaluate(LimekilnFormSpec(2.0, 4.0, 10.0))) as LimekilnFormState.Ready).result
        val expected = result.baseAreaSqm * LimekilnFormConst.AIR_POROSITY
        assertEquals(expected, result.airSectionSqm, 1e-9)
    }
}
