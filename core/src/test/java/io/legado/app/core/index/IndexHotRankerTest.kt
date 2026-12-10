package io.legado.app.core.index

import io.legado.app.core.index.IndexHotRankState.EntryStat
import io.legado.app.core.index.IndexHotRankState.HotRankResult
import io.legado.app.core.index.IndexHotRankState.MAX_ENTRIES
import io.legado.app.core.index.IndexHotRankState.RejectReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [IndexHotRanker] 热度排序与冷启动剔除纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：单条热度、多条降序、同分按键稳定、低于阈值剔除、全部剔除态、
 * 取前 N 截断、浏览次数负拒绝、时刻非法拒绝、条目超上限拒绝、阈值非正拒绝、时效衰减降序、
 * 幂等、剔除条数回报、阈值边界、大样本抽样、确定序、空批次、事件留痕、超两窗口归零、
 * 空键拒绝、topN 非正拒绝、参考时刻非法拒绝。
 */
class IndexHotRankerTest {

    /** 固定参考时刻（毫秒）；纯函数不读系统时钟，测试用同一锚点算时效年龄。 */
    private val nowMillis: Long = 1_000_000_000_000L

    /** 三十天窗口的一半（毫秒），用于「窗口内中段衰减」夹具。 */
    private val halfWindowMillis: Long = 15L * 24 * 60 * 60 * 1000

    private fun stat(key: String, visitCount: Long, ageMillis: Long): EntryStat =
        EntryStat(entryKey = key, visitCount = visitCount, lastVisitAtMillis = nowMillis - ageMillis)

    private fun rankedOf(result: HotRankResult) = when (result) {
        is HotRankResult.Ranked -> result
        else -> error("预期 Ranked，实际 $result")
    }

    private fun allColdOf(result: HotRankResult) = when (result) {
        is HotRankResult.AllCold -> result
        else -> error("预期 AllCold，实际 $result")
    }

    private fun rejectedOf(result: HotRankResult) = when (result) {
        is HotRankResult.Rejected -> result
        else -> error("预期 Rejected，实际 $result")
    }

    @Test
    fun `单条_热度分等于窗口内浏览次数`() {
        val result = rankedOf(IndexHotRanker.rank(listOf(stat("甲", 5, 0)), nowMillis))
        assertEquals(1, result.top.size)
        assertEquals(5, result.top.first().score)
        assertEquals(5, result.top.first().visitCount)
        assertEquals(0, result.removedCount)
        assertEquals(0, result.truncatedCount)
    }

    @Test
    fun `多条_榜单按热度分降序排列`() {
        val entries = listOf(stat("甲", 3, 0), stat("乙", 9, 0), stat("丙", 6, 0))
        val result = rankedOf(IndexHotRanker.rank(entries, nowMillis))
        assertEquals(listOf("乙", "丙", "甲"), result.top.map { it.entryKey })
        assertEquals(listOf(9, 6, 3), result.top.map { it.score })
    }

    @Test
    fun `同分_按条目键字典序升序稳定并列`() {
        val entries = listOf(stat("b", 5, 0), stat("a", 5, 0), stat("c", 5, 0))
        val result = rankedOf(IndexHotRanker.rank(entries, nowMillis))
        assertEquals(listOf("a", "b", "c"), result.top.map { it.entryKey })
        assertTrue(result.top.all { it.score == 5 })
    }

    @Test
    fun `低于阈值_进冷启动剔除集并回报剔除条数`() {
        val entries = listOf(stat("甲", 5, 0), stat("乙", 1, 0))
        val result = rankedOf(IndexHotRanker.rank(entries, nowMillis, threshold = 3, topN = 20))
        assertEquals(1, result.removedCount)
        assertEquals(listOf("甲"), result.top.map { it.entryKey })
        assertTrue(result.events.any { it is IndexHotRankState.HotRankEvent.EntryCold && it.entryKey == "乙" })
    }

    @Test
    fun `全部剔除_落 AllCold 态并回报整批剔除数`() {
        val entries = listOf(stat("甲", 1, 0), stat("乙", 2, 0))
        val result = allColdOf(IndexHotRanker.rank(entries, nowMillis, threshold = 5, topN = 20))
        assertEquals(2, result.removedCount)
        assertTrue(result.events.filterIsInstance<IndexHotRankState.HotRankEvent.EntryCold>().size == 2)
    }

