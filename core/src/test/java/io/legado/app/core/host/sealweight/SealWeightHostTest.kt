package io.legado.app.core.host.sealweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序验收：覆盖正常排序、TopK 截断、两套权重切换、贡献分解、非法入参与统计对照。
 */
class SealWeightHostTest {

    private fun route(id: String, miles: Double, deadline: Double) =
        WeightRoute(routeId = id, miles = miles, deadlineHours = deadline)

    @Test
    fun `两维皆优的线路排在最前`() {
        val routes = listOf(route("甲", 5.0, 1.0), route("乙", 20.0, 3.0))
        val r = SealWeightHost.rank(routes, WeightScheme.DISTANCE_FIRST, 2)
        assertTrue(r.isOk)
        assertEquals("甲", r.ranking.first().routeId)
    }

    @Test
    fun `TopK 只保留前 k 条`() {
        val routes = listOf(route("甲", 5.0, 1.0), route("乙", 15.0, 2.0), route("丙", 25.0, 3.0))
        val r = SealWeightHost.rank(routes, WeightScheme.TIME_FIRST, 2)
        assertEquals(2, r.topK.size)
        assertEquals(3, r.ranking.size)
    }

    @Test
    fun `程距优先时短里程紧时限冲突下短里程胜出`() {
        val routes = listOf(route("甲", 5.0, 5.0), route("乙", 25.0, 1.0), route("丙", 15.0, 3.0))
        val r = SealWeightHost.rank(routes, WeightScheme.DISTANCE_FIRST, 3)
        assertEquals("甲", r.ranking.first().routeId)
    }

    @Test
    fun `时限优先时长里程松时限冲突下松时限胜出`() {
        val routes = listOf(route("甲", 5.0, 5.0), route("乙", 25.0, 1.0), route("丙", 15.0, 3.0))
        val r = SealWeightHost.rank(routes, WeightScheme.TIME_FIRST, 3)
        assertEquals("乙", r.ranking.first().routeId)
    }

    @Test
    fun `贡献分解两部分之和等于总分`() {
        val routes = listOf(route("甲", 5.0, 1.0), route("乙", 20.0, 3.0))
        val r = SealWeightHost.rank(routes, WeightScheme.DISTANCE_FIRST, 2)
        for (item in r.ranking) {
            val c = item.contribution
            assertEquals(c.totalScore, c.distancePart + c.timePart, 1e-9)
            assertEquals(item.score, c.totalScore, 1e-9)
        }
    }

    @Test
    fun `空表回 EMPTY 且列表非空对象`() {
        val r = SealWeightHost.rank(emptyList(), WeightScheme.DISTANCE_FIRST, 3)
        assertNotNull(r)
        assertEquals(WeightErrorCode.EMPTY, r.code)
        assertTrue(r.ranking.isEmpty())
    }

    @Test
    fun `NaN 数值回 NON_FINITE`() {
        val routes = listOf(route("甲", Double.NaN, 1.0))
        val r = SealWeightHost.rank(routes, WeightScheme.DISTANCE_FIRST, 1)
        assertEquals(WeightErrorCode.NON_FINITE, r.code)
    }

    @Test
    fun `负里程回 NEGATIVE_MILES`() {
        val routes = listOf(route("甲", -2.0, 1.0))
        val r = SealWeightHost.rank(routes, WeightScheme.DISTANCE_FIRST, 1)
        assertEquals(WeightErrorCode.NEGATIVE_MILES, r.code)
    }

    @Test
    fun `负时限回 NEGATIVE_DEADLINE`() {
        val routes = listOf(route("甲", 2.0, -1.0))
        val r = SealWeightHost.rank(routes, WeightScheme.DISTANCE_FIRST, 1)
        assertEquals(WeightErrorCode.NEGATIVE_DEADLINE, r.code)
    }

    @Test
    fun `K 小于一回 INVALID_K`() {
        val routes = listOf(route("甲", 2.0, 1.0))
        val r = SealWeightHost.rank(routes, WeightScheme.DISTANCE_FIRST, 0)
        assertEquals(WeightErrorCode.INVALID_K, r.code)
    }

