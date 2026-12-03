package io.legado.app.core.text.layout.breath

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字距呼吸收放与承接内核单测（纯 JVM，只用 org.junit；不读资产、不联网、不依赖兄弟包）。
 *
 * 断言回源生产件口径：密度估计与三档、阈值逆序回落、字距收放与钳制、行距半额回补与落档、
 * 残余均摊托底、统计与输入一致。每条用例标注「改坏哪条规则会让它红」。本文件不改生产件，不跑本地编译。
 */
class BreathKernelTest {

    /** ① 跨度 ≤0 判 invalid：密度返 0，不做除法，档位回落 NORMAL。 */
    @Test
    fun `non positive span marks invalid and returns zero density`() {
        // 红点：spanPx 为负 / 零时照常除出负密度或抛异常，本用例红。
        val density = Density()
        val zero = density.estimate(10, 0.0)
        assertTrue(zero.invalid)
        assertFalse(zero.assumed)
        assertEquals(0.0, zero.density, 1e-9)
        assertEquals(DensityTier.NORMAL, zero.tier)

        val negative = density.estimate(10, -3.0)
        assertTrue(negative.invalid)
        assertEquals(0.0, negative.density, 1e-9)
    }

    /** ② 阈值逆序判 invalid 标 assumed：回落默认阈值出档，不抛异常。 */
    @Test
    fun `inverted thresholds fall back to defaults marked assumed`() {
        // 红点：逆序阈值照常按错切点出档，或漏标 assumed / invalid，本用例红。
        val density = Density(airyCut = 0.08, denseCut = 0.04)
        val result = density.estimate(10, 100.0)
        assertTrue(result.invalid)
        assertTrue(result.assumed)
        // 回落默认：0.10 ≥ 默认密排切点 0.08，归 DENSE。
        assertEquals(DensityTier.DENSE, result.tier)
        assertEquals(0.10, result.density, 1e-9)
    }

    /** ③ 三档密度判定正确：疏 / 常 / 密各落其档。 */
    @Test
    fun `three density tiers classify correctly`() {
        // 红点：切点两侧档位串档，本用例红。
        val density = Density()
        assertEquals(DensityTier.AIRY, density.estimate(2, 100.0).tier)
        assertEquals(DensityTier.NORMAL, density.estimate(5, 100.0).tier)
        assertEquals(DensityTier.DENSE, density.estimate(10, 100.0).tier)
    }

    /** ④ tracking 输出恒在 [min, max] 内：各档与基准缝都不越界。 */
    @Test
    fun `tracking output stays within gap bounds`() {
        // 红点：某档缝宽跑出 [min, max]，本用例红。
        val tracking = Tracking()
        val min = 4.0
        val max = 10.0
        DensityTier.values().forEach { tier ->
            val result = tracking.tracking(tier, baseGapPx = 7.0, minGapPx = min, maxGapPx = max)
            assertTrue(result.gapPx >= min)
            assertTrue(result.gapPx <= max)
        }
    }

    /** ⑤ minGap > maxGap 判 invalid：按大小序归一后钳回，缝仍落在归一区间内。 */
    @Test
    fun `reversed gap bounds mark invalid and normalize`() {
        // 红点：边界非法原样放行出负区间缝，或漏标 invalid，本用例红。
        val tracking = Tracking()
        val dense = tracking.tracking(DensityTier.DENSE, baseGapPx = 5.0, minGapPx = 8.0, maxGapPx = 2.0)
        assertTrue(dense.invalid)
        assertEquals(2.0, dense.gapPx, 1e-9)

        val airy = tracking.tracking(DensityTier.AIRY, baseGapPx = 5.0, minGapPx = 8.0, maxGapPx = 2.0)
        assertTrue(airy.invalid)
        assertEquals(8.0, airy.gapPx, 1e-9)
    }

