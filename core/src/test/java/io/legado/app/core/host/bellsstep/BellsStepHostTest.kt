package io.legado.app.core.host.bellsstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BellsStepHost 单元测试：五阶落阶、边界等值归属（40/60/90/120）、
 * 0/NaN/负值/极巨、幂等、空态统计、阶间相邻关系。JUnit4。
 */
class BellsStepHostTest {

    private val host = BellsStepHost()
    private val stats = BellsStepStats()

    /** 30 BPM：低于慢板下限，落散板。 */
    @Test
    fun sanbanBelowFloor() {
        val r = host.resolve(30.0)
        assertTrue(r.ok)
        assertEquals(BellsStepTier.SANBAN, r.tier)
        assertEquals(0, r.tierIndex)
    }

    /** 等值归属：40 归慢板，不归散板（下界闭）。 */
    @Test
    fun boundaryFortyGoesManban() {
        val r = host.resolve(40.0)
        assertTrue(r.ok)
        assertEquals(BellsStepTier.MANBAN, r.tier)
    }

    /** 59.9 仍在慢板开区间内。 */
    @Test
    fun nearTopManban() {
        val r = host.resolve(59.9)
        assertEquals(BellsStepTier.MANBAN, r.tier)
    }

    /** 等值归属：60 归中板，不归慢板。 */
    @Test
    fun boundarySixtyGoesZhongban() {
        val r = host.resolve(60.0)
        assertEquals(BellsStepTier.ZHONGBAN, r.tier)
    }

    /** 89.9 仍在中板开区间内。 */
    @Test
    fun nearTopZhongban() {
        val r = host.resolve(89.9)
        assertEquals(BellsStepTier.ZHONGBAN, r.tier)
    }

    /** 等值归属：90 归快板，不归中板。 */
    @Test
    fun boundaryNinetyGoesKuaiban() {
        val r = host.resolve(90.0)
        assertEquals(BellsStepTier.KUAIBAN, r.tier)
    }

    /** 119.9 仍在快板开区间内。 */
    @Test
    fun nearTopKuaiban() {
        val r = host.resolve(119.9)
        assertEquals(BellsStepTier.KUAIBAN, r.tier)
    }

    /** 等值归属：120 归急板，不归快板。 */
    @Test
    fun boundaryHundredTwentyGoesJiban() {
        val r = host.resolve(120.0)
        assertEquals(BellsStepTier.JIBAN, r.tier)
    }

    /** 高速段落 180：落急板。 */
    @Test
    fun fastTempoJiban() {
        val r = host.resolve(180.0)
        assertEquals(BellsStepTier.JIBAN, r.tier)
    }

    /** BPM 为 0：落在散板闭下界内，有效。 */
    @Test
    fun zeroBpmAcceptedAsSanban() {
        val r = host.resolve(0.0)
        assertTrue(r.ok)
        assertEquals(BellsStepTier.SANBAN, r.tier)
    }

    /** NaN：缺失值判 ERR_NAN，不猜阶。 */
    @Test
    fun nanBpmRejected() {
        val r = host.resolve(Double.NaN)
        assertFalse(r.ok)
        assertEquals(BellsStepCode.ERR_NAN, r.code)
        assertEquals(-1, r.tierIndex)
    }

    /** 负 BPM：判 ERR_NEGATIVE。 */
    @Test
    fun negativeBpmRejected() {
        val r = host.resolve(-5.0)
        assertFalse(r.ok)
        assertEquals(BellsStepCode.ERR_NEGATIVE, r.code)
    }

    /** 极巨 BPM：判 ERR_EXTREME。 */
    @Test
    fun extremeBpmRejected() {
        val r = host.resolve(2.0E9)
        assertFalse(r.ok)
        assertEquals(BellsStepCode.ERR_EXTREME, r.code)
    }

    /** 幂等：同一 BPM 连解两次，阶位与区间一致。 */
    @Test
    fun resolveIdempotent() {
        val a = host.resolve(72.0)
        val b = host.resolve(72.0)
        assertEquals(a.tier, b.tier)
        assertEquals(a.lower, b.lower, 1.0E-12)
        assertEquals(a.upper, b.upper, 1.0E-12)
    }

    /** 批量入口：顺序保持，无效条目不牵连有效条目。 */
    @Test
    fun resolveAllKeepsOrder() {
        val rs = host.resolveAll(listOf(30.0, -1.0, 60.0, 120.0))
        assertEquals(4, rs.size)
        assertEquals(BellsStepTier.SANBAN, rs[0].tier)
        assertFalse(rs[1].ok)
        assertEquals(BellsStepTier.ZHONGBAN, rs[2].tier)
        assertEquals(BellsStepTier.JIBAN, rs[3].tier)
    }

    /** 空批次统计：全零确定对象。 */
    @Test
    fun emptySummaryZeroed() {
        val s = stats.summarize(emptyList())
        assertTrue(s.isEmpty)
        assertEquals(0, s.total)
        assertEquals(0.0, s.averageBpm, 1.0E-12)
        assertNull(s.dominant)
    }

