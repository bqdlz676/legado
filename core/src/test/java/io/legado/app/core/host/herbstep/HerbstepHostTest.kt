package io.legado.app.core.host.herbstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HerbstepHostTest {

    private fun item(name: String, intensity: Double): HerbIntensity =
        HerbIntensity(name, intensity)

    @Test
    fun normalCase_okAndCount() {
        val host = HerbstepHost()
        val spec = HerbStepSpec(listOf(item("甲", 50.0), item("乙", 70.0)))
        val result = host.classify(spec)
        assertEquals(HerbStepError.OK, result.error)
        assertEquals(2, result.state.itemCount)
    }

    @Test
    fun meanIntensity_averageCorrect() {
        val host = HerbstepHost()
        val spec = HerbStepSpec(listOf(item("甲", 60.0), item("乙", 80.0)))
        val result = host.classify(spec)
        assertEquals(70.0, result.state.meanIntensity, 1e-9)
        assertEquals(HerbStepTier.MENG, result.state.tier)
    }

    @Test
    fun junHigh_tierJun() {
        val host = HerbstepHost()
        val result = host.classify(HerbStepSpec(listOf(item("甲", 90.0))))
        assertEquals(HerbStepTier.JUN, result.state.tier)
    }

    @Test
    fun mengMid_tierMeng() {
        val host = HerbstepHost()
        val result = host.classify(HerbStepSpec(listOf(item("甲", 70.0))))
        assertEquals(HerbStepTier.MENG, result.state.tier)
    }

    @Test
    fun pingMid_tierPing() {
        val host = HerbstepHost()
        val result = host.classify(HerbStepSpec(listOf(item("甲", 50.0))))
        assertEquals(HerbStepTier.PING, result.state.tier)
    }

    @Test
    fun huanLowMid_tierHuan() {
        val host = HerbstepHost()
        val result = host.classify(HerbStepSpec(listOf(item("甲", 30.0))))
        assertEquals(HerbStepTier.HUAN, result.state.tier)
    }

    @Test
    fun heLow_tierHe() {
        val host = HerbstepHost()
        val result = host.classify(HerbStepSpec(listOf(item("甲", 10.0))))
        assertEquals(HerbStepTier.HE, result.state.tier)
    }

    @Test
    fun boundary80_equalsJun() {
        val host = HerbstepHost()
        val result = host.classify(HerbStepSpec(listOf(item("甲", 80.0))))
        assertEquals(HerbStepTier.JUN, result.state.tier)
    }

    @Test
    fun boundary60_equalsMeng() {
        val host = HerbstepHost()
        val result = host.classify(HerbStepSpec(listOf(item("甲", 60.0))))
        assertEquals(HerbStepTier.MENG, result.state.tier)
    }

    @Test
    fun boundary40_equalsPing() {
        val host = HerbstepHost()
        val result = host.classify(HerbStepSpec(listOf(item("甲", 40.0))))
        assertEquals(HerbStepTier.PING, result.state.tier)
    }

    @Test
    fun boundary20_equalsHuan() {
        val host = HerbstepHost()
        val result = host.classify(HerbStepSpec(listOf(item("甲", 20.0))))
        assertEquals(HerbStepTier.HUAN, result.state.tier)
    }

    @Test
    fun boundaryZero_tierHe() {
        val host = HerbstepHost()
        val result = host.classify(HerbStepSpec(listOf(item("甲", 0.0))))
        assertEquals(HerbStepTier.HE, result.state.tier)
    }

    @Test
    fun boundaryHundred_tierJun() {
        val host = HerbstepHost()
        val result = host.classify(HerbStepSpec(listOf(item("甲", 100.0))))
        assertEquals(HerbStepTier.JUN, result.state.tier)
    }

    @Test
    fun emptySequence_error() {
        val host = HerbstepHost()
        val result = host.classify(HerbStepSpec(emptyList()))
        assertEquals(HerbStepError.EMPTY_SEQUENCE, result.error)
        assertEquals(0, result.state.itemCount)
    }

    @Test
    fun nanIntensity_nonFinite() {
        val host = HerbstepHost()
        val spec = HerbStepSpec(listOf(item("甲", Double.NaN)))
        assertEquals(HerbStepError.NON_FINITE_VALUE, host.classify(spec).error)
    }

    @Test
    fun aboveUpper_outOfRange() {
        val host = HerbstepHost()
        val spec = HerbStepSpec(listOf(item("甲", 120.0)))
        assertEquals(HerbStepError.OUT_OF_RANGE, host.classify(spec).error)
    }

    @Test
    fun belowLower_outOfRange() {
        val host = HerbstepHost()
        val spec = HerbStepSpec(listOf(item("甲", -5.0)))
        assertEquals(HerbStepError.OUT_OF_RANGE, host.classify(spec).error)
    }

    @Test
    fun tierCounts_correct() {
        val host = HerbstepHost()
        val spec = HerbStepSpec(
            listOf(item("甲", 90.0), item("乙", 70.0), item("丙", 50.0), item("丁", 30.0), item("戊", 10.0)),
        )
        val counts = host.classify(spec).state.tierCounts
        assertEquals(1, counts[HerbStepTier.JUN])
        assertEquals(1, counts[HerbStepTier.MENG])
        assertEquals(1, counts[HerbStepTier.PING])
        assertEquals(1, counts[HerbStepTier.HUAN])
        assertEquals(1, counts[HerbStepTier.HE])
    }

    @Test
    fun repeatedClassify_idempotent() {
        val host = HerbstepHost()
        val spec = HerbStepSpec(listOf(item("甲", 55.0), item("乙", 65.0)))
        val first = host.classify(spec).state
        val second = host.classify(spec).state
        assertEquals(first.itemCount, second.itemCount)
        assertEquals(first.meanIntensity, second.meanIntensity, 1e-9)
        assertEquals(first.tier, second.tier)
    }

    @Test
    fun reset_restoresEmpty() {
        val host = HerbstepHost()
        host.classify(HerbStepSpec(listOf(item("甲", 50.0))))
        host.dispatch(HerbStepAction.Reset)
        assertEquals(0, host.state().itemCount)
        assertFalse(host.stats().valid)
    }

    // 对账 · 极差：最大减最小；边界值回查。
    @Test
    fun spread_minAndMaxCorrect() {
        val host = HerbstepHost()
        val result = host.classify(HerbStepSpec(listOf(item("甲", 60.0), item("乙", 80.0))))
        assertEquals(60.0, result.state.minIntensity, 1e-9)
        assertEquals(80.0, result.state.maxIntensity, 1e-9)
        assertEquals(20.0, result.state.spread, 1e-9)
    }

    // 对账 · 统计标量：各阶计数、条目数与平均阶位回查。
    @Test
    fun statsScalarTierCountsAndMeanRank() {
        val host = HerbstepHost()
        host.classify(
            HerbStepSpec(
                listOf(item("甲", 90.0), item("乙", 70.0), item("丙", 50.0), item("丁", 30.0), item("戊", 10.0)),
            )
        )
        val stats = host.stats()
        assertEquals(1, stats.countJun)
        assertEquals(1, stats.countHe)
        assertEquals(5, stats.entryCount)
        assertEquals(2.0, stats.meanRank, 1e-9)
    }
}
