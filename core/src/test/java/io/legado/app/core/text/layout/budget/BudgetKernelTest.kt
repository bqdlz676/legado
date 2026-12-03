package io.legado.app.core.text.layout.budget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 耗时预算内核单测：样本钳制、滑窗统计、降档 / 回升裁决、档位开关映射、统计记账逐类断言。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class BudgetKernelTest {

    private fun sample(millis: Double, tier: Tier = Tier.FULL, key: String = "page"): LatencySample =
        LatencySample.of(key, millis, tier)

    /** ① 负值、NaN、正负无穷钳 0 并标 clamped；有限正值原样保留且不标。 */
    @Test
    fun `negative and non finite clamp to zero and mark clamped`() {
        val negative = sample(-4.0)
        assertTrue(negative.clamped)
        assertEquals(0.0, negative.millis, 0.0)

        val nan = sample(Double.NaN)
        assertTrue(nan.clamped)
        assertEquals(0.0, nan.millis, 0.0)

        val infinite = sample(Double.POSITIVE_INFINITY)
        assertTrue(infinite.clamped)
        assertEquals(0.0, infinite.millis, 0.0)

        val finite = sample(12.5)
        assertFalse(finite.clamped)
        assertEquals(12.5, finite.millis, 0.0)
    }

    /** ② 滑窗均值与峰值按窗内样本复算一致。 */
    @Test
    fun `window mean and peak match recent samples`() {
        val budget = LatencyBudget(windowSize = 3, raiseConsecutive = 3)
        val samples = listOf(sample(10.0), sample(20.0), sample(30.0))

        val decision = budget.decide(samples, budgetMillis = 40.0, current = Tier.FULL)

        assertEquals(20.0, decision.meanMillis, 1e-9)
        assertEquals(30.0, decision.peakMillis, 1e-9)
        assertFalse(decision.changed)
        assertEquals("steady", decision.reason)
    }

    /** ③ 均值持续超预算：降一档，回执带降档标记。 */
    @Test
    fun `mean over budget lowers one tier`() {
        val budget = LatencyBudget(windowSize = 3, raiseConsecutive = 3)
        val samples = listOf(sample(35.0), sample(30.0), sample(25.0))

        val decision = budget.decide(samples, budgetMillis = 30.0, current = Tier.FULL)

        assertTrue(decision.changed)
        assertTrue(decision.degraded)
        assertEquals(Tier.NO_PREFETCH, decision.to)
        assertEquals("over-budget", decision.reason)
    }

    /** ④ 单页尖刺把峰值顶过预算，均值仍在预算内：同样降一档。 */
    @Test
    fun `peak over budget lowers even when mean within budget`() {
        val budget = LatencyBudget(windowSize = 3, raiseConsecutive = 3)
        val samples = listOf(sample(10.0), sample(10.0), sample(60.0))

        val decision = budget.decide(samples, budgetMillis = 30.0, current = Tier.FULL)

        assertTrue(decision.changed)
        assertEquals(Tier.NO_PREFETCH, decision.to)
        assertEquals(60.0, decision.peakMillis, 0.0)
    }

    /** ⑤ 回升必须凑满连续 N 个低样本；不足 N 不动，凑满才升一档。 */
    @Test
    fun `raise only after N consecutive low samples`() {
        val budget = LatencyBudget(windowSize = 3, raiseConsecutive = 3)

        val partial = budget.decide(
            listOf(sample(5.0), sample(5.0), sample(12.0)),
            budgetMillis = 20.0,
            current = Tier.NO_PREFETCH,
        )
        assertFalse(partial.changed)
        assertEquals(Tier.NO_PREFETCH, partial.to)

        val full = budget.decide(
            listOf(sample(5.0), sample(5.0), sample(5.0)),
            budgetMillis = 20.0,
            current = Tier.NO_PREFETCH,
        )
        assertTrue(full.changed)
        assertTrue(full.restored)
        assertEquals(Tier.FULL, full.to)
        assertEquals("raise-streak", full.reason)
    }

    /** ⑥ 已在 FULL：连续低样本也不再上越，档位保持 FULL。 */
    @Test
    fun `at full raising does not cross upper bound`() {
        val budget = LatencyBudget(windowSize = 3, raiseConsecutive = 3)
        val samples = listOf(sample(2.0), sample(2.0), sample(2.0))

        val decision = budget.decide(samples, budgetMillis = 20.0, current = Tier.FULL)

        assertFalse(decision.changed)
        assertEquals(Tier.FULL, decision.to)
    }

    /** ⑦ 已在 PAGE_ONLY：超预算也不再下越，档位保持 PAGE_ONLY。 */
    @Test
    fun `at page only lowering does not cross lower bound`() {
        val budget = LatencyBudget(windowSize = 3, raiseConsecutive = 3)
        val samples = listOf(sample(80.0), sample(90.0), sample(70.0))

        val decision = budget.decide(samples, budgetMillis = 30.0, current = Tier.PAGE_ONLY)

        assertFalse(decision.changed)
        assertEquals(Tier.PAGE_ONLY, decision.to)
    }

    /** ⑧ 五个档位各出一套开关，集合两两不同且与档位序一一对应。 */
    @Test
    fun `switches map one to one with tiers`() {
        val mapped = Tier.values().associateWith { DegradePlan.switchesFor(it) }

        assertEquals(5, mapped.values.toSet().size)
        assertEquals(Switches.FULL, mapped[Tier.FULL])
        assertEquals(Switches.NO_PREFETCH, mapped[Tier.NO_PREFETCH])
        assertEquals(Switches.NO_MOTION, mapped[Tier.NO_MOTION])
        assertEquals(Switches.MINIMAL, mapped[Tier.MINIMAL])
        assertEquals(Switches.PAGE_ONLY, mapped[Tier.PAGE_ONLY])
    }

    /** ⑨ PAGE_ONLY 六类附加层全关，只留正文直出。 */
    @Test
    fun `page only keeps body text only`() {
        val switches = DegradePlan.switchesFor(Tier.PAGE_ONLY)

        assertFalse(switches.prefetch)
        assertFalse(switches.motion)
        assertFalse(switches.qualityCheck)
        assertFalse(switches.properNameLine)
        assertFalse(switches.noteArea)
        assertFalse(switches.figurePlate)
    }

    /** ⑩ 空样本不裁决档位：保持原档，原因 empty，统计值归零。 */
    @Test
    fun `empty samples leave tier unchanged`() {
        val budget = LatencyBudget()

        val decision = budget.decide(emptyList(), budgetMillis = 20.0, current = Tier.NO_MOTION)

        assertFalse(decision.changed)
        assertEquals(Tier.NO_MOTION, decision.to)
        assertEquals("empty", decision.reason)
        assertEquals(0.0, decision.meanMillis, 0.0)
        assertEquals(0.0, decision.peakMillis, 0.0)
    }

    /** ⑪ 统计快照与录入序列逐项一致：样本数、钳制数、降 / 升次数、各档停留数。 */
    @Test
    fun `stats match recorded input`() {
        val stats = BudgetStats()

        stats.record(sample(-1.0, Tier.FULL))
        stats.record(sample(8.0, Tier.FULL))
        stats.record(sample(15.0, Tier.NO_PREFETCH))
        stats.recordDecision(Tier.FULL, Tier.NO_PREFETCH)
        stats.recordDecision(Tier.NO_PREFETCH, Tier.FULL)
        stats.recordDecision(Tier.FULL, Tier.FULL)

        val snap = stats.snapshot()
        assertEquals(3, snap.sampleCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.degradeCount)
        assertEquals(1, snap.raiseCount)
        assertEquals(2, snap.dwell.getValue(Tier.FULL))
        assertEquals(1, snap.dwell.getValue(Tier.NO_PREFETCH))
        assertEquals(0, snap.dwell.getValue(Tier.PAGE_ONLY))
    }

    /** 附 1：窗长小于样本数时，只统计最近窗内样本。 */
    @Test
    fun `window trims older samples beyond window size`() {
        val budget = LatencyBudget(windowSize = 2, raiseConsecutive = 3)
        val samples = listOf(sample(10.0), sample(100.0), sample(30.0))

        val decision = budget.decide(samples, budgetMillis = 200.0, current = Tier.FULL)

        assertEquals(65.0, decision.meanMillis, 1e-9)
        assertEquals(100.0, decision.peakMillis, 0.0)
    }

    /** 附 2：尖刺超预算与末尾连续低样本同趟成立时，降档优先，先止掉帧再谈回升。 */
    @Test
    fun `degrade wins over restore when both conditions coexist`() {
        val budget = LatencyBudget(windowSize = 5, raiseConsecutive = 2)
        val samples = listOf(sample(90.0), sample(5.0), sample(5.0))

        val decision = budget.decide(samples, budgetMillis = 30.0, current = Tier.NO_MOTION)

        assertTrue(decision.degraded)
        assertEquals(Tier.MINIMAL, decision.to)
    }
}
