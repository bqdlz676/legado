package io.legado.app.core.index

import io.legado.app.core.index.IndexHotRankState.DEFAULT_MIN_HOT_SCORE
import io.legado.app.core.index.IndexHotRankState.DEFAULT_TOP_N
import io.legado.app.core.index.IndexHotRankState.EntryStat
import io.legado.app.core.index.IndexHotRankState.HotRankEvent
import io.legado.app.core.index.IndexHotRankState.HotRankResult
import io.legado.app.core.index.IndexHotRankState.MAX_ENTRIES
import io.legado.app.core.index.IndexHotRankState.RECENCY_WINDOW_MILLIS
import io.legado.app.core.index.IndexHotRankState.RejectReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [IndexHotRanker] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，
 * 不引 android / androidx / io.legado.app.ui.* 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [IndexHotRanker] / [IndexHotRankState]
 * 既有公开入口的分支行为逐条钉死；每条断言注释标注被 pin 的源码文件与行号。阈值沿用
 * [DEFAULT_MIN_HOT_SCORE] / [DEFAULT_TOP_N] / [MAX_ENTRIES] / [RECENCY_WINDOW_MILLIS]
 * 当前取值；源码常量无注释处写「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕正常路径（计分留榜、降序并列前 N）、边界值（阈值等值、上限等值与超一条、未来
 * 时刻、超两窗口归零）、拒绝分支（阈值非正、topN 非正、参考时刻非法、超批次上限、空键、
 * 负计数、时刻非法）、确定序（同分按键字典序、同输入幂等、截断与冷启动分开记账）。
 */
class IndexHotRankerPinContractTest {

    /** 固定参考时刻（毫秒）；纯函数不读系统时钟，测试用同一锚点算时效年龄。 */
    private val nowMillis: Long = 1_000_000_000_000L

    private fun stat(key: String, visitCount: Long, ageMillis: Long): EntryStat =
        EntryStat(entryKey = key, visitCount = visitCount, lastVisitAtMillis = nowMillis - ageMillis)

    private fun asRanked(result: HotRankResult) = when (result) {
        is HotRankResult.Ranked -> result
        else -> error("预期 Ranked，实得 $result")
    }

    private fun asAllCold(result: HotRankResult) = when (result) {
        is HotRankResult.AllCold -> result
        else -> error("预期 AllCold，实得 $result")
    }

    private fun asRejected(result: HotRankResult) = when (result) {
        is HotRankResult.Rejected -> result
        else -> error("预期 Rejected，实得 $result")
    }

    // ---- 配置闸序 ----

    /** 配置闸按固定顺序：阈值非正先于 topN 非正，topN 非正先于参考时刻非法；各自落对应原因码。 */
    @Test
    fun pin_configGate_order_thresholdTopNReferenceTime() {
        // IndexHotRanker.kt:76-84 闸一：threshold <= 0 → NON_POSITIVE_THRESHOLD
        // IndexHotRanker.kt:87-95 闸二：topN <= 0 → INVALID_TOP_N
        // IndexHotRanker.kt:98-106 闸三：nowMillis < 0 → INVALID_REFERENCE_TIME
        val thresholdBad = asRejected(
            IndexHotRanker.rank(listOf(stat("甲", 5, 0)), nowMillis, threshold = 0, topN = -1),
        )
        assertEquals(RejectReason.NON_POSITIVE_THRESHOLD, thresholdBad.reason)
        assertTrue(thresholdBad.events.any { it is HotRankEvent.ThresholdInvalid })

        val topNBad = asRejected(
            IndexHotRanker.rank(listOf(stat("甲", 5, 0)), nowMillis, threshold = 1, topN = 0),
        )
        assertEquals(RejectReason.INVALID_TOP_N, topNBad.reason)
        assertTrue(topNBad.events.any { it is HotRankEvent.TopNInvalid })

        val timeBad = asRejected(
            IndexHotRanker.rank(listOf(stat("甲", 5, 0)), -1L, threshold = 1, topN = 20),
        )
        assertEquals(RejectReason.INVALID_REFERENCE_TIME, timeBad.reason)
        assertTrue(timeBad.events.any { it is HotRankEvent.ReferenceTimeIllegal })
    }

    // ---- 批次上限 ----