    @Test
    fun `单条线路极差为零时归一化不崩且分数为零`() {
        val routes = listOf(route("甲", 8.0, 2.0))
        val r = SealWeightHost.rank(routes, WeightScheme.TIME_FIRST, 1)
        assertTrue(r.isOk)
        assertEquals(0.0, r.ranking.first().score, 1e-9)
    }

    @Test
    fun `同一批次两套权重各排一次结果均可复现即幂等`() {
        val routes = listOf(route("甲", 5.0, 2.0), route("乙", 18.0, 4.0))
        val first = SealWeightHost.rank(routes, WeightScheme.TIME_FIRST, 2)
        val second = SealWeightHost.rank(routes, WeightScheme.TIME_FIRST, 2)
        assertEquals(first.ranking.map { it.routeId }, second.ranking.map { it.routeId })
    }

    @Test
    fun `同分按 routeId 升序稳定兜底`() {
        val routes = listOf(route("乙", 10.0, 2.0), route("甲", 10.0, 2.0))
        val r = SealWeightHost.rank(routes, WeightScheme.DISTANCE_FIRST, 2)
        // 同分按 routeId 码点升序：乙 U+4E59 < 甲 U+7532，故首为乙。
        assertEquals("乙", r.ranking.first().routeId)
    }

    @Test
    fun `两套方案首名在冲突场景下不同`() {
        val routes = listOf(route("甲", 5.0, 5.0), route("乙", 25.0, 1.0))
        val byMiles = SealWeightHost.rank(routes, WeightScheme.DISTANCE_FIRST, 2)
        val byTime = SealWeightHost.rank(routes, WeightScheme.TIME_FIRST, 2)
        assertTrue(byMiles.ranking.first().routeId != byTime.ranking.first().routeId)
    }

    @Test
    fun `统计最佳最差分差为极差`() {
        val routes = listOf(route("甲", 5.0, 1.0), route("乙", 25.0, 5.0))
        val r = SealWeightHost.rank(routes, WeightScheme.DISTANCE_FIRST, 2)
        val stats = SealWeightStats.summarize(r.ranking)
        assertEquals(2, stats.routeCount)
        assertEquals(stats.worstScore - stats.bestScore, stats.scoreGap, 1e-9)
    }

    @Test
    fun `两方案 TopK 交集按单号集合计算`() {
        val routes = listOf(route("甲", 5.0, 5.0), route("乙", 25.0, 1.0), route("丙", 15.0, 3.0))
        val byMiles = SealWeightHost.rank(routes, WeightScheme.DISTANCE_FIRST, 2)
        val byTime = SealWeightHost.rank(routes, WeightScheme.TIME_FIRST, 2)
        val cmp = SealWeightStats.compare(byMiles.ranking, byTime.ranking, 2)
        assertTrue(cmp.topKOverlap in 0..2)
        assertEquals(3, cmp.firstOrder.size)
    }

    @Test
    fun `K 大于线路数时取全部不补空位`() {
        val routes = listOf(route("甲", 5.0, 1.0))
        val r = SealWeightHost.rank(routes, WeightScheme.DISTANCE_FIRST, 9)
        assertEquals(1, r.topK.size)
    }

    @Test
    fun `极大里程与时限不崩`() {
        val routes = listOf(route("甲", 1.0e12, 1.0e12), route("乙", 1.0, 1.0))
        val r = SealWeightHost.rank(routes, WeightScheme.TIME_FIRST, 2)
        assertTrue(r.isOk)
        assertEquals(2, r.ranking.size)
    }

    // 主路径：两套预设权重单维在 0–1 且之和为 1，自检通过。
    @Test
    fun `preset schemes pass weight self check`() {
        assertTrue(SealWeightHost.schemeIsValid(WeightScheme.DISTANCE_FIRST))
        assertTrue(SealWeightHost.schemeIsValid(WeightScheme.TIME_FIRST))
    }

    // 边界：0.20 落优先档，0.90 落备选档。
    @Test
    fun `score band maps low to preferred and high to reserve`() {
        assertEquals(ScoreBand.PREFERRED, SealWeightHost.bandOf(0.20))
        assertEquals(ScoreBand.RESERVE, SealWeightHost.bandOf(0.90))
    }
}
