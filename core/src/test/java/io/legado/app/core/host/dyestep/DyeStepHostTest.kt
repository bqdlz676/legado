package io.legado.app.core.host.dyestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dyestep 测试：覆盖五阶区间、阶边界等值归属、非法入参、幂等与分布统计。
 */
class DyeStepHostTest {

    private val host = DyeStepHost()
    private val stats = DyeStepStats()

    @Test
    fun `零深度归入素阶`() {
        val out = host.classify(DyeStepInput(0.0))
        assertEquals(DyeStepCode.OK, out.errorCode)
        assertEquals(DyeStepLevel.PLAIN, out.level)
    }

    @Test
    fun `浅区间中段仍为素阶`() {
        val out = host.classify(DyeStepInput(0.1))
        assertEquals(DyeStepLevel.PLAIN, out.level)
    }

    @Test
    fun `零点二边界归入浅阶`() {
        val out = host.classify(DyeStepInput(0.2))
        assertEquals(DyeStepLevel.LIGHT, out.level)
    }

    @Test
    fun `浅阶中段判为浅`() {
        val out = host.classify(DyeStepInput(0.3))
        assertEquals(DyeStepLevel.LIGHT, out.level)
    }

    @Test
    fun `零点四边界归入中阶`() {
        val out = host.classify(DyeStepInput(0.4))
        assertEquals(DyeStepLevel.MIDDLE, out.level)
    }

    @Test
    fun `中阶中段判为中`() {
        val out = host.classify(DyeStepInput(0.5))
        assertEquals(DyeStepLevel.MIDDLE, out.level)
    }

    @Test
    fun `零点六边界归入深阶`() {
        val out = host.classify(DyeStepInput(0.6))
        assertEquals(DyeStepLevel.DEEP, out.level)
    }

    @Test
    fun `深阶中段判为深`() {
        val out = host.classify(DyeStepInput(0.7))
        assertEquals(DyeStepLevel.DEEP, out.level)
    }

    @Test
    fun `零点八边界归入浓阶`() {
        val out = host.classify(DyeStepInput(0.8))
        assertEquals(DyeStepLevel.RICH, out.level)
    }

    @Test
    fun `满深度一仍属浓阶`() {
        val out = host.classify(DyeStepInput(1.0))
        assertEquals(DyeStepLevel.RICH, out.level)
    }

    @Test
    fun `NaN 深度返回 NaN 错误码`() {
        val out = host.classify(DyeStepInput(Double.NaN))
        assertEquals(DyeStepCode.ERR_NAN, out.errorCode)
    }

    @Test
    fun `负深度返回负值错误码`() {
        val out = host.classify(DyeStepInput(-0.1))
        assertEquals(DyeStepCode.ERR_NEGATIVE, out.errorCode)
    }

    @Test
    fun `超过一返回过深错误码`() {
        val out = host.classify(DyeStepInput(1.2))
        assertEquals(DyeStepCode.ERR_TOO_DEEP, out.errorCode)
    }

    // 紧邻界外第一值成对：下界 0.0 包容（判定式 `depth >= MIN_DEPTH`，Host:37），
    // 贴边 -1e-9 仍判负值；上界 1.0 包容（`depth <= MAX_DEPTH`），贴边 1.0+1e-9 仍判过深。
    @Test
    fun `贴边上下界外第一值分别判负与过深`() {
        val below = host.classify(DyeStepInput(-1.0e-9))
        assertEquals(DyeStepCode.ERR_NEGATIVE, below.errorCode)
        val above = host.classify(DyeStepInput(1.0 + 1.0e-9))
        assertEquals(DyeStepCode.ERR_TOO_DEEP, above.errorCode)
    }

    @Test
    fun `同一深度两次落阶一致`() {
        val first = host.classify(DyeStepInput(0.55))
        val second = host.classify(DyeStepInput(0.55))
        assertEquals(first.level, second.level)
        assertEquals(first.lower, second.lower, 1.0e-12)
    }

    @Test
    fun `分布按五阶计数齐全`() {
        val outcomes = listOf(
            host.classify(DyeStepInput(0.1)),
            host.classify(DyeStepInput(0.3)),
            host.classify(DyeStepInput(0.5)),
            host.classify(DyeStepInput(0.7)),
            host.classify(DyeStepInput(0.9))
        )
        val dist = stats.aggregate(outcomes)
        assertEquals(5, dist.total)
        assertEquals(1, dist.counts[DyeStepLevel.PLAIN])
        assertEquals(1, dist.counts[DyeStepLevel.RICH])
    }