    @Test
    fun `取前N_超出部分截断并回报截断条数`() {
        val entries = (1..5).map { stat("条目$it", it.toLong(), 0) }
        val result = rankedOf(IndexHotRanker.rank(entries, nowMillis, threshold = 1, topN = 3))
        assertEquals(3, result.top.size)
        assertEquals(2, result.truncatedCount)
        assertEquals(listOf("条目5", "条目4", "条目3"), result.top.map { it.entryKey })
    }

    @Test
    fun `浏览次数为负_整条拒绝并留痕`() {
        val result = rejectedOf(IndexHotRanker.rank(listOf(stat("甲", -1, 0)), nowMillis))
        assertEquals(RejectReason.NEGATIVE_VISIT_COUNT, result.reason)
        assertEquals("甲", result.offendingKey)
        assertTrue(result.events.any { it is IndexHotRankState.HotRankEvent.VisitCountNegative })
    }

    @Test
    fun `访问时刻为负_整条拒绝并留痕`() {
        val bad = EntryStat("甲", 5, -1L)
        val result = rejectedOf(IndexHotRanker.rank(listOf(bad), nowMillis))
        assertEquals(RejectReason.ILLEGAL_TIMESTAMP, result.reason)
        assertTrue(result.events.any { it is IndexHotRankState.HotRankEvent.TimestampIllegal })
    }

    @Test
    fun `条目数超上限_整条拒绝并列超上限条数`() {
        val entries = (0..MAX_ENTRIES).map { stat("k$it", 1, 0) }
        val result = rejectedOf(IndexHotRanker.rank(entries, nowMillis))
        assertEquals(RejectReason.ENTRY_OVER_LIMIT, result.reason)
        assertTrue(
            result.events.any {
                it is IndexHotRankState.HotRankEvent.OverLimit && it.entryCount == MAX_ENTRIES + 1
            },
        )
    }

    @Test
    fun `阈值非正_整条拒绝不钳默认值`() {
        val entries = listOf(stat("甲", 5, 0))
        val zero = rejectedOf(IndexHotRanker.rank(entries, nowMillis, threshold = 0, topN = 20))
        assertEquals(RejectReason.NON_POSITIVE_THRESHOLD, zero.reason)
        val negative = rejectedOf(IndexHotRanker.rank(entries, nowMillis, threshold = -2, topN = 20))
        assertEquals(RejectReason.NON_POSITIVE_THRESHOLD, negative.reason)
        assertTrue(zero.events.any { it is IndexHotRankState.HotRankEvent.ThresholdInvalid })
    }

    @Test
    fun `时效衰减_同次数旧条目排到新条目之后`() {
        val entries = listOf(stat("旧", 5, halfWindowMillis), stat("新", 5, 0))
        val result = rankedOf(IndexHotRanker.rank(entries, nowMillis))
        assertEquals(listOf("新", "旧"), result.top.map { it.entryKey })
        assertTrue(result.top.first().score > result.top.last().score)
        assertEquals(5, result.top.first().score)
    }

    @Test
    fun `同输入两次调用_结果幂等逐字段相等`() {
        val entries = listOf(stat("甲", 6, 0), stat("乙", 3, halfWindowMillis), stat("丙", 9, 0))
        val first = IndexHotRanker.rank(entries, nowMillis, threshold = 2, topN = 20)
        val second = IndexHotRanker.rank(entries, nowMillis, threshold = 2, topN = 20)
        assertEquals(first, second)
    }

    @Test
    fun `剔除条数回报_留榜与剔除分开记账`() {
        val entries = listOf(
            stat("甲", 8, 0), stat("乙", 6, 0), stat("丙", 7, 0),
            stat("丁", 1, 0), stat("戊", 2, 0),
        )
        val result = rankedOf(IndexHotRanker.rank(entries, nowMillis, threshold = 3, topN = 20))
        assertEquals(2, result.removedCount)
        assertEquals(3, result.top.size)
        assertEquals(0, result.truncatedCount)
        assertEquals(listOf("甲", "丙", "乙"), result.top.map { it.entryKey })
    }

    @Test
    fun `阈值边界_热度分恰等于阈值保留留榜`() {
        val entries = listOf(stat("甲", 2, 0), stat("乙", 1, 0))
        val result = rankedOf(IndexHotRanker.rank(entries, nowMillis, threshold = 2, topN = 20))
        assertEquals(1, result.removedCount)
        assertEquals(listOf("甲"), result.top.map { it.entryKey })
        assertEquals(2, result.top.first().score)
    }