    /** ⑥ baseGap 越界钳回标 clamped：低于下限钳下限，高于上限钳上限。 */
    @Test
    fun `out of range base gap clamps and marks clamped`() {
        // 红点：基准缝越界原样放行，或漏标 clamped，本用例红。
        val tracking = Tracking()
        val low = tracking.tracking(DensityTier.NORMAL, baseGapPx = 1.0, minGapPx = 4.0, maxGapPx = 10.0)
        assertTrue(low.clamped)
        assertEquals(4.0, low.gapPx, 1e-9)

        val high = tracking.tracking(DensityTier.NORMAL, baseGapPx = 20.0, minGapPx = 4.0, maxGapPx = 10.0)
        assertTrue(high.clamped)
        assertEquals(10.0, high.gapPx, 1e-9)

        val inside = tracking.tracking(DensityTier.NORMAL, baseGapPx = 7.0, minGapPx = 4.0, maxGapPx = 10.0)
        assertFalse(inside.clamped)
        assertEquals(7.0, inside.gapPx, 1e-9)
    }

    /** ⑦ 行距按字距偏差一半回补：被压 4px，行距上抬 2px。 */
    @Test
    fun `leading compensates half of tracking deviation`() {
        // 红点：回补额取全额或方向反掉，本用例红。
        val leading = Leading()
        // 上一行被压 4px（偏差 -4）：候选 = 20 − (-4/2) = 22。
        val result = leading.leading(prevTrackingPx = -4.0, baseLinePx = 20.0, targetLinePx = 28.0)
        assertEquals(22.0, result.linePx, 1e-9)
        assertEquals(2.0, result.compensationPx, 1e-9)
        assertFalse(result.invalid)
    }

    /** ⑧ 回补三档标记正确：低于基准 TIGHTENED、高于目标 LOOSENED、区间内 STEADY。 */
    @Test
    fun `leading marks tightened loosened steady correctly`() {
        // 红点：落档条件串档，本用例红。
        val leading = Leading()
        // 被放 6px：候选 = 20 − 3 = 17 < 20，TIGHTENED。
        val tightened = leading.leading(6.0, 20.0, 28.0)
        assertEquals(LeadingMark.TIGHTENED, tightened.mark)
        // 被压 20px：候选 = 20 + 10 = 30 > 28，LOOSENED。
        val loosened = leading.leading(-20.0, 20.0, 28.0)
        assertEquals(LeadingMark.LOOSENED, loosened.mark)
        // 被压 4px：候选 22 落在 [20, 28]，STEADY。
        val steady = leading.leading(-4.0, 20.0, 28.0)
        assertEquals(LeadingMark.STEADY, steady.mark)
    }

    /** ⑨ baseLine ≥ targetLine 判 invalid：回落基准行高，不做回补。 */
    @Test
    fun `reversed line range marks invalid and falls back to base line`() {
        // 红点：行高区间非法照常回补，或漏标 invalid，本用例红。
        val leading = Leading()
        val result = leading.leading(-4.0, baseLinePx = 28.0, targetLinePx = 20.0)
        assertTrue(result.invalid)
        assertEquals(28.0, result.linePx, 1e-9)
        assertEquals(0.0, result.compensationPx, 1e-9)

        val equal = leading.leading(-4.0, baseLinePx = 20.0, targetLinePx = 20.0)
        assertTrue(equal.invalid)
        assertEquals(20.0, equal.linePx, 1e-9)
    }

