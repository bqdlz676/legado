package io.legado.app.core.host.wedgeblockweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序宿主测试：覆盖正常排序、两套方案切换、TopK 切片、
 * 贡献分解、空态、非法剔除、并列与幂等。时间戳统一取 3000L。
 */
class WedgeblockweightHostTest {

    private val host = WedgeblockweightHost()
    private val nowMs = 3000L

    private fun sampleEntries(): List<WorkshopEntry> = listOf(
        WorkshopEntry("a", "甲坊", 0.60, 10.0),
        WorkshopEntry("b", "乙坊", 0.20, 3.0),
        WorkshopEntry("c", "丙坊", 0.40, 6.0)
    )

    @Test
    fun `排序后首名综合分不低于末名`() {
        val state = host.rank(sampleEntries(), WeightScheme.BALANCED, 3, nowMs)
        assertTrue(state.items.first().composite >= state.items.last().composite)
    }

    @Test
    fun `均衡方案两维权重之和为一`() {
        val scheme = WeightScheme.BALANCED
        assertEquals(1.0, scheme.yieldWeight + scheme.timeWeight, 1.0e-9)
    }

    @Test
    fun `出油优先方案两维权重之和为一`() {
        val scheme = WeightScheme.YIELD_FIRST
        assertEquals(1.0, scheme.yieldWeight + scheme.timeWeight, 1.0e-9)
    }

    @Test
    fun `方案切换改变榜首次序`() {
        val balanced = host.rank(sampleEntries(), WeightScheme.BALANCED, 1, nowMs)
        val yieldFirst = host.rank(sampleEntries(), WeightScheme.YIELD_FIRST, 1, nowMs)
        assertEquals("c", balanced.topK.first().entry.id)
        assertEquals("a", yieldFirst.topK.first().entry.id)
    }

    @Test
    fun `TopK 切片数量等于指定 k`() {
        val state = host.rank(sampleEntries(), WeightScheme.BALANCED, 2, nowMs)
        assertEquals(2, state.topK.size)
    }

    @Test
    fun `逐条贡献占比之和约为一`() {
        val state = host.rank(sampleEntries(), WeightScheme.BALANCED, 3, nowMs)
        state.items.forEach { item ->
            assertEquals(1.0, item.yieldShare + item.timeShare, 1.0e-9)
        }
    }

    @Test
    fun `出油段贡献占比非负`() {
        val state = host.rank(sampleEntries(), WeightScheme.YIELD_FIRST, 3, nowMs)
        state.items.forEach { assertTrue(it.yieldShare >= 0.0) }
    }

    @Test
    fun `工时段贡献占比非负`() {
        val state = host.rank(sampleEntries(), WeightScheme.YIELD_FIRST, 3, nowMs)
        state.items.forEach { assertTrue(it.timeShare >= 0.0) }
    }

    @Test
    fun `空列表返回空态不抛异常`() {
        val state = host.rank(emptyList(), WeightScheme.BALANCED, 3, nowMs)
        assertTrue(state.items.isEmpty())
        assertEquals(WeightError.EmptyEntries, state.error)
    }

    @Test
    fun `单条目排名第一`() {
        val single = listOf(WorkshopEntry("x", "独坊", 0.35, 5.0))
        val state = host.rank(single, WeightScheme.BALANCED, 3, nowMs)
        assertEquals(1, state.items.first().rank)
        assertEquals("x", state.topK.first().entry.id)
    }

    @Test
    fun `全部等值并列时名次连续`() {
        val tied = listOf(
            WorkshopEntry("m", "甲", 0.30, 5.0),
            WorkshopEntry("n", "乙", 0.30, 5.0),
            WorkshopEntry("o", "丙", 0.30, 5.0)
        )
        val state = host.rank(tied, WeightScheme.BALANCED, 3, nowMs)
        assertEquals(1, state.items[0].rank)
        assertEquals(2, state.items[1].rank)
        assertEquals(3, state.items[2].rank)
    }

    @Test
    fun `出油率为 NaN 的条目被剔除`() {
        val mixed = listOf(
            WorkshopEntry("ok", "正坊", 0.30, 5.0),
            WorkshopEntry("nan", "坏坊", Double.NaN, 5.0)
        )
        val state = host.rank(mixed, WeightScheme.BALANCED, 3, nowMs)
        assertEquals(1, state.items.size)
        assertEquals(1, state.rejected.size)
        assertEquals("nan", state.rejected.first().id)
    }

