package io.legado.app.core.host.strapwear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖两方案排序、TopK 截断、贡献分解、空态/非法/坏 K、幂等与并列兜底。
 * 期望值按归一化口径手算，占比两路之和应贴近 1。
 */
class StrapWearHostTest {

    private val host = StrapWearHost()

    private fun sampleItems() = listOf(
        ClogItem("a", 80.0, 100.0),
        ClogItem("b", 60.0, 50.0),
        ClogItem("c", 90.0, 120.0)
    )

    @Test
    fun `均衡方案榜首为省木与耐踏折中最优`() {
        val result = host.rank(sampleItems(), 3, WeightScheme.BALANCED)
        assertEquals(RankCode.OK, result.code)
        assertEquals("b", result.entries.first().id)
    }

    @Test
    fun `省木优先方案榜首仍为低耗木条目`() {
        val result = host.rank(sampleItems(), 3, WeightScheme.WOOD_SAVER)
        assertEquals(RankCode.OK, result.code)
        assertEquals("b", result.entries.first().id)
    }

    @Test
    fun `TopK 截断只返前 K 条`() {
        val result = host.rank(sampleItems(), 1, WeightScheme.BALANCED)
        assertEquals(1, result.entries.size)
        assertEquals(1, result.entries.first().rank)
    }

    @Test
    fun `逐条两路贡献占比之和为一`() {
        val result = host.rank(sampleItems(), 3, WeightScheme.BALANCED)
        result.entries.forEach { entry ->
            assertEquals(1.0, entry.durabilityShare + entry.woodShare, 1e-9)
            assertTrue(entry.durabilityShare >= 0.0)
            assertTrue(entry.woodShare >= 0.0)
        }
    }

    @Test
    fun `耐踏段占比随方案权重倾斜`() {
        val balanced = host.rank(sampleItems(), 3, WeightScheme.BALANCED)
        val saver = host.rank(sampleItems(), 3, WeightScheme.WOOD_SAVER)
        val bBalanced = balanced.entries.first()
        val bSaver = saver.entries.first()
        // 省木方案抬高耗木路，耐踏段占比应低于均衡方案同条目。
        assertTrue(bSaver.durabilityShare <= bBalanced.durabilityShare + 1e-9)
    }

    @Test
    fun `空清单返 empty input`() {
        val result = host.rank(emptyList(), 3, WeightScheme.BALANCED)
        assertEquals(RankCode.EMPTY_INPUT, result.code)
        assertTrue(result.entries.isEmpty())
    }

    @Test
    fun `耐久为负判 invalid item`() {
        val items = listOf(ClogItem("x", -10.0, 50.0))
        val result = host.rank(items, 1, WeightScheme.BALANCED)
        assertEquals(RankCode.INVALID_ITEM, result.code)
    }

    @Test
    fun `耗木为 NaN 判 invalid item`() {
        val items = listOf(ClogItem("x", 70.0, Double.NaN))
        val result = host.rank(items, 1, WeightScheme.WOOD_SAVER)
        assertEquals(RankCode.INVALID_ITEM, result.code)
    }

    @Test
    fun `TopK 小于一判 bad top k`() {
        val result = host.rank(sampleItems(), 0, WeightScheme.BALANCED)
        assertEquals(RankCode.BAD_TOP_K, result.code)
        assertTrue(result.entries.isEmpty())
    }

    @Test
    fun `同清单两次排序顺序一致幂等`() {
        val first = host.rank(sampleItems(), 3, WeightScheme.BALANCED)
        val second = host.rank(sampleItems(), 3, WeightScheme.BALANCED)
        assertEquals(first.entries.map { it.id }, second.entries.map { it.id })
    }

    @Test
    fun `并列条目按 id 升序兜底`() {
        val items = listOf(
            ClogItem("z", 70.0, 70.0),
            ClogItem("a", 70.0, 70.0)
        )
        val result = host.rank(items, 2, WeightScheme.BALANCED)
        assertEquals("a", result.entries[0].id)
        assertEquals("z", result.entries[1].id)
    }

    @Test
    fun `全等清单归一化取中性满分不压末位`() {
        val items = listOf(
            ClogItem("x", 50.0, 50.0),
            ClogItem("y", 50.0, 50.0)
        )
        val result = host.rank(items, 2, WeightScheme.BALANCED)
        assertEquals(2, result.entries.size)
        result.entries.forEach { assertEquals(1.0, it.score, 1e-9) }
    }

    @Test
    fun `省木方案高耗木条目落到末位`() {
        val result = host.rank(sampleItems(), 3, WeightScheme.WOOD_SAVER)
        assertEquals("c", result.entries.last().id)
    }

    @Test
    fun `空统计快照归零且比率不除零`() {
        val stats = StrapWearStats.Empty
        assertEquals(0, stats.rankedCount)
        assertEquals(0.0, stats.validRatio, 1e-9)
        assertEquals(0.0, stats.balancedRatio, 1e-9)
    }

    @Test
    fun `记录仪按方案与支路分别挂账`() {
        val recorder = StrapWearStats.Recorder()
        recorder.record(host.rank(sampleItems(), 2, WeightScheme.BALANCED))
        recorder.record(host.rank(sampleItems(), 2, WeightScheme.WOOD_SAVER))
        recorder.record(host.rank(emptyList(), 2, WeightScheme.BALANCED))
        val snapshot = recorder.snapshot()
        assertEquals(3, snapshot.rankedCount)
        // 方案挂账不排除空支路：两条 BALANCED（OK 一条 + EMPTY_INPUT 一条）各计一次，balancedCount=2（Recorder 53-56 按 scheme 计，Stats KDoc:4「各跑次数」）。
        assertEquals(2, snapshot.balancedCount)
        assertEquals(1, snapshot.woodSaverCount)
        assertEquals(1, snapshot.emptyInputCount)
    }

    @Test
    fun `方案中文名直出`() {
        assertEquals("均衡", host.labelOf(WeightScheme.BALANCED))
        assertEquals("省木优先", host.labelOf(WeightScheme.WOOD_SAVER))
    }
}
