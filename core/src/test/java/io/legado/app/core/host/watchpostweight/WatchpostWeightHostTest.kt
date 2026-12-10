package io.legado.app.core.host.watchpostweight

import io.legado.app.core.host.watchpostweight.ScoreBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * watchpostweight 单元测试。
 * 覆盖：正常排序、两套方案切换、TopK 截断、贡献分解、非法入参、幂等、空态、并列确定性。
 */
class WatchpostWeightHostTest {

    private fun route(id: String, dist: Double, delay: Double) =
        WeightRoute(id = id, distanceKm = dist, delaySeconds = delay)

    @Test
    fun `等权方案下近距低时延线路居前`() {
        val routes = listOf(route("A", 10.0, 10.0), route("B", 30.0, 30.0))
        val ranked = WatchpostWeightHost.rank(routes, WeightScheme.EQUAL)
        assertEquals("A", ranked.first().id)
    }

    @Test
    fun `时延优先方案下低时延线路压过近距线路`() {
        val routes = listOf(route("A", 10.0, 30.0), route("B", 30.0, 10.0))
        val ranked = WatchpostWeightHost.rank(routes, WeightScheme.LATENCY_FIRST)
        assertEquals("B", ranked.first().id)
    }

    @Test
    fun `两套方案权重和均为一`() {
        for (scheme in WatchpostWeightHost.schemes()) {
            assertEquals(1.0, scheme.wDist + scheme.wDelay, 1e-9)
        }
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val routes = listOf(route("A", 5.0, 5.0), route("B", 10.0, 10.0), route("C", 15.0, 15.0))
        val top = WatchpostWeightHost.topK(routes, WeightScheme.EQUAL, 2)
        assertEquals(2, top.size)
    }

    @Test
    fun `贡献分解两部分之和等于总分`() {
        val routes = listOf(route("A", 12.0, 20.0), route("B", 24.0, 8.0))
        val scored = WatchpostWeightHost.rank(routes, WeightScheme.LATENCY_FIRST)
        for (r in scored.filter { it.valid }) {
            assertEquals(r.totalScore, r.distPart + r.delayPart, 1e-9)
        }
    }

    @Test
    fun `负距离线路标记非法`() {
        val scored = WatchpostWeightHost.rank(listOf(route("A", -1.0, 10.0)), WeightScheme.EQUAL)
        assertTrue(scored.first().valid.not())
        assertEquals(0, scored.first().rank)
    }

    @Test
    fun `NaN 时延线路标记非法`() {
        val scored = WatchpostWeightHost.rank(
            listOf(route("A", 10.0, Double.NaN)),
            WeightScheme.EQUAL
        )
        assertTrue(scored.first().valid.not())
    }

    @Test
    fun `空标识线路标记非法`() {
        val scored = WatchpostWeightHost.rank(listOf(route("  ", 10.0, 10.0)), WeightScheme.EQUAL)
        assertTrue(scored.first().valid.not())
    }

    @Test
    fun `同一批次重复排序结果一致（幂等）`() {
        val routes = listOf(route("A", 10.0, 20.0), route("B", 20.0, 10.0))
        assertEquals(
            WatchpostWeightHost.rank(routes, WeightScheme.EQUAL),
            WatchpostWeightHost.rank(routes, WeightScheme.EQUAL)
        )
    }

    @Test
    fun `两套方案汇总可分别取得`() {
        val routes = listOf(route("A", 10.0, 30.0), route("B", 30.0, 10.0))
        val comparison = WatchpostWeightStats.compareSchemes(routes)
        assertEquals(2, comparison.size)
        assertTrue(comparison.containsKey(WeightScheme.EQUAL.label))
        assertTrue(comparison.containsKey(WeightScheme.LATENCY_FIRST.label))
    }

    @Test
    fun `汇总给出均分与榜首`() {
        val routes = listOf(route("A", 10.0, 10.0), route("B", 20.0, 20.0))
        val summary = WatchpostWeightStats.summarize(
            WatchpostWeightHost.rank(routes, WeightScheme.EQUAL)
        )
        assertEquals(2, summary.validCount)
        assertEquals("A", summary.bestId)
        assertTrue(summary.avgScore > 0.0)
    }

    @Test
    fun `空批汇总返回零值不抛异常`() {
        val summary = WatchpostWeightStats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals("", summary.bestId)
        assertEquals(0.0, summary.avgScore, 1e-9)
    }

    @Test
    fun `有效线路排在非法线路之前`() {
        val routes = listOf(route("X", -5.0, 5.0), route("A", 10.0, 10.0))
        val ranked = WatchpostWeightHost.rank(routes, WeightScheme.EQUAL)
        assertEquals("A", ranked.first().id)
    }

    @Test
    fun `有效线路贡献分解均非负`() {
        val routes = listOf(route("A", 10.0, 10.0), route("B", 20.0, 20.0))
        for (r in WatchpostWeightHost.rank(routes, WeightScheme.EQUAL).filter { it.valid }) {
            assertTrue(r.distPart >= 0.0)
            assertTrue(r.delayPart >= 0.0)
        }
    }

    @Test
    fun `K 非正返回空榜单`() {
        val routes = listOf(route("A", 10.0, 10.0))
        assertTrue(WatchpostWeightHost.topK(routes, WeightScheme.EQUAL, 0).isEmpty())
    }

    @Test
    fun `并列时按标识升序保证确定性`() {
        val routes = listOf(route("B", 10.0, 10.0), route("A", 10.0, 10.0))
        val ranked = WatchpostWeightHost.rank(routes, WeightScheme.EQUAL)
        assertEquals("A", ranked.first().id)
    }

    @Test
    fun `非法线路条数可统计`() {
        val routes = listOf(route("A", 10.0, 10.0), route("", 5.0, 5.0))
        val scored = WatchpostWeightHost.rank(routes, WeightScheme.EQUAL)
        assertEquals(1, WatchpostWeightStats.invalidCount(scored))
    }

    @Test
    fun `topK excludes invalid routes`() {
        val routes = listOf(route("A", 10.0, 10.0), route("", 5.0, 5.0))
        val top = WatchpostWeightHost.topK(routes, WeightScheme.EQUAL, 2)
        assertEquals(1, top.size)
        assertTrue(top.all { it.valid })
    }

    @Test
    fun `invalid rate and valid rate complement each other`() {
        val routes = listOf(route("A", 10.0, 10.0), route("", 5.0, 5.0))
        val scored = WatchpostWeightHost.rank(routes, WeightScheme.EQUAL)
        assertEquals(
            WatchpostWeightStats.validRate(scored) + WatchpostWeightStats.invalidRate(scored),
            1.0,
            1e-9
        )
    }

    @Test
    fun `empty batch best route empty and rankOf zero`() {
        assertEquals("", WatchpostWeightHost.bestRoute(emptyList(), WeightScheme.EQUAL))
        assertEquals(0, WatchpostWeightHost.rankOf("X", emptyList(), WeightScheme.EQUAL))
    }

    @Test
    fun `bandOf splits by score thresholds`() {
        assertEquals(ScoreBand.TOP, WatchpostWeightHost.bandOf(0.8))
        assertEquals(ScoreBand.USABLE, WatchpostWeightHost.bandOf(0.5))
        assertEquals(ScoreBand.WEAK, WatchpostWeightHost.bandOf(0.1))
    }
}
