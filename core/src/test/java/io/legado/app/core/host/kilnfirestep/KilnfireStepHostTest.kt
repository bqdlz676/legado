package io.legado.app.core.host.kilnfirestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 测试层：等值归属是本包硬口径，边界温度逐条断言落在哪一段；另覆盖边界校验与序列归并。

class KilnfireStepHostTest {

    private val host = KilnfireStepHost()
    private val defaultB = listOf(300.0, 800.0, 1050.0, 1280.0)

    @Test
    fun `低于首道边界落低温`() {
        assertEquals(KilnfireStage.LOW, host.stageOf(100.0, defaultB))
    }

    @Test
    fun `恰等于首道边界归中温`() {
        assertEquals(KilnfireStage.MID, host.stageOf(300.0, defaultB))
    }

    @Test
    fun `首二道之间落中温`() {
        assertEquals(KilnfireStage.MID, host.stageOf(500.0, defaultB))
    }

    @Test
    fun `恰等于第二道边界归高温`() {
        assertEquals(KilnfireStage.HIGH, host.stageOf(800.0, defaultB))
    }

    @Test
    fun `第二三道之间落高温`() {
        assertEquals(KilnfireStage.HIGH, host.stageOf(900.0, defaultB))
    }

    @Test
    fun `恰等于第三道边界归还原`() {
        assertEquals(KilnfireStage.REDUCTION, host.stageOf(1050.0, defaultB))
    }

    @Test
    fun `第三四道之间落还原`() {
        assertEquals(KilnfireStage.REDUCTION, host.stageOf(1100.0, defaultB))
    }

    @Test
    fun `恰等于末道边界归冷却`() {
        assertEquals(KilnfireStage.COOLING, host.stageOf(1280.0, defaultB))
    }

    @Test
    fun `高于末道边界落冷却`() {
        assertEquals(KilnfireStage.COOLING, host.stageOf(1400.0, defaultB))
    }

    @Test
    fun `边界顺序倒挂回传 BAD_ORDER`() {
        val spec = KilnfireStepSpec(listOf(300.0, 200.0, 1050.0, 1280.0))
        val state = host.evaluate(spec, listOf(500.0))
        assertTrue(state is KilnfireStepState.Failed)
        assertEquals(KilnfireStepCode.BAD_ORDER, (state as KilnfireStepState.Failed).code)
    }

    @Test
    fun `边界含 NaN 回传 BAD_BOUNDARY`() {
        val spec = KilnfireStepSpec(listOf(300.0, Double.NaN, 1050.0, 1280.0))
        val state = host.evaluate(spec, listOf(500.0))
        assertTrue(state is KilnfireStepState.Failed)
        assertEquals(KilnfireStepCode.BAD_BOUNDARY, (state as KilnfireStepState.Failed).code)
    }

    @Test
    fun `边界数量不对回传 BAD_BOUNDARY`() {
        val spec = KilnfireStepSpec(listOf(300.0, 800.0, 1050.0))
        val state = host.evaluate(spec, listOf(500.0))
        assertTrue(state is KilnfireStepState.Failed)
        assertEquals(KilnfireStepCode.BAD_BOUNDARY, (state as KilnfireStepState.Failed).code)
    }

    @Test
    fun `样本序列为空归入 Empty`() {
        val state = host.evaluate(emptyList())
        assertTrue(state is KilnfireStepState.Empty)
    }

    @Test
    fun `样本含 NaN 回传 BAD_SAMPLE`() {
        val state = host.evaluate(listOf(100.0, Double.NaN))
        assertTrue(state is KilnfireStepState.Failed)
        assertEquals(KilnfireStepCode.BAD_SAMPLE, (state as KilnfireStepState.Failed).code)
    }

    @Test
    fun `批量落阶计数逐段对齐`() {
        val state = host.evaluate(listOf(100.0, 300.0, 1400.0))
        val stats = (state as KilnfireStepState.Ready).stats
        assertEquals(1, stats.countLow)
        assertEquals(1, stats.countMid)
        assertEquals(0, stats.countHigh)
        assertEquals(0, stats.countReduction)
        assertEquals(1, stats.countCooling)
    }

    @Test
    fun `相邻阶段切换次数按序列计算`() {
        val state = host.evaluate(listOf(100.0, 300.0, 1400.0))
        val stats = (state as KilnfireStepState.Ready).stats
        assertEquals(2, stats.transitionCount)
    }

    @Test
    fun `样本极值取最低最高温`() {
        val state = host.evaluate(listOf(100.0, 900.0, 1400.0))
        val stats = (state as KilnfireStepState.Ready).stats
        assertEquals(100.0, stats.minTemp, 1e-9)
        assertEquals(1400.0, stats.maxTemp, 1e-9)
    }

    @Test
    fun `同一序列两次归并快照同值幂等`() {
        val samples = listOf(100.0, 500.0, 1100.0)
        val first = host.evaluate(samples)
        val second = host.evaluate(samples)
        assertEquals((first as KilnfireStepState.Ready).stats, (second as KilnfireStepState.Ready).stats)
    }

    @Test
    fun `相邻边界相等退化但不拦截`() {
        val spec = KilnfireStepSpec(listOf(300.0, 300.0, 1050.0, 1280.0))
        val state = host.evaluate(spec, listOf(100.0))
        assertTrue(state is KilnfireStepState.Degraded)
        assertTrue((state as KilnfireStepState.Degraded).note.isNotEmpty())
    }

    @Test
    fun `默认边界四道门与阶段名可取`() {
        val spec = host.defaultSpec()
        assertEquals(4, spec.boundaries.size)
        assertEquals(KilnfireStage.COOLING.label, KilnfireStage.at(4).label)
    }

    @Test
    fun `empty boundary list falls into Empty`() {
        val state = host.evaluate(KilnfireStepSpec(emptyList()), listOf(500.0))
        assertTrue(state is KilnfireStepState.Empty)
    }

    @Test
    fun `infinite sample rejected as bad sample`() {
        val state = host.evaluate(listOf(100.0, Double.POSITIVE_INFINITY))
        assertTrue(state is KilnfireStepState.Failed)
        assertEquals(KilnfireStepCode.BAD_SAMPLE, (state as KilnfireStepState.Failed).code)
    }

    @Test
    fun `stage at lookup and out of range fallback`() {
        assertEquals(KilnfireStage.HIGH, KilnfireStage.at(2))
        assertEquals(KilnfireStage.COOLING, KilnfireStage.at(99))
    }

    @Test
    fun `stats direction out of range and share`() {
        val state = host.evaluate(listOf(100.0, 1400.0))
        val stats = (state as KilnfireStepState.Ready).stats
        assertEquals("升温", stats.directionLabel)
        assertEquals(2, stats.outOfRangeCount)
        assertEquals(50.0, stats.shareLow, 1e-9)
        assertEquals(1, stats.runCount - stats.transitionCount)
    }
}