    /** 批次上限按「> MAX_ENTRIES」整条拒绝：500 条放行，501 条拒绝并回报实际条数。 */
    @Test
    fun pin_overLimit_rejected_atBoundaryAndOver() {
        // IndexHotRankState.kt:66 MAX_ENTRIES = 500（兜底取值，沿用既有实现，不新增口径）
        // IndexHotRanker.kt:109 entries.size > MAX_ENTRIES 才拒绝（等值不触发）
        // IndexHotRanker.kt:110 OverLimit 事件带实际条数与上限
        val atMax = asRanked(IndexHotRanker.rank((1..MAX_ENTRIES).map { stat("k$it", 1, 0) }, nowMillis))
        assertEquals(0, atMax.removedCount)

        val over = asRejected(
            IndexHotRanker.rank((0..MAX_ENTRIES).map { stat("k$it", 1, 0) }, nowMillis),
        )
        assertEquals(RejectReason.ENTRY_OVER_LIMIT, over.reason)
        assertTrue(
            over.events.any {
                it is HotRankEvent.OverLimit && it.entryCount == MAX_ENTRIES + 1 && it.cap == MAX_ENTRIES
            },
        )
    }

    // ---- 逐条拒绝分支 ----

    /** 条目键归一后为空：整条拒绝，offendingKey 留原始键，发 KeyBlank 事件。 */
    @Test
    fun pin_keyBlank_rejected_offendingKeyRaw() {
        // IndexHotRanker.kt:123-132 key.trim() 为空 → EMPTY_KEY，offendingKey 留原文
        val result = asRejected(IndexHotRanker.rank(listOf(stat("   ", 5, 0)), nowMillis))
        assertEquals(RejectReason.EMPTY_KEY, result.reason)
        assertEquals("   ", result.offendingKey)
        assertTrue(result.events.any { it is HotRankEvent.KeyBlank && it.rawKey == "   " })
    }

    /** 浏览次数为负：整条拒绝，不钳零兜底成 0 次访问。 */
    @Test
    fun pin_negativeVisitCount_rejected_notFloored() {
        // IndexHotRanker.kt:133-141 visitCount < 0 → NEGATIVE_VISIT_COUNT，不钳零
        val result = asRejected(IndexHotRanker.rank(listOf(stat("甲", -1, 0)), nowMillis))
        assertEquals(RejectReason.NEGATIVE_VISIT_COUNT, result.reason)
        assertEquals("甲", result.offendingKey)
        assertTrue(result.events.any { it is HotRankEvent.VisitCountNegative && it.count == -1L })
    }

    /** 访问时刻为负：整条拒绝，发 TimestampIllegal 事件。 */
    @Test
    fun pin_negativeTimestamp_rejected() {
        // IndexHotRanker.kt:142-150 lastVisitAtMillis < 0 → ILLEGAL_TIMESTAMP
        val bad = EntryStat("甲", 5, -1L)
        val result = asRejected(IndexHotRanker.rank(listOf(bad), nowMillis))
        assertEquals(RejectReason.ILLEGAL_TIMESTAMP, result.reason)
        assertTrue(result.events.any { it is HotRankEvent.TimestampIllegal && it.millis == -1L })
    }

    // ---- 计分与时效 ----

    /** 新鲜访问（年龄 0）时效权重满分 100，热度分等于浏览次数（整数化）。 */
    @Test
    fun pin_scoreFormula_freshVisitScoreEqualsCount() {
        // IndexHotRanker.kt:152-154 score = visitCount × weight / 100（整数化）
        // IndexHotRanker.kt:199 age <= 0 → 权重 WEIGHT_FULL = 100
        val result = asRanked(IndexHotRanker.rank(listOf(stat("甲", 5, 0)), nowMillis))
        assertEquals(5, result.top.first().score)
        assertEquals(5, result.top.first().visitCount)
    }

    /** 阈值边界：热度分恰等于阈值留榜；低于阈值进冷启动剔除集。 */
    @Test
    fun pin_thresholdBoundary_equalKept_belowCold() {
        // IndexHotRanker.kt:155 score < threshold 才剔除（等值保留）
        // IndexHotRanker.kt:156-157 低于阈值 → EntryCold 事件并累计 removedCount
        val result = asRanked(
            IndexHotRanker.rank(listOf(stat("甲", 2, 0), stat("乙", 1, 0)), nowMillis, threshold = 2, topN = 20),
        )
        assertEquals(1, result.removedCount)
        assertEquals(listOf("甲"), result.top.map { it.entryKey })
        assertEquals(2, result.top.first().score)
        assertTrue(result.events.any { it is HotRankEvent.EntryCold && it.entryKey == "乙" })
    }

