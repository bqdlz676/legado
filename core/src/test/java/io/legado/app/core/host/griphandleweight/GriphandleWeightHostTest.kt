package io.legado.app.core.host.griphandleweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖正常排序、两套权重、TopK 截断、贡献分解、非法入参、
 * 全同批次除零防护、幂等、并列兜底与空态汇总。
 */
class GriphandleWeightHostTest {

    private fun batch() = listOf(
        GriphandleWeightItem("A", 300.0, 5.0),
        GriphandleWeightItem("B", 200.0, 3.0),
        GriphandleWeightItem("C", 100.0, 8.0)
    )

    @Test
    fun `正常批次按分数降序排列`() {
        val r = GriphandleWeightHost.rank(batch(), GriphandleWeightScheme.BALANCED, 3)
        assertEquals(listOf("A", "B", "C"), r.topK.map { it.id })
    }

    @Test
    fun `承重最高条目承重段归一化占比居前`() {
        val r = GriphandleWeightHost.rank(batch(), GriphandleWeightScheme.LOAD_FIRST, 3)
        val top = r.topK.first()
        assertEquals("A", top.id)
        assertTrue(top.loadShare >= top.hourShare)
    }

    @Test
    fun `工时最短条目工时段得分占优`() {
        val r = GriphandleWeightHost.rank(batch(), GriphandleWeightScheme.BALANCED, 3)
        val b = r.topK.first { it.id == "B" }
        assertTrue(b.hourShare > b.loadShare)
    }

    @Test
    fun `均衡方案权重各半`() {
        assertEquals(0.5, GriphandleWeightScheme.BALANCED.weightLoad, 1e-12)
        assertEquals(0.5, GriphandleWeightScheme.BALANCED.weightHour, 1e-12)
    }

    @Test
    fun `承重优先方案承重权重七成`() {
        assertEquals(0.7, GriphandleWeightScheme.LOAD_FIRST.weightLoad, 1e-12)
        assertEquals(0.3, GriphandleWeightScheme.LOAD_FIRST.weightHour, 1e-12)
    }

    @Test
    fun `TopK 截断到指定榜长`() {
        val r = GriphandleWeightHost.rank(batch(), GriphandleWeightScheme.BALANCED, 2)
        assertEquals(2, r.topK.size)
        assertEquals(listOf("A", "B"), r.topK.map { it.id })
    }

    @Test
    fun `每条贡献分解两段占比之和约为一`() {
        val r = GriphandleWeightHost.rank(batch(), GriphandleWeightScheme.BALANCED, 3)
        r.topK.forEach {
            // score=0 条目两段占比兜底 0（Host.kt:43-44 除零保护）；score>0 条目两段占比之和为 1
            if (it.score > 0.0) assertEquals(1.0, it.loadShare + it.hourShare, 1e-9)
            else assertEquals(0.0, it.loadShare + it.hourShare, 1e-9)
        }
    }

    @Test
    fun `承重段占比非负`() {
        val r = GriphandleWeightHost.rank(batch(), GriphandleWeightScheme.BALANCED, 3)
        assertTrue(r.topK.all { it.loadShare >= 0.0 && it.hourShare >= 0.0 })
    }

    @Test
    fun `空批次返回错误码`() {
        val r = GriphandleWeightHost.rank(emptyList(), GriphandleWeightScheme.BALANCED, 3)
        assertEquals(GriphandleWeightCodes.ERR_EMPTY, r.code)
    }

    @Test
    fun `positiveInf load rejected as nan code and empty top`() {
        val items = listOf(GriphandleWeightItem("X", Double.POSITIVE_INFINITY, 4.0))
        val r = GriphandleWeightHost.rank(items, GriphandleWeightScheme.BALANCED, 3)
        assertEquals(GriphandleWeightCodes.ERR_NAN, r.code)
        assertTrue(r.topK.isEmpty())
    }

    @Test
    fun `negativeInf hours rejected without NaN share`() {
        val items = listOf(GriphandleWeightItem("X", 200.0, Double.NEGATIVE_INFINITY))
        val r = GriphandleWeightHost.rank(items, GriphandleWeightScheme.BALANCED, 3)
        assertEquals(GriphandleWeightCodes.ERR_NAN, r.code)
        assertTrue(r.topK.isEmpty())
    }

    @Test
    fun `NaN 字段返回错误码`() {
        val items = listOf(GriphandleWeightItem("X", Double.NaN, 4.0))
        val r = GriphandleWeightHost.rank(items, GriphandleWeightScheme.BALANCED, 3)
        assertEquals(GriphandleWeightCodes.ERR_NAN, r.code)
    }

