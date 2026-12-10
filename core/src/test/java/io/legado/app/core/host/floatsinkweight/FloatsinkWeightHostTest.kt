package io.legado.app.core.host.floatsinkweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序测试：正例排序、TopK 切片、贡献分解、空态/非法入参与幂等。 */
class FloatsinkWeightHostTest {

    private val host = FloatsinkWeightHost()

    private val sample = listOf(
        WeightItem("a", 100, 500.0),
        WeightItem("b", 50, 200.0),
        WeightItem("c", 200, 900.0),
        WeightItem("d", 80, 300.0)
    )

    @Test
    fun `均衡方案全量排序就绪`() {
        val state = host.rank(sample, WeightScheme.BALANCED, 2)
        assertTrue(state is WeightState.Ready)
        assertEquals(4, (state as WeightState.Ready).ranked.size)
    }

    @Test
    fun `TopK 切片条数不超清单`() {
        val state = host.rank(sample, WeightScheme.BALANCED, 2)
        assertEquals(2, (state as WeightState.Ready).topK.size)
    }

    @Test
    fun `榜首综合分最高且名次连续`() {
        val state = host.rank(sample, WeightScheme.BALANCED, 4) as WeightState.Ready
        val scores = state.ranked.map { it.score }
        assertEquals(scores.sortedDescending(), scores)
        assertEquals(1, state.ranked.first().rank)
        assertEquals(4, state.ranked.last().rank)
    }

    @Test
    fun `每条两段占比都在零到一`() {
        val state = host.rank(sample, WeightScheme.FINE_FIRST, 4) as WeightState.Ready
        state.ranked.forEach { entry ->
            assertTrue(entry.meshShare in 0.0..1.0)
            assertTrue(entry.lineShare in 0.0..1.0)
        }
    }

    @Test
    fun `每条两段占比之和归一`() {
        val state = host.rank(sample, WeightScheme.BALANCED, 4) as WeightState.Ready
        state.ranked.forEach { entry ->
            assertEquals(1.0, entry.meshShare + entry.lineShare, 1e-9)
        }
    }

    @Test
    fun `空清单返回空态不抛异常`() {
        val state = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertTrue(state is WeightState.Empty)
    }

    @Test
    fun `单条目归一化不除零`() {
        val state = host.rank(listOf(WeightItem("solo", 10, 40.0)), WeightScheme.BALANCED, 1)
        val entry = (state as WeightState.Ready).ranked.first()
        assertTrue(entry.score.isFinite())
        assertEquals(1.0, entry.meshShare + entry.lineShare, 1e-9)
    }

    @Test
    fun `并列条目按编号升序破平`() {
        val tied = listOf(WeightItem("b", 10, 10.0), WeightItem("a", 10, 10.0))
        val state = host.rank(tied, WeightScheme.BALANCED, 2) as WeightState.Ready
        assertEquals("a", state.ranked.first().id)
        assertEquals("b", state.ranked.last().id)
    }

    @Test
    fun `耗线 NaN 判非有限`() {
        val bad = listOf(WeightItem("x", 10, Double.NaN))
        val state = host.rank(bad, WeightScheme.BALANCED, 1)
        assertEquals(WeightErrorCode.ItemNotFinite, (state as WeightState.Failed).code)
    }

    @Test
    fun `负目数判非法`() {
        val bad = listOf(WeightItem("x", -3, 10.0))
        val state = host.rank(bad, WeightScheme.BALANCED, 1)
        assertEquals(WeightErrorCode.MeshCountNegative, (state as WeightState.Failed).code)
    }

    @Test
    fun `负耗线判非法`() {
        val bad = listOf(WeightItem("x", 10, -1.0))
        val state = host.rank(bad, WeightScheme.BALANCED, 1)
        assertEquals(WeightErrorCode.LineNegative, (state as WeightState.Failed).code)
    }

    @Test
    fun `TopK 非正判非法`() {
        val state = host.rank(sample, WeightScheme.BALANCED, 0)
        assertEquals(WeightErrorCode.TopKNonPositive, (state as WeightState.Failed).code)
    }

    @Test
    fun `同清单两次排序幂等一致`() {
        assertEquals(host.rank(sample, WeightScheme.BALANCED, 3), host.rank(sample, WeightScheme.BALANCED, 3))
    }