    /** ⑩ carry：均摊低于下限标 starvation 返下限；行数 ≤0 invalid；负残余标 overdrawn 归 0。 */
    @Test
    fun `carry distributes residue with starvation overdrawn invalid branches`() {
        // 红点：零距放行、除零、负残余照摊，本用例红。
        val carry = Carry(minGapPx = 1.0)

        // 份额 0.25 < 下限 1.0：starvation 托底到下限。
        val starved = carry.carry(residuePx = 0.5, lineCount = 2, baseGapPx = 3.0)
        assertTrue(starved.starvation)
        assertFalse(starved.overdrawn)
        assertFalse(starved.invalid)
        assertEquals(1.0, starved.perLinePx, 1e-9)

        // 行数 ≤0：invalid 回落基准缝。
        val invalid = carry.carry(residuePx = 10.0, lineCount = 0, baseGapPx = 3.0)
        assertTrue(invalid.invalid)
        assertFalse(invalid.starvation)
        assertEquals(3.0, invalid.perLinePx, 1e-9)

        // 负残余：overdrawn 归 0 后照常均摊，份额 0 再托底。
        val overdrawn = carry.carry(residuePx = -3.0, lineCount = 2, baseGapPx = 3.0)
        assertTrue(overdrawn.overdrawn)
        assertTrue(overdrawn.starvation)
        assertEquals(1.0, overdrawn.perLinePx, 1e-9)

        // 正常均摊：份额 2.0 不托底。
        val normal = carry.carry(residuePx = 10.0, lineCount = 5, baseGapPx = 3.0)
        assertFalse(normal.starvation)
        assertFalse(normal.overdrawn)
        assertFalse(normal.invalid)
        assertEquals(2.0, normal.perLinePx, 1e-9)
    }

    /** ⑪ 统计与输入一致：分档、标记、留痕、平均缝宽行高、最大回补量逐字段对账。 */
    @Test
    fun `stats snapshot matches recorded inputs`() {
        // 红点：任一计数或平均量与记账样本对不上，本用例红。
        val stats = BreathStats()
        stats.recordPage()

        val dense = Density().estimate(10, 100.0)
        val airy = Density().estimate(2, 100.0)
        val badSpan = Density().estimate(10, 0.0)
        stats.recordDensity(dense)
        stats.recordDensity(airy)
        stats.recordDensity(badSpan)

        val gapOk = Tracking().tracking(DensityTier.DENSE, 7.0, 4.0, 10.0)
        val gapClamped = Tracking().tracking(DensityTier.NORMAL, 20.0, 4.0, 10.0)
        stats.recordTracking(gapOk)
        stats.recordTracking(gapClamped)

        val tightened = Leading().leading(6.0, 20.0, 28.0)
        val loosened = Leading().leading(-20.0, 20.0, 28.0)
        val steady = Leading().leading(-4.0, 20.0, 28.0)
        stats.recordLeading(tightened)
        stats.recordLeading(loosened)
        stats.recordLeading(steady)

        val starved = Carry().carry(0.5, 2, 3.0)
        val overdrawn = Carry().carry(-3.0, 2, 3.0)
        val noLines = Carry().carry(10.0, 0, 3.0)
        stats.recordCarry(starved)
        stats.recordCarry(overdrawn)
        stats.recordCarry(noLines)

        val snap = stats.snapshot()
        assertEquals(1, snap.pageCount)
        assertEquals(1, snap.denseCount)
        assertEquals(1, snap.airyCount)
        assertEquals(1, snap.normalCount)
        // assumed：本批未录阈值逆序样本，记 0。
        assertEquals(0, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.tightenedCount)
        assertEquals(1, snap.loosenedCount)
        assertEquals(1, snap.steadyCount)
        assertEquals(2, snap.starvationCount)
        assertEquals(1, snap.overdrawnCount)
        // invalid：坏跨度 1 + 残余无行 1；字距 / 行距样本均合法。
        assertEquals(2, snap.invalidCount)
        // 平均字距：(4.0 + 10.0) / 2 = 7.0。
        assertEquals(7.0, snap.avgGapPx, 1e-9)
        // 平均行距：(17.0 + 30.0 + 22.0) / 3 = 23.0。
        assertEquals(23.0, snap.avgLinePx, 1e-9)
        // 最大回补量：被放 6px 补 3、被压 20px 补 10、被压 4px 补 2，取 10。
        assertEquals(10.0, snap.maxCompensationPx, 1e-9)
    }
}
