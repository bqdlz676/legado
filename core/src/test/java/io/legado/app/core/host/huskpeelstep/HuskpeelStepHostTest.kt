package io.legado.app.core.host.huskpeelstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 碾米分阶宿主测试：覆盖五道工序落阶、四档精度归属、边界等值判定、非法入参与幂等空态。
 * 边界归高阶的约定在第 6–12 条逐条断言具体工序与档位。
 */
class HuskpeelStepHostTest {

    private fun compliantSpec(whiteness: Double = 90.0): HuskpeelStepSpec = HuskpeelStepSpec(
        moisturePct = 12.0,
        hullingRate = 90.0,
        branResiduePct = 3.0,
        whitenessPct = whiteness,
        uniformityPct = 88.0
    )

    @Test
    fun `五项达标落入分级阶`() {
        val host = HuskpeelStepHost()
        val state = host.resolve(compliantSpec())
        assertTrue(state is HuskpeelStepState.Ready)
        assertEquals(HuskpeelStage.GRADING, (state as HuskpeelStepState.Ready).outcome.stage)
    }

    @Test
    fun `水分超标回晒谷阶`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec().copy(moisturePct = 16.0)
        val outcome = (host.resolve(spec) as HuskpeelStepState.Ready).outcome
        assertEquals(HuskpeelStage.SUNDRYING, outcome.stage)
    }

    @Test
    fun `脱壳率不足回砻谷阶`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec().copy(hullingRate = 70.0)
        val outcome = (host.resolve(spec) as HuskpeelStepState.Ready).outcome
        assertEquals(HuskpeelStage.HULLING, outcome.stage)
    }

    @Test
    fun `糠残留偏高回筛糠阶`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec().copy(branResiduePct = 8.0)
        val outcome = (host.resolve(spec) as HuskpeelStepState.Ready).outcome
        assertEquals(HuskpeelStage.BRAN_SIEVING, outcome.stage)
    }

    @Test
    fun `白度不足回碾白阶`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec(whiteness = 70.0)
        val outcome = (host.resolve(spec) as HuskpeelStepState.Ready).outcome
        assertEquals(HuskpeelStage.WHITENING, outcome.stage)
    }

    @Test
    fun `水分恰为边界不回晒`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec().copy(moisturePct = MOISTURE_BOUND)
        val outcome = (host.resolve(spec) as HuskpeelStepState.Ready).outcome
        assertEquals(HuskpeelStage.GRADING, outcome.stage)
    }

    @Test
    fun `脱壳率恰为边界不回砻`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec().copy(hullingRate = HULLING_BOUND)
        val outcome = (host.resolve(spec) as HuskpeelStepState.Ready).outcome
        assertEquals(HuskpeelStage.GRADING, outcome.stage)
    }

    @Test
    fun `糠残留恰为边界不回筛`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec().copy(branResiduePct = BRAN_BOUND)
        val outcome = (host.resolve(spec) as HuskpeelStepState.Ready).outcome
        assertEquals(HuskpeelStage.GRADING, outcome.stage)
    }

    @Test
    fun `白度恰为碾白边界不回碾`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec(whiteness = WHITENESS_BOUND)
        val outcome = (host.resolve(spec) as HuskpeelStepState.Ready).outcome
        assertEquals(HuskpeelStage.GRADING, outcome.stage)
    }

    @Test
    fun `白度 10 归入糙米档`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec(whiteness = TIER_BROWN_LOW)
        val state = host.resolve(spec)
        val outcome = (state as HuskpeelStepState.Degraded).outcome
        assertEquals(HuskpeelTier.TIER_BROWN, outcome.tier)
        assertTrue(outcome.boundaryHit)
    }

    @Test
    fun `白度 40 归入碾白档`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec(whiteness = TIER_WHITE_LOW)
        val outcome = (host.resolve(spec) as HuskpeelStepState.Degraded).outcome
        assertEquals(HuskpeelTier.TIER_WHITE, outcome.tier)
    }

    @Test
    fun `白度 75 归入精米档`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec(whiteness = TIER_POLISHED_LOW)
        val outcome = (host.resolve(spec) as HuskpeelStepState.Degraded).outcome
        assertEquals(HuskpeelTier.TIER_POLISHED, outcome.tier)
    }

    @Test
    fun `白度低于 10 为未脱壳档`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec(whiteness = 4.0)
        val outcome = (host.resolve(spec) as HuskpeelStepState.Ready).outcome
        assertEquals(HuskpeelTier.TIER_UNHULLED, outcome.tier)
    }

    @Test
    fun `参数含 NaN 判非数值`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec().copy(whitenessPct = Double.NaN)
        val state = host.resolve(spec)
        assertEquals(HuskpeelStepErr.ERR_NAN.code, (state as HuskpeelStepState.Failed).errCode)
    }

    @Test
    fun `水分越界判水分错误`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec().copy(moisturePct = 40.0)
        val state = host.resolve(spec)
        assertEquals(HuskpeelStepErr.ERR_MOISTURE.code, (state as HuskpeelStepState.Failed).errCode)
    }

    @Test
    fun `均匀度越界判均匀度错误`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec().copy(uniformityPct = 101.0)
        val state = host.resolve(spec)
        assertEquals(HuskpeelStepErr.ERR_UNIFORMITY.code, (state as HuskpeelStepState.Failed).errCode)
    }

    @Test
    fun `全达标五道闸门全过并提示成品入库`() {
        val host = HuskpeelStepHost()
        val outcome = (host.resolve(compliantSpec()) as HuskpeelStepState.Ready).outcome
        assertEquals(5, outcome.gatesPassed)
        assertEquals("成品入库", outcome.nextStageLabel)
    }

    @Test
    fun `水分未达标下一道提示砻谷`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec().copy(moisturePct = 16.0)
        val outcome = (host.resolve(spec) as HuskpeelStepState.Ready).outcome
        assertEquals(HuskpeelStage.HULLING.label, outcome.nextStageLabel)
    }

    @Test
    fun `同一参数重复判定幂等同阶同档`() {
        val host = HuskpeelStepHost()
        val first = host.resolve(compliantSpec(70.0)) as HuskpeelStepState.Ready
        val second = host.resolve(compliantSpec(70.0)) as HuskpeelStepState.Ready
        assertEquals(first.outcome.stage, second.outcome.stage)
        assertEquals(first.outcome.tier, second.outcome.tier)
    }

    @Test
    fun `新宿主统计为空态基线`() {
        val host = HuskpeelStepHost()
        val stats = host.stats()
        assertEquals(0, stats.samples)
        assertEquals(0, stats.gradingCount)
        assertEquals(HuskpeelStepStats.Empty.tierPolished, stats.tierPolished)
    }

    @Test
    fun `复位后计数清零`() {
        val host = HuskpeelStepHost()
        host.resolve(compliantSpec())
        host.reset()
        assertEquals(0, host.stats().samples)
        assertEquals(0, host.stats().gradingCount)
    }

    // 对账 · 判定计数与最近结果回查：一次达标判定样本数一、分级阶计一。
    @Test
    fun `sample count and latest outcome after resolve`() {
        val host = HuskpeelStepHost()
        host.resolve(compliantSpec())
        assertEquals(1, host.sampleCount())
        assertEquals(1, host.stats().samples)
        assertEquals(1, host.stats().gradingCount)
        assertEquals(HuskpeelStage.GRADING, host.latest().stage)
    }

    // 对账 · 卡点闸门：水分未达标只过四道，下一道提示砻谷。
    @Test
    fun `blocked gate passes four and next label`() {
        val host = HuskpeelStepHost()
        val spec = compliantSpec().copy(moisturePct = 16.0)
        val outcome = (host.resolve(spec) as HuskpeelStepState.Ready).outcome
        assertEquals(4, outcome.gatesPassed)
        assertEquals(HuskpeelStage.HULLING.label, outcome.nextStageLabel)
    }
}