    @Test
    fun `细目优先下高目条目压过高耗线条目`() {
        val items = listOf(WeightItem("fine", 300, 100.0), WeightItem("heavy", 100, 800.0))
        val state = host.rank(items, WeightScheme.FINE_FIRST, 2) as WeightState.Ready
        assertEquals("fine", state.ranked.first().id)
        assertEquals(WeightScheme.FINE_FIRST, state.scheme)
    }

    @Test
    fun `统计聚合器记录一次排序且空态基线非空`() {
        val accumulator = WeightStatsAccumulator()
        assertTrue(accumulator.isEmpty())
        val ready = host.rank(sample, WeightScheme.BALANCED, 2) as WeightState.Ready
        accumulator.record(ready)
        val stats = accumulator.snapshot()
        assertEquals(4, stats.totalItems)
        assertEquals(2, stats.topKSize)
        assertNotNull(WeightStats.Empty)
        assertTrue(accumulator.decompositionSanity())
    }

    @Test
    fun `均衡名次分数双维占比分档边界回查`() {
        val state = host.rank(sample, WeightScheme.BALANCED, 2) as WeightState.Ready
        assertEquals("c", state.ranked[0].id)
        assertEquals(1.0, state.ranked[0].score, 1e-9)
        assertEquals("b", state.ranked.last().id)
        assertEquals(listOf("c", "a"), host.topKIds(state))

        val a = state.ranked[1]
        assertTrue(host.isLineDominant(a))
        assertTrue(host.isMeshDominant(state.ranked[2]))
        assertTrue(host.rankGap(state.ranked[0], state.ranked.last()) > 0)
        assertTrue(host.rankGap(state.ranked.last(), state.ranked[0]) < 0)

        assertEquals("小网具", host.sizeBand(99))
        assertEquals("中网具", host.sizeBand(100))
        assertEquals("中网具", host.sizeBand(999))
        assertEquals("大网具", host.sizeBand(1000))
        assertEquals("省料", host.materialBand(199.9))
        assertEquals("用料", host.materialBand(200.0))
        assertEquals("用料", host.materialBand(799.9))
        assertEquals("费料", host.materialBand(800.0))
    }

    // 手算：非法判定目数 `<0`、耗线 `<0`，0 不小于零，含边界；单条零目数零耗线落 Ready。
    @Test
    fun `目数耗线恰为零仍合法`() {
        val state = host.rank(listOf(WeightItem("零", 0, 0.0)), WeightScheme.BALANCED, 1)
        assertTrue(state is WeightState.Ready)
        assertEquals(1, (state as WeightState.Ready).ranked.size)
    }

    // 手算：findInvalid 先判负再判有限，+Inf 非负但 `!isFinite()` 命中 ItemNotFinite。
    @Test
    fun `耗线正无穷判非有限`() {
        val bad = listOf(WeightItem("x", 10, Double.POSITIVE_INFINITY))
        val state = host.rank(bad, WeightScheme.BALANCED, 1)
        assertEquals(WeightErrorCode.ItemNotFinite, (state as WeightState.Failed).code)
    }

    @Test
    fun `聚合均分榜首前列合计与并列计数回查`() {
        val ready = host.rank(sample, WeightScheme.BALANCED, 2) as WeightState.Ready
        val acc = WeightStatsAccumulator()
        acc.record(ready)
        assertEquals(1.0, acc.snapshot().maxScore, 1e-9)
        assertEquals(163.0 / 420.0, acc.snapshot().avgScore, 1e-6)
        assertEquals(1, acc.tiedCount(ready))
        assertEquals(300L, host.topKMeshTotal(ready))
        assertEquals(1400.0, host.topKLineTotal(ready), 1e-9)
        assertEquals(Pair(0.5, 0.5), host.schemeWeights(WeightScheme.BALANCED))

        val tied = host.rank(
            listOf(WeightItem("b", 10, 10.0), WeightItem("a", 10, 10.0)),
            WeightScheme.BALANCED, 2
        ) as WeightState.Ready
        assertEquals(2, WeightStatsAccumulator().let { it.record(tied); it.tiedCount(tied) })
    }
}
