package io.legado.app.core.host.gateweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试。
 * 覆盖正常排序、TopK 边界、空态、非法入参、两套方案切换、贡献分解与幂等。
 */
class GateWeightHostTest {

    private fun seg(id: String, h: Double, t: Double) = GateSegment(id, h, t)

    @Test
    fun `高厚双优段排名第一`() {
        val segments = listOf(seg("a", 4.0, 1.0), seg("b", 9.0, 2.5), seg("c", 2.0, 0.5))
        val r = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 3)
        assertEquals(GateWeightHost.ERR_OK, r.errorCode)
        assertEquals("b", r.top.first().id)
        assertEquals(1, r.top.first().rank)
    }

    @Test
    fun `TopK 等于一只返回榜首`() {
        val segments = listOf(seg("a", 6.0, 1.0), seg("b", 4.0, 1.0), seg("c", 2.0, 1.0))
        val r = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[0], 1)
        assertEquals(1, r.top.size)
        assertEquals(3, r.totalScored)
    }

    @Test
    fun `TopK 超过样本数取全部`() {
        val segments = listOf(seg("a", 3.0, 1.0), seg("b", 2.0, 1.0))
        val r = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 10)
        assertEquals(2, r.top.size)
    }

    @Test
    fun `TopK 小于一置非法错误码`() {
        val segments = listOf(seg("a", 3.0, 1.0))
        val r = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 0)
        assertEquals(GateWeightHost.ERR_TOPK_INVALID, r.errorCode)
        assertTrue(r.top.isEmpty())
    }

    @Test
    fun `空列表返回空错误码`() {
        val r = GateWeightHost.rank(emptyList(), GateWeightHost.SCHEMES[0], 3)
        assertEquals(GateWeightHost.ERR_EMPTY, r.errorCode)
    }

    @Test
    fun `高度含 NaN 判非法段`() {
        val segments = listOf(seg("a", Double.NaN, 1.0))
        val r = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 3)
        assertEquals(GateWeightHost.ERR_INVALID_SEGMENT, r.errorCode)
    }

    // 高度 +Inf 不命中 NaN 与负比较，仍须判非法段，不得钳满格进排序。
    @Test
    fun `高度含 Inf 判非法段`() {
        val segments = listOf(seg("a", Double.POSITIVE_INFINITY, 1.0))
        val r = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 3)
        assertEquals(GateWeightHost.ERR_INVALID_SEGMENT, r.errorCode)
    }

    @Test
    fun `厚度为负判非法段`() {
        val segments = listOf(seg("a", 3.0, -0.5))
        val r = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 3)
        assertEquals(GateWeightHost.ERR_INVALID_SEGMENT, r.errorCode)
    }

    @Test
    fun `空 id 判非法段`() {
        val segments = listOf(seg("  ", 3.0, 1.0))
        val r = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 3)
        assertEquals(GateWeightHost.ERR_INVALID_SEGMENT, r.errorCode)
    }

    @Test
    fun `两套方案切换榜首可以不同`() {
        val segments = listOf(seg("a", 10.0, 1.0), seg("b", 5.0, 3.0))
        val byHeight = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[0], 2)
        val balanced = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 2)
        assertEquals("a", byHeight.top.first().id)
        assertEquals("b", balanced.top.first().id)
        assertTrue(GateWeightStats.schemeAgreement(byHeight, balanced).not())
    }

    @Test
    fun `贡献分解两侧合计等于总分`() {
        val segments = listOf(seg("a", 8.0, 2.0))
        val r = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 1)
        val s = r.top.first()
        assertEquals(s.score, s.heightContrib + s.thicknessContrib, 1.0e-9)
    }

    @Test
    fun `超基准高度归一化截断为满分`() {
        assertEquals(1.0, GateWeightHost.normalizeHeight(100.0), 1.0e-9)
        assertEquals(1.0, GateWeightHost.normalizeThickness(9.0), 1.0e-9)
    }

    @Test
    fun `同输入两次排序一致幂等`() {
        val segments = listOf(seg("a", 5.0, 1.0), seg("b", 3.0, 2.0))
        val first = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 2)
        val second = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 2)
        assertEquals(first, second)
    }

    @Test
    fun `极大数值不崩且归一化有效`() {
        val segments = listOf(seg("a", 1.0e12, 1.0e12), seg("b", 1.0, 1.0))
        val r = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 2)
        assertEquals(GateWeightHost.ERR_OK, r.errorCode)
        assertTrue(r.top.first().score <= 1.0 + 1.0e-9)
    }

    @Test
    fun `同分按 id 字典序升序确定名次`() {
        val segments = listOf(seg("z", 3.0, 1.0), seg("a", 3.0, 1.0))
        val r = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 2)
        assertEquals("a", r.top.first().id)
        assertEquals("z", r.top[1].id)
    }

    @Test
    fun `方案名查不到回落高权重方案`() {
        val scheme = GateWeightHost.schemeByName("unknown")
        assertEquals(SCHEME_HEIGHT_FIRST, scheme.name)
    }

    @Test
    fun `批次汇总贡献占比互补`() {
        val segments = listOf(seg("a", 8.0, 1.0), seg("b", 2.0, 2.0))
        val r = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[0], 2)
        val snap = GateWeightStats.summarize(r)
        assertEquals(r.top.size, snap.topKSize)
        assertEquals(1.0, snap.heightShare + snap.thicknessShare, 1.0e-9)
    }

    @Test
    fun `空榜汇总返回确定快照不崩`() {
        val r = RankingResult(emptyList(), SCHEME_BALANCED, 0, GateWeightHost.ERR_EMPTY)
        val snap = GateWeightStats.summarize(r)
        assertEquals("", snap.topId)
        assertEquals(0.0, snap.avgScore, 1.0e-9)
    }

    @Test
    fun `归一化基准含等号保留中位数极差榜首领先复算`() {
        assertEquals(1.0, GateWeightHost.normalizeHeight(10.0), 1.0e-9)
        assertEquals(1.0, GateWeightHost.normalizeThickness(3.0), 1.0e-9)
        assertEquals(0.0, GateWeightHost.normalizeHeight(-1.0), 1.0e-9)

        val segments = listOf(seg("a", 4.0, 1.0), seg("b", 9.0, 2.5), seg("c", 2.0, 0.5))
        val r = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 3)
        val scored = GateWeightHost.allScored(segments, GateWeightHost.SCHEMES[1])
        assertEquals(0.3666667, GateWeightHost.medianScore(scored), 1.0e-4)
        assertEquals(0.6833333, GateWeightHost.scoreSpread(scored), 1.0e-4)
        assertEquals(0.5, GateWeightHost.topDominance(r.top), 1.0e-4)
        assertEquals(3, GateWeightHost.clampTopK(0, 3))
        assertEquals(3, GateWeightHost.clampTopK(4, 3))
    }

    @Test
    fun `方案权重自检与前缀重合名次明细回查`() {
        val heightFirst = GateWeightHost.SCHEMES[0]
        val balanced = GateWeightHost.SCHEMES[1]
        assertEquals(0.4, GateWeightHost.weightBias(heightFirst), 1.0e-9)
        assertFalse(GateWeightHost.isBalanced(heightFirst))
        assertEquals(0.0, GateWeightHost.weightBias(balanced), 1.0e-9)
        assertTrue(GateWeightHost.isBalanced(balanced))
        assertEquals(0.5, GateWeightHost.averageWeight(balanced), 1.0e-9)

        val segments = listOf(seg("a", 10.0, 1.0), seg("b", 5.0, 3.0))
        val byHeight = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[0], 2)
        val byBalanced = GateWeightHost.rank(segments, GateWeightHost.SCHEMES[1], 2)
        assertEquals(0, GateWeightStats.commonPrefix(byHeight, byBalanced))
        assertEquals("b", GateWeightHost.scoreAtRank(byBalanced, 1)?.id)
        assertEquals("a", GateWeightHost.scoreAtId(byHeight, "a")?.id)
    }
}
