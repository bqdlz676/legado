package io.legado.app.core.host.slakepitstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 测试口径：JUnit4；覆盖正常温区、四档边界归属（归低阶）、NaN、越界、幂等、空态、分阶计数。

class SlakepitStepHostTest {

    private fun newHost() = SlakepitStepHost()

    @Test
    fun `常温读数落入采石阶`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(20.0)))
        assertTrue(state is SlakepitStepState.Ready)
        assertEquals(SlakepitStep.QUARRY, (state as SlakepitStepState.Ready).result.step)
    }

    @Test
    fun `边界 40 归低阶采石`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(40.0)))
        assertEquals(SlakepitStep.QUARRY, (state as SlakepitStepState.Ready).result.step)
    }

    @Test
    fun `越过 41 进入装窑阶`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(41.0)))
        assertEquals(SlakepitStep.LOADING, (state as SlakepitStepState.Ready).result.step)
    }

    @Test
    fun `边界 200 归低阶装窑`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(200.0)))
        assertEquals(SlakepitStep.LOADING, (state as SlakepitStepState.Ready).result.step)
    }

    @Test
    fun `越过 201 进入点火阶`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(201.0)))
        assertEquals(SlakepitStep.IGNITION, (state as SlakepitStepState.Ready).result.step)
    }

    @Test
    fun `边界 600 归低阶点火`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(600.0)))
        assertEquals(SlakepitStep.IGNITION, (state as SlakepitStepState.Ready).result.step)
    }

    @Test
    fun `越过 601 进入煅烧阶`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(601.0)))
        assertEquals(SlakepitStep.CALCINATION, (state as SlakepitStepState.Ready).result.step)
    }

    @Test
    fun `边界 1000 归低阶煅烧`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(1000.0)))
        assertEquals(SlakepitStep.CALCINATION, (state as SlakepitStepState.Ready).result.step)
    }

    @Test
    fun `越过 1001 进入出灰阶`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(1001.0)))
        assertEquals(SlakepitStep.DISCHARGE, (state as SlakepitStepState.Ready).result.step)
    }

    @Test
    fun `温度为 NaN 归入 InvalidTemperature`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(Double.NaN)))
        assertTrue(state is SlakepitStepState.Failed)
        assertEquals(SlakepitCode.InvalidTemperature, (state as SlakepitStepState.Failed).code)
    }

    @Test
    fun `负温归入 OutOfRange`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(-5.0)))
        assertTrue(state is SlakepitStepState.Failed)
        assertEquals(SlakepitCode.OutOfRange, (state as SlakepitStepState.Failed).code)
    }

    @Test
    fun `超上限温度归入 OutOfRange`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(2500.0)))
        assertTrue(state is SlakepitStepState.Failed)
        assertEquals(SlakepitCode.OutOfRange, (state as SlakepitStepState.Failed).code)
    }

    @Test
    fun `量程下限 0 可用并落入采石阶`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(0.0)))
        assertEquals(SlakepitStep.QUARRY, (state as SlakepitStepState.Ready).result.step)
    }

    @Test
    fun `同一温度重复判定阶位一致（幂等）`() {
        val host = newHost()
        val first = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(700.0)))
        val second = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(700.0)))
        assertEquals(
            (first as SlakepitStepState.Ready).result.step,
            (second as SlakepitStepState.Ready).result.step
        )
    }

    @Test
    fun `复位后回到 Idle 空态`() {
        val host = newHost()
        host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(300.0)))
        val state = host.dispatch(SlakepitStepEvent.Reset)
        assertTrue(state is SlakepitStepState.Idle)
    }

    @Test
    fun `落阶计数按阶位分账`() {
        val host = newHost()
        host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(20.0)))
        host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(150.0)))
        host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(500.0)))
        host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(800.0)))
        host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(1200.0)))
        val snap = host.snapshot()
        assertEquals(1, snap.quarryCount)
        assertEquals(1, snap.loadingCount)
        assertEquals(1, snap.ignitionCount)
        assertEquals(1, snap.calcinationCount)
        assertEquals(1, snap.dischargeCount)
        assertEquals(5, snap.readyCount)
    }

    @Test
    fun `复位后快照回到全零空态`() {
        val host = newHost()
        host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(300.0)))
        host.dispatch(SlakepitStepEvent.Reset)
        assertEquals(SlakepitStepStats.Empty, host.snapshot())
    }

    @Test
    fun `煅烧阶序编号为四且热工分区为保温`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(800.0)))
        val result = (state as SlakepitStepState.Ready).result
        assertEquals(4, result.stageIndex)
        assertEquals(HeatZone.SOAKING, result.heatZone)
    }

    @Test
    fun `阶内位置落在零到一之间`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(300.0)))
        val result = (state as SlakepitStepState.Ready).result
        assertTrue(result.bandPosition >= 0.0)
        assertTrue(result.bandPosition <= 1.0)
    }

    @Test
    fun `出灰阶热工分区为冷却`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(1200.0)))
        val result = (state as SlakepitStepState.Ready).result
        assertEquals(HeatZone.COOLING, result.heatZone)
        assertEquals(180L, result.suggestedHoldMin)
    }

    @Test
    fun `非法读数不抛异常且快照照常可读`() {
        val host = newHost()
        host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(Double.NaN)))
        host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(-1.0)))
        val snap = host.snapshot()
        assertEquals(2, snap.failedCount)
        assertEquals(1, snap.invalidTemperatureCount)
        assertEquals(1, snap.outOfRangeCount)
    }

    // 主路径：量程下限 0.0 等号可用，采石阶温区下界 0、上界 40，停留 0 分钟、负荷 0.55。
    @Test
    fun `量程下限零落采石并带回温区与负荷具体值`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(0.0)))
        val result = (state as SlakepitStepState.Ready).result
        assertEquals(0.0, result.bandLow, 1e-9)
        assertEquals(40.0, result.bandHigh, 1e-9)
        assertEquals(0L, result.suggestedHoldMin)
        assertEquals(0.55, result.fuelLoad, 1e-9)
        assertEquals(0.0, result.bandPosition, 1e-9)
    }

    // 边界：量程上限 2000.0 等号合法，落入出灰阶，不进 OutOfRange。
    @Test
    fun `量程上限两千等号落出灰不越界`() {
        val host = newHost()
        val state = host.dispatch(SlakepitStepEvent.Classify(SlakepitStepSpec(2000.0)))
        val result = (state as SlakepitStepState.Ready).result
        assertEquals(SlakepitStep.DISCHARGE, result.step)
        assertEquals(2000.0, result.bandHigh, 1e-9)
        assertEquals(0, host.snapshot().outOfRangeCount)
    }
}