    @Test
    fun `大样本抽样_三十条榜单计数键不混且序确定`() {
        val entries = (1..30).map { stat("词条$it", it.toLong(), 0) }
        val result = rankedOf(IndexHotRanker.rank(entries, nowMillis, threshold = 1, topN = 20))
        assertEquals(20, result.top.size)
        assertEquals(10, result.truncatedCount)
        assertEquals(0, result.removedCount)
        val keys = result.top.map { it.entryKey }.toSet()
        assertEquals(20, keys.size)
        val scores = result.top.map { it.score }
        assertEquals(scores, scores.sortedDescending())
    }

    @Test
    fun `确定序_逆序输入两次榜单一致不依赖输入序`() {
        val forward = listOf(stat("a", 4, 0), stat("b", 9, 0), stat("c", 6, 0), stat("d", 2, 0))
        val reversed = forward.reversed()
        val left = rankedOf(IndexHotRanker.rank(forward, nowMillis))
        val right = rankedOf(IndexHotRanker.rank(reversed, nowMillis))
        assertEquals(left.top.map { it.entryKey }, right.top.map { it.entryKey })
        assertEquals(listOf("b", "c", "a", "d"), left.top.map { it.entryKey })
    }

    @Test
    fun `空批次_落 AllCold 且剔除数为零`() {
        val result = allColdOf(IndexHotRanker.rank(emptyList(), nowMillis))
        assertEquals(0, result.removedCount)
    }

    @Test
    fun `事件留痕_计分通过与冷启动剔除事件均可回查`() {
        val entries = listOf(stat("甲", 5, 0), stat("乙", 1, 0))
        val result = rankedOf(IndexHotRanker.rank(entries, nowMillis, threshold = 3, topN = 20))
        assertTrue(result.events.any { it is IndexHotRankState.HotRankEvent.EntryScored && it.entryKey == "甲" })
        assertTrue(result.events.any { it is IndexHotRankState.HotRankEvent.EntryCold && it.entryKey == "乙" })
        assertTrue(result.events.any { it is IndexHotRankState.HotRankEvent.RankedBatch })
    }

    @Test
    fun `超过两个时效窗口_权重归零进冷启动剔除`() {
        val oldAge = 61L * 24 * 60 * 60 * 1000
        val entries = listOf(stat("古早", 100, oldAge))
        val result = allColdOf(IndexHotRanker.rank(entries, nowMillis, threshold = 1, topN = 20))
        assertEquals(1, result.removedCount)
        assertTrue(result.events.any { it is IndexHotRankState.HotRankEvent.EntryCold && it.score == 0 })
    }

    @Test
    fun `条目键纯空白_整条拒绝`() {
        val result = rejectedOf(IndexHotRanker.rank(listOf(stat("   ", 5, 0)), nowMillis))
        assertEquals(RejectReason.EMPTY_KEY, result.reason)
        assertTrue(result.events.any { it is IndexHotRankState.HotRankEvent.KeyBlank })
    }

    @Test
    fun `topN 非正_整条拒绝`() {
        val entries = listOf(stat("甲", 5, 0))
        val result = rejectedOf(IndexHotRanker.rank(entries, nowMillis, threshold = 1, topN = 0))
        assertEquals(RejectReason.INVALID_TOP_N, result.reason)
        assertTrue(result.events.any { it is IndexHotRankState.HotRankEvent.TopNInvalid })
    }

    @Test
    fun `参考时刻为负_整条拒绝`() {
        val entries = listOf(stat("甲", 5, 0))
        val result = rejectedOf(IndexHotRanker.rank(entries, -1L))
        assertEquals(RejectReason.INVALID_REFERENCE_TIME, result.reason)
        assertTrue(result.events.any { it is IndexHotRankState.HotRankEvent.ReferenceTimeIllegal })
    }

    @Test
    fun `未来访问时刻_按最新访问处理权重满分`() {
        // 时刻新于参考时刻：纯函数不判未来为非法，按最新口径给满分权重，不静默丢条目。
        val future = EntryStat("甲", 5, nowMillis + halfWindowMillis)
        val result = rankedOf(IndexHotRanker.rank(listOf(future), nowMillis))
        assertEquals(5, result.top.first().score)
        assertEquals(0, result.removedCount)
    }

    @Test
    fun `两条互不串_榜单条目键与计数各自独立`() {
        val left = rankedOf(IndexHotRanker.rank(listOf(stat("甲", 7, 0)), nowMillis))
        val right = rankedOf(IndexHotRanker.rank(listOf(stat("乙", 3, 0)), nowMillis))
        assertEquals("甲", left.top.first().entryKey)
        assertEquals("乙", right.top.first().entryKey)
        assertFalse(left.top.first().entryKey == right.top.first().entryKey)
    }
}