    @Test
    fun `阶内相对位置落在零到一`() {
        val out = host.classify(DyeStepInput(0.5))
        val intra = host.intraLevel(0.5, out.level)
        assertTrue(intra in 0.0..1.0)
    }

    @Test
    fun `主阶取计数最多的一阶`() {
        val outcomes = listOf(
            host.classify(DyeStepInput(0.5)),
            host.classify(DyeStepInput(0.55)),
            host.classify(DyeStepInput(0.9))
        )
        val dist = stats.aggregate(outcomes)
        assertEquals(DyeStepLevel.MIDDLE, stats.dominant(dist))
    }

    @Test
    fun `空样本分布占比全为零`() {
        val dist = stats.aggregate(emptyList())
        assertEquals(0, dist.total)
        assertEquals(0.0, dist.ratios[DyeStepLevel.RICH] ?: -1.0, 1.0e-12)
    }

    @Test
    fun `深浓两阶归入重族`() {
        assertEquals(DyeToneFamily.HEAVY, host.familyOf(DyeStepLevel.DEEP))
        assertEquals(DyeToneFamily.HEAVY, host.familyOf(DyeStepLevel.RICH))
    }

    @Test
    fun `两阶插值落在两端中点之间`() {
        val mixed = host.interpolate(DyeStepLevel.PLAIN, DyeStepLevel.RICH, 0.5)
        assertTrue(mixed in 0.0..1.0)
        assertTrue(mixed > host.midpointOf(DyeStepLevel.PLAIN))
    }

    @Test
    fun `阶内位置阶差边界中点与归一深度`() {
        val middle = host.classify(DyeStepInput(0.5))
        assertEquals(0.5, host.intraLevel(0.5, middle.level), 1e-9)
        // stepGap 为带符号序号差（PLAIN−DEEP=0−3=−3），方向由正负表达（DyeStepHost:78-80）
        assertEquals(-3, host.stepGap(DyeStepLevel.DEEP, DyeStepLevel.PLAIN))
        assertEquals(3, host.contrast(DyeStepLevel.DEEP, DyeStepLevel.PLAIN))
        val (lo, hi) = host.boundsOf(DyeStepLevel.MIDDLE)
        assertEquals(0.4, lo, 1e-9)
        assertEquals(0.6, hi, 1e-9)
        assertEquals(0.5, host.midpointOf(DyeStepLevel.MIDDLE), 1e-9)
        assertEquals(0.0, host.normalizeDepth(Double.NaN), 1e-9)
        assertEquals(1.0, host.normalizeDepth(1.2), 1e-9)
    }

    @Test
    fun `上下阶色带族别与重阶判定`() {
        assertEquals(DyeStepLevel.LIGHT, host.upperOf(DyeStepLevel.PLAIN))
        assertEquals(DyeStepLevel.DEEP, host.lowerOf(DyeStepLevel.RICH))
        assertEquals(0.2, host.bandOf(DyeStepLevel.LIGHT).width, 1e-9)
        assertEquals(DyeToneFamily.LIGHT, host.familyOf(DyeStepLevel.PLAIN))
        assertTrue(host.isHeavyLevel(DyeStepLevel.DEEP))
        assertTrue(!host.isHeavyLevel(DyeStepLevel.PLAIN))
    }

    @Test
    fun `批次占比均值跨度中位数与非法计数`() {
        val outcomes = listOf(
            host.classify(DyeStepInput(0.1)),
            host.classify(DyeStepInput(0.3)),
            host.classify(DyeStepInput(0.5)),
            host.classify(DyeStepInput(0.7)),
            host.classify(DyeStepInput(0.9))
        )
        val dist = stats.aggregate(outcomes)
        assertEquals(0.4, stats.heavyRatio(dist), 1e-9)
        assertEquals(0.4, stats.lightRatio(dist), 1e-9)
        assertEquals(2.0, stats.averageOrdinal(outcomes), 1e-9)
        assertEquals(4, stats.ordinalSpread(outcomes))
        assertEquals(1, stats.countOf(dist, DyeStepLevel.MIDDLE))
        assertEquals(2.0, stats.medianOrdinal(outcomes), 1e-9)
        assertEquals(0, stats.invalidCount(outcomes))
    }
}