    @Test
    fun `零工时条目被剔除`() {
        val mixed = listOf(
            WorkshopEntry("ok", "正坊", 0.30, 5.0),
            WorkshopEntry("zero", "零工", 0.30, 0.0)
        )
        val state = host.rank(mixed, WeightScheme.BALANCED, 3, nowMs)
        assertEquals(1, state.rejected.size)
    }

    @Test
    fun `负工时条目被剔除`() {
        val mixed = listOf(
            WorkshopEntry("ok", "正坊", 0.30, 5.0),
            WorkshopEntry("neg", "负工", 0.30, -2.0)
        )
        val state = host.rank(mixed, WeightScheme.BALANCED, 3, nowMs)
        assertEquals(1, state.rejected.size)
    }

    @Test
    fun `TopK 超过条目数时返回全部`() {
        val state = host.rank(sampleEntries(), WeightScheme.BALANCED, 10, nowMs)
        assertEquals(3, state.topK.size)
    }

    @Test
    fun `相同入参两次排序结果等值幂等`() {
        val first = host.rank(sampleEntries(), WeightScheme.BALANCED, 3, nowMs)
        val second = host.rank(sampleEntries(), WeightScheme.BALANCED, 3, nowMs)
        assertEquals(first.items.map { it.entry.id }, second.items.map { it.entry.id })
        assertEquals(first.items.first().composite, second.items.first().composite, 1.0e-9)
    }

    @Test
    fun `综合分落在零到一之间`() {
        val state = host.rank(sampleEntries(), WeightScheme.YIELD_FIRST, 3, nowMs)
        state.items.forEach { item ->
            assertTrue(item.composite >= 0.0)
            assertTrue(item.composite <= 1.0)
        }
    }

    @Test
    fun `前列条目分组为 TOP`() {
        val state = host.rank(sampleEntries(), WeightScheme.BALANCED, 3, nowMs)
        assertEquals(RankBand.TOP, state.items.first().band)
    }

    @Test
    fun `两维归一化分落在零到一之间`() {
        val state = host.rank(sampleEntries(), WeightScheme.BALANCED, 3, nowMs)
        state.items.forEach {
            assertTrue(it.yieldNorm >= 0.0)
            assertTrue(it.yieldNorm <= 1.0)
            assertTrue(it.timeNorm >= 0.0)
            assertTrue(it.timeNorm <= 1.0)
        }
    }

    @Test
    fun `方案对比逐条给出名次变动`() {
        val moves = host.compareSchemes(sampleEntries(), nowMs)
        assertEquals(3, moves.size)
        val a = moves.first { it.id == "a" }
        assertTrue(a.move >= 0)
    }

    @Test
    fun `统计件记录合法与剔除计数`() {
        val mixed = listOf(
            WorkshopEntry("ok", "正坊", 0.30, 5.0),
            WorkshopEntry("bad", "坏坊", 0.30, -1.0)
        )
        host.rank(mixed, WeightScheme.BALANCED, 3, nowMs)
        val stats = host.stats()
        assertEquals(1, stats.rankedCount)
        assertEquals(1, stats.rejectedCount)
    }

    @Test
    fun `全非法条目落 AllInvalid 空态`() {
        val allBad = listOf(
            WorkshopEntry("n1", "坏坊", Double.NaN, 5.0),
            WorkshopEntry("n2", "坏坊", 0.30, -1.0)
        )
        val state = host.rank(allBad, WeightScheme.BALANCED, 3, nowMs)
        assertEquals(WeightError.AllInvalid, state.error)
        assertTrue(state.items.isEmpty())
        assertEquals(2, state.rejected.size)
    }

    @Test
    fun `reset 清空排名计数与榜首`() {
        host.rank(sampleEntries(), WeightScheme.BALANCED, 3, nowMs)
        host.reset(nowMs)
        val stats = host.stats()
        assertEquals(0, stats.rankedCount)
        assertEquals(null, stats.top1Id)
    }

    @Test
    fun `合法占比等于合法除以整批`() {
        val mixed = listOf(
            WorkshopEntry("ok", "正坊", 0.30, 5.0),
            WorkshopEntry("bad", "坏坊", 0.30, -1.0)
        )
        host.rank(mixed, WeightScheme.BALANCED, 3, nowMs)
        assertEquals(0.5, host.stats().validRatio(), 1.0e-9)
    }

    @Test
    fun `空态统计合法占比归零`() {
        assertEquals(0.0, WedgeblockweightStats.Empty.validRatio(), 1.0e-9)
    }
}