    /** 未来时刻按最新访问给满分权重；超两个时效窗口权重归零，零分进冷启动剔除。 */
    @Test
    fun pin_recency_futureFullScore_twoWindowAgeZero() {
        // IndexHotRanker.kt:199 age <= 0（新于参考时刻）→ 权重 100
        val future = EntryStat("甲", 5, nowMillis + 15L * 24 * 60 * 60 * 1000)
        val fresh = asRanked(IndexHotRanker.rank(listOf(future), nowMillis))
        assertEquals(5, fresh.top.first().score)

        // IndexHotRanker.kt:205-209 第二个窗口内 50→0，coerceAtLeast(0) 兜底
        // IndexHotRanker.kt:155-157 零分低于阈值 → 冷启动剔除
        val oldAge = 61L * 24 * 60 * 60 * 1000
        val cold = asAllCold(
            IndexHotRanker.rank(listOf(stat("古早", 100, oldAge)), nowMillis, threshold = 1, topN = 20),
        )
        assertEquals(1, cold.removedCount)
        assertTrue(cold.events.any { it is HotRankEvent.EntryCold && it.score == 0 })
    }

    // ---- 排序与截断 ----

    /** 排序：热度分降序；同分按条目键字典序升序稳定并列，不依赖 hash 序。 */
    @Test
    fun pin_sort_descending_tieKeyAscending() {
        // IndexHotRanker.kt:177-179 compareByDescending(score).thenBy(entryKey)
        val entries = listOf(stat("b", 5, 0), stat("a", 5, 0), stat("c", 9, 0))
        val result = asRanked(IndexHotRanker.rank(entries, nowMillis))
        assertEquals(listOf("c", "a", "b"), result.top.map { it.entryKey })
        assertTrue(result.top.drop(1).all { it.score == 5 })
    }

    /** 取前 N 截断：超出 topN 的截断条数与冷启动剔除数分开记账，不混为一谈。 */
    @Test
    fun pin_topNTruncation_separateFromCold() {
        // IndexHotRanker.kt:180 sorted.take(topN)
        // IndexHotRanker.kt:181 truncatedCount = sorted.size - top.size
        // IndexHotRanker.kt:183-188 Ranked 同时回报 removedCount 与 truncatedCount
        val entries = (1..5).map { stat("条目$it", it.toLong(), 0) }
        val result = asRanked(IndexHotRanker.rank(entries, nowMillis, threshold = 1, topN = 3))
        assertEquals(3, result.top.size)
        assertEquals(2, result.truncatedCount)
        assertEquals(0, result.removedCount)
    }

    /** 全部低于阈值落 AllCold：剔除数等于本批条目数；空批次剔除数为零。 */
    @Test
    fun pin_allCold_removedEqualsBatch_emptyBatchZero() {
        // IndexHotRanker.kt:171-174 kept 为空 → AllCold(removedCount, events)，禁静默降级空榜
        val cold = asAllCold(
            IndexHotRanker.rank(listOf(stat("甲", 1, 0), stat("乙", 2, 0)), nowMillis, threshold = 5, topN = 20),
        )
        assertEquals(2, cold.removedCount)

        val empty = asAllCold(IndexHotRanker.rank(emptyList(), nowMillis))
        assertEquals(0, empty.removedCount)
    }

    // ---- 幂等 ----

    /** 同输入两次排序逐字段一致（纯函数幂等），入参表不被就地改动。 */
    @Test
    fun pin_idempotent_twoRunsEqual() {
        // IndexHotRanker.kt:33 纯函数约束：同输入两次调用逐字段一致
        val entries = listOf(stat("甲", 6, 0), stat("乙", 3, 15L * 24 * 60 * 60 * 1000), stat("丙", 9, 0))
        assertEquals(
            IndexHotRanker.rank(entries, nowMillis, threshold = 2, topN = 20),
            IndexHotRanker.rank(entries, nowMillis, threshold = 2, topN = 20),
        )
    }

    /** 冻结常量钉当前取值；沿用既有实现，不新增口径。 */
    @Test
    fun pin_constants_frozen() {
        // IndexHotRankState.kt:40 DEFAULT_MIN_HOT_SCORE = 1（兜底：窗口内至少访问一次才留榜）
        assertEquals(1, DEFAULT_MIN_HOT_SCORE)
        // IndexHotRankState.kt:58 DEFAULT_TOP_N = 20（兜底：对齐分页窗口下限 PAGE_SIZE_MIN）
        assertEquals(20, DEFAULT_TOP_N)
        // IndexHotRankState.kt:66 MAX_ENTRIES = 500（兜底：单批榜单宽余量）
        assertEquals(500, MAX_ENTRIES)
        // IndexHotRankState.kt:48 RECENCY_WINDOW_MILLIS = 30 天（锚定 tagcloud 近 30 天口径）
        assertEquals(30L * 24 * 60 * 60 * 1000, RECENCY_WINDOW_MILLIS)
    }
}