    @Test
    fun `负工时返回错误码`() {
        val items = listOf(GriphandleWeightItem("X", 200.0, -1.0))
        val r = GriphandleWeightHost.rank(items, GriphandleWeightScheme.BALANCED, 3)
        assertEquals(GriphandleWeightCodes.ERR_NON_POSITIVE, r.code)
    }

    @Test
    fun `全同批次归一化不除零且分数为一`() {
        val items = listOf(
            GriphandleWeightItem("P", 200.0, 4.0),
            GriphandleWeightItem("Q", 200.0, 4.0)
        )
        val r = GriphandleWeightHost.rank(items, GriphandleWeightScheme.BALANCED, 2)
        assertEquals(GriphandleWeightCodes.OK, r.code)
        assertTrue(r.topK.all { it.score == 1.0 })
    }

    @Test
    fun `同方案重复排序结果一致（幂等）`() {
        val first = GriphandleWeightHost.rank(batch(), GriphandleWeightScheme.BALANCED, 3)
        val second = GriphandleWeightHost.rank(batch(), GriphandleWeightScheme.BALANCED, 3)
        assertEquals(first.topK.map { it.id }, second.topK.map { it.id })
    }

    @Test
    fun `并列分数按 id 升序兜底`() {
        val items = listOf(
            GriphandleWeightItem("b", 200.0, 4.0),
            GriphandleWeightItem("a", 200.0, 4.0)
        )
        val r = GriphandleWeightHost.rank(items, GriphandleWeightScheme.BALANCED, 2)
        assertEquals(listOf("a", "b"), r.topK.map { it.id })
    }

    @Test
    fun `汇总统计承重主导条目数`() {
        val r = GriphandleWeightHost.rank(batch(), GriphandleWeightScheme.LOAD_FIRST, 3)
        val s = GriphandleWeightStats.summarize(r)
        assertEquals(3, s.listedCount)
        assertTrue(s.loadDominantCount >= 1)
    }

    @Test
    fun `榜首条目归入品级档`() {
        val r = GriphandleWeightHost.rank(batch(), GriphandleWeightScheme.BALANCED, 3)
        assertTrue(r.topK.all { it.bandLabel.isNotEmpty() })
    }

    @Test
    fun `名次表 id 对应一名次`() {
        val map = GriphandleWeightHost.rankMap(batch(), GriphandleWeightScheme.BALANCED)
        assertEquals(3, map.size)
        assertEquals(1, map["A"])
    }

    @Test
    fun `两套方案位次移动可量化`() {
        val first = GriphandleWeightHost.rankMap(batch(), GriphandleWeightScheme.BALANCED)
        val second = GriphandleWeightHost.rankMap(batch(), GriphandleWeightScheme.LOAD_FIRST)
        val shift = GriphandleWeightHost.averageRankShift(first, second)
        assertTrue(shift >= 0.0)
    }

    @Test
    fun `汇总品级计数四档对齐`() {
        val r = GriphandleWeightHost.rank(batch(), GriphandleWeightScheme.BALANCED, 3)
        val s = GriphandleWeightStats.summarize(r)
        assertEquals(4, s.bandCounts.size)
        assertEquals(3, s.bandCounts.sum())
    }

    @Test
    fun `空批次汇总为全零确定对象`() {
        val empty = GriphandleWeightResult(
            GriphandleWeightCodes.ERR_EMPTY, "均衡", emptyList(), 0, ""
        )
        val s = GriphandleWeightStats.summarize(empty)
        assertEquals(0, s.listedCount)
        assertEquals(0.0, s.topScore, 1e-12)
        assertEquals(0, GriphandleWeightStats.schemeAgreement(emptyList(), emptyList()))
    }

    // 边界 · 承重低于弱线标记弱件，高于弱线不标。
    @Test
    fun `weak load below threshold flagged`() {
        val r = GriphandleWeightHost.rank(batch(), GriphandleWeightScheme.BALANCED, 3)
        val c = r.topK.first { it.id == "C" }
        val a = r.topK.first { it.id == "A" }
        assertTrue(c.weakFlag)
        assertTrue(!a.weakFlag)
    }

    // 边界 · 榜长为负夹到一名。
    @Test
    fun `negative K clamped to one`() {
        val r = GriphandleWeightHost.rank(batch(), GriphandleWeightScheme.BALANCED, -1)
        assertEquals(1, r.topK.size)
        assertEquals(1, r.topK.first().rank)
    }
}