    /** 分布、主阶与跃迁计数：相邻不同阶记一次切换。 */
    @Test
    fun summaryDistributionAndTransitions() {
        val rs = host.resolveAll(listOf(50.0, 55.0, 70.0, 100.0, -3.0))
        val s = stats.summarize(rs)
        assertEquals(5, s.total)
        assertEquals(4, s.validCount)
        assertEquals(1, s.invalidCount)
        assertEquals(BellsStepTier.MANBAN, s.dominant)
        assertEquals(2, s.transitions)
        assertEquals(1, s.invalidCodes[BellsStepCode.ERR_NEGATIVE])
    }

    /** 区间查表：各阶闭下界、开上界口径一致。 */
    @Test
    fun bandOfIntervals() {
        val man = host.bandOf(BellsStepTier.MANBAN)
        assertEquals(40.0, man.lower, 1.0E-12)
        assertEquals(60.0, man.upper, 1.0E-12)
        assertTrue(man.lowerInclusive)
        assertFalse(man.upperInclusive)
    }

    /** 相邻阶：慢板前接散板、后接中板；散板无前阶。 */
    @Test
    fun slowerFasterNeighbors() {
        assertNull(host.slowerOf(BellsStepTier.SANBAN))
        assertEquals(BellsStepTier.SANBAN, host.slowerOf(BellsStepTier.MANBAN))
        assertEquals(BellsStepTier.ZHONGBAN, host.fasterOf(BellsStepTier.MANBAN))
        assertNull(host.fasterOf(BellsStepTier.JIBAN))
    }

    /** 阶间距：按阶序差绝对值计算。 */
    @Test
    fun tierGapAbsolute() {
        assertEquals(0, host.gap(BellsStepTier.ZHONGBAN, BellsStepTier.ZHONGBAN))
        // gap=|index 差|（Host:54）：SANBAN0/KUAIBAN3=3，JIBAN4/MANBAN1=3。
        assertEquals(3, host.gap(BellsStepTier.SANBAN, BellsStepTier.KUAIBAN))
        assertEquals(3, host.gap(BellsStepTier.JIBAN, BellsStepTier.MANBAN))
    }

    /** 中位阶：有效条目按阶序中位数回落。 */
    @Test
    fun medianTierFromValid() {
        val rs = host.resolveAll(listOf(30.0, 50.0, 100.0))
        assertEquals(BellsStepTier.MANBAN, stats.medianTier(rs))
        assertNull(stats.medianTier(emptyList()))
    }

    /** 错误码释义：已知码与未知码均有确定文案。 */
    @Test
    fun explainCodes() {
        assertEquals("有效落阶", host.explain(BellsStepCode.OK))
        assertEquals("BPM 为负", host.explain(BellsStepCode.ERR_NEGATIVE))
        assertEquals("未知错误码", host.explain(77))
    }

    /** 跃迁序列：不同阶相邻记一条，无效条目打断不跨档。 */
    @Test
    fun transitionsOfAndAdjacency() {
        val rs = host.resolveAll(listOf(50.0, 55.0, 70.0, 100.0, -3.0))
        val transitions = host.transitionsOf(rs)
        assertEquals(2, transitions.size)
        assertEquals(1, transitions[0].gap)
        assertTrue(host.isAdjacent(BellsStepTier.MANBAN, BellsStepTier.ZHONGBAN))
        assertFalse(host.isAdjacent(BellsStepTier.SANBAN, BellsStepTier.KUAIBAN))
    }

    /** BPM 夹取：负抬零、极巨压上限、NaN 原样。 */
    @Test
    fun clampBpmBounds() {
        assertEquals(0.0, host.clampBpm(-5.0), 1e-12)
        assertEquals(BellsStepBounds.EXTREME, host.clampBpm(2.0E9), 1e-12)
        assertTrue(host.clampBpm(Double.NaN).isNaN())
        assertNull(host.tierByIndex(99))
        assertEquals(BellsStepTier.ZHONGBAN, host.tierByIndex(2))
    }

    /** 统计：单阶计数、起伏标注、最快最慢阶与 BPM 跨度。 */
    @Test
    fun statsCountMotionExtremesAndSpan() {
        val rs = host.resolveAll(listOf(30.0, 50.0, 100.0))
        assertEquals(1, stats.countOf(stats.summarize(rs), BellsStepTier.MANBAN))
        assertEquals("小幅起伏", stats.motionLabel(2))
        assertEquals(BellsStepTier.SANBAN, stats.slowestTier(rs))
        assertEquals(BellsStepTier.KUAIBAN, stats.fastestTier(rs))
        assertEquals(70.0, stats.bpmSpan(rs), 1e-9)
        assertEquals(listOf(BellsStepTier.SANBAN, BellsStepTier.MANBAN, BellsStepTier.KUAIBAN), stats.tierSequence(rs))
        assertEquals(listOf(30.0, 50.0, 100.0), stats.validBpms(rs))
        assertEquals("有效", stats.codeLabel(BellsStepCode.OK))
    }

    /** 跃迁均值与全相邻判定。 */
    @Test
    fun averageGapAndAllAdjacent() {
        val rs = host.resolveAll(listOf(50.0, 70.0, 100.0))
        val transitions = host.transitionsOf(rs)
        assertEquals(1.0, stats.averageGap(transitions), 1e-9)
        assertTrue(stats.allAdjacent(transitions))
        assertEquals(0.0, stats.averageGap(emptyList()), 1e-9)
    }
}
