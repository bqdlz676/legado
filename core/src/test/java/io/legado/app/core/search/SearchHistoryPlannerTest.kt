package io.legado.app.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SearchHistoryPlanner] 历史归并与展示分组单测（纯 JVM，只用 org.junit，不引平台 / ui 类型）。
 *
 * 覆盖：空历史、单条、去抖合并、窗口外频次累加、超期、零结果、点开零结果、超上限、空白、
 * 超长、未来 / 负时刻、负命中数、上限 0、天数 0、混合排序、归一变体合并、十万条、非法配置、
 * 分组带宽、乱序稳定、语法错、聚合取或取大、确定性；每条断言落到具体条目集合 / 顺序 / 分组。
 */
class SearchHistoryPlannerTest {

    /** 固定当前时刻（毫秒）；测试不读系统时钟，所有时刻相对它构造。 */
    private val now = 1_700_000_000_000L

    /** 一天毫秒数；与主件 DAY_MILLIS 同口径，分组带宽夹具用。 */
    private val dayMillis = 86_400_000L

    /** 取 Planned 分支；非该态直接红，避免空断言。 */
    private fun planned(result: HistoryPlanResult): HistoryPlanResult.Planned {
        assertEquals(true, result is HistoryPlanResult.Planned)
        return result as HistoryPlanResult.Planned
    }

    /** 规划并直取 Planned 分支；默认参数与主件兜底常量一致。 */
    private fun run(
        clicks: List<HistoryClick>,
        maxEntries: Int = 20,
        debounce: Long = 5,
        days: Int = 30,
    ) = planned(
        SearchHistoryPlanner.plan(
            clicks = clicks,
            maxEntries = maxEntries,
            debounceWindowSeconds = debounce,
            retentionDays = days,
            nowMillis = now,
        ),
    )

    /** 构造一条点击；时刻相对 `now` 的偏移毫秒数给出。 */
    private fun click(
        query: String,
        ageMillis: Long = 0L,
        hitCount: Int = 5,
        opened: Boolean = true,
        sourcePage: String = "search",
    ) = HistoryClick(query, now - ageMillis, hitCount, opened, sourcePage)

    @Test
    fun `空历史 返回 EmptyHistory 态`() {
        val result = SearchHistoryPlanner.plan(clicks = emptyList(), nowMillis = now)
        assertEquals(true, result is HistoryPlanResult.EmptyHistory)
        assertTrue((result as HistoryPlanResult.EmptyHistory).reason.isNotBlank())
    }

    @Test
    fun `单条点击 保留为一条展示条目 字段逐字段对齐`() {
        val result = planned(
            SearchHistoryPlanner.plan(
                clicks = listOf(click("  红楼梦  ", ageMillis = 60_000L, hitCount = 12)),
                nowMillis = now,
            ),
        )
        assertEquals(1, result.entries.size)
        assertEquals(0, result.eliminated.size)
        val entry = result.entries.single()
        assertEquals("红楼梦", entry.query)
        assertEquals(1, entry.frequency)
        assertEquals(now - 60_000L, entry.lastUsedAtMillis)
        assertEquals(12, entry.hitCount)
        assertEquals(true, entry.openedResult)
        assertEquals("search", entry.sourcePage)
        assertEquals(HistoryGroup.TODAY, entry.group)
    }

    @Test
    fun `窗口内重复点击 去抖合并为一次 频次不累加 被吸收条目留痕`() {
        val result = planned(
            SearchHistoryPlanner.plan(
                clicks = listOf(
                    click("剑谱", ageMillis = 10_000L, hitCount = 3),
                    click("剑谱", ageMillis = 8_000L, hitCount = 5),
                ),
                debounceWindowSeconds = 5,
                nowMillis = now,
            ),
        )
        assertEquals(1, result.entries.size)
        val entry = result.entries.single()
        assertEquals(1, entry.frequency)
        assertEquals(now - 8_000L, entry.lastUsedAtMillis)
        assertEquals(5, entry.hitCount)
        assertEquals(1, result.eliminated.size)
        val absorbed = result.eliminated.single()
        assertEquals(EliminationReason.DEBOUNCED_MERGE, absorbed.reason)
        assertEquals(entry.normalizedKey, absorbed.mergedIntoKey)
    }

    @Test
    fun `窗口外再次点击 计为独立使用 频次累加`() {
        val result = planned(
            SearchHistoryPlanner.plan(
                clicks = listOf(
                    click("史记", ageMillis = 30_000L),
                    click("史记", ageMillis = 5_000L),
                ),
                debounceWindowSeconds = 5,
                nowMillis = now,
            ),
        )
        assertEquals(1, result.entries.size)
        assertEquals(2, result.entries.single().frequency)
        assertFalse(result.eliminated.any { it.reason == EliminationReason.DEBOUNCED_MERGE })
    }

    @Test
    fun `超期条目 淘汰为 OUTDATED 不进展示清单`() {
        val result = planned(
            SearchHistoryPlanner.plan(
                clicks = listOf(click("旧账", ageMillis = 40 * dayMillis)),
                retentionDays = 30,
                nowMillis = now,
            ),
        )
        assertEquals(0, result.entries.size)
        assertEquals(1, result.eliminated.size)
        assertEquals(EliminationReason.OUTDATED, result.eliminated.single().reason)
    }

    @Test
    fun `零结果且未点开 淘汰为 ZERO_RESULT`() {
        val result = run(listOf(click("查无此书", hitCount = 0, opened = false)))
        assertEquals(0, result.entries.size)
        assertEquals(EliminationReason.ZERO_RESULT, result.eliminated.single().reason)
    }

    @Test
    fun `零结果但点开过结果 视为有效使用 保留`() {
        val result = run(listOf(click("点开过", hitCount = 0, opened = true)))
        assertEquals(1, result.entries.size)
        assertTrue(result.eliminated.none { it.reason == EliminationReason.ZERO_RESULT })
    }

    @Test
    fun `超上限 尾部条目淘汰为 EXCEEDS_LIMIT 展示数等于上限`() {
        val clicks = (1..5).map { click("书$it", ageMillis = it * 1_000L) }
        val result = planned(
            SearchHistoryPlanner.plan(clicks = clicks, maxEntries = 3, nowMillis = now),
        )
        assertEquals(3, result.entries.size)
        val dropped = result.eliminated.filter { it.reason == EliminationReason.EXCEEDS_LIMIT }
        assertEquals(2, dropped.size)
    }

    @Test
    fun `纯空白查询 淘汰为 INVALID_QUERY`() {
        val result = run(listOf(click("   ")))
        assertEquals(0, result.entries.size)
        assertEquals(EliminationReason.INVALID_QUERY, result.eliminated.single().reason)
    }

    @Test
    fun `五百字超长查询 淘汰为 INVALID_QUERY 不抛异常`() {
        val longQuery = "a".repeat(500)
        val result = run(listOf(click(longQuery)))
        assertEquals(0, result.entries.size)
        assertEquals(EliminationReason.INVALID_QUERY, result.eliminated.single().reason)
    }

    @Test
    fun `未来时刻与负时刻 淘汰为 INVALID_DATA`() {
        val result = planned(
            SearchHistoryPlanner.plan(
                clicks = listOf(
                    click("未来时刻").copy(timestampMillis = now + 1_000L),
                    click("负时刻").copy(timestampMillis = -1L),
                ),
                nowMillis = now,
            ),
        )
        assertEquals(0, result.entries.size)
        assertEquals(2, result.eliminated.size)
        assertTrue(result.eliminated.all { it.reason == EliminationReason.INVALID_DATA })
    }

    @Test
    fun `负命中数 淘汰为 INVALID_DATA`() {
        val result = run(listOf(click("坏数据", hitCount = -3)))
        assertEquals(0, result.entries.size)
        assertEquals(EliminationReason.INVALID_DATA, result.eliminated.single().reason)
    }

    @Test
    fun `上限为 0 全部存活候选淘汰为 EXCEEDS_LIMIT 展示清单为空`() {
        val clicks = (1..3).map { click("卷$it") }
        val result = planned(
            SearchHistoryPlanner.plan(clicks = clicks, maxEntries = 0, nowMillis = now),
        )
        assertEquals(0, result.entries.size)
        assertEquals(3, result.eliminated.size)
        assertTrue(result.eliminated.all { it.reason == EliminationReason.EXCEEDS_LIMIT })
    }

    @Test
    fun `保留天数为 0 全部淘汰为 OUTDATED`() {
        val clicks = (1..3).map { click("近查$it") }
        val result = planned(
            SearchHistoryPlanner.plan(clicks = clicks, retentionDays = 0, nowMillis = now),
        )
        assertEquals(0, result.entries.size)
        assertEquals(3, result.eliminated.size)
        assertTrue(result.eliminated.all { it.reason == EliminationReason.OUTDATED })
    }

    @Test
    fun `混合排序 时刻降序优先 并列频次降序 再并列键字典序升序`() {
        val clicks = listOf(
            click("beta", ageMillis = 10_000L, hitCount = 5),
            click("alpha", ageMillis = 1_000L, hitCount = 1),
            click("cedar", ageMillis = 500L, hitCount = 1),
            click("delta", ageMillis = 500L, hitCount = 3),
            click("echo", ageMillis = 200L, hitCount = 1),
            click("foxtrot", ageMillis = 200L, hitCount = 1),
        )
        val result = planned(SearchHistoryPlanner.plan(clicks = clicks, nowMillis = now))
        assertEquals(listOf("echo", "foxtrot", "cedar", "delta", "alpha", "beta"),
            result.entries.map { it.query })
    }

    @Test
    fun `归一后相等的大小写全半角变体 归并为同一条`() {
        val result = planned(
            SearchHistoryPlanner.plan(
                clicks = listOf(
                    click("Book", ageMillis = 30_000L),
                    click(" book ", ageMillis = 20_000L),
                    click("Ｂｏｏｋ", ageMillis = 10_000L),
                ),
                nowMillis = now,
            ),
        )
        assertEquals(1, result.entries.size)
        assertEquals(3, result.entries.single().frequency)
    }

    @Test
    fun `十万条点击 规模可消化 展示数受上限约束 两次调用逐字段一致`() {
        val clicks = (0 until 100_000).map { click("词条$it", ageMillis = it.toLong()) }
        val first = planned(SearchHistoryPlanner.plan(clicks = clicks, maxEntries = 20, nowMillis = now))
        val second = planned(SearchHistoryPlanner.plan(clicks = clicks, maxEntries = 20, nowMillis = now))
        assertEquals(20, first.entries.size)
        assertEquals(first.entries, second.entries)
        assertEquals(first.eliminated, second.eliminated)
    }

    @Test
    fun `非法配置 上限窗口天数为负 返回 InvalidConfig`() {
        val negMax = SearchHistoryPlanner.plan(clicks = listOf(click("x")), maxEntries = -1, nowMillis = now)
        val negWindow = SearchHistoryPlanner.plan(
            clicks = listOf(click("x")), debounceWindowSeconds = -1, nowMillis = now,
        )
        val negDays = SearchHistoryPlanner.plan(
            clicks = listOf(click("x")), retentionDays = -1, nowMillis = now,
        )
        assertEquals(true, negMax is HistoryPlanResult.InvalidConfig)
        assertEquals(true, negWindow is HistoryPlanResult.InvalidConfig)
        assertEquals(true, negDays is HistoryPlanResult.InvalidConfig)
    }

    @Test
    fun `分组带宽 一小时内今日 三天本周 二十天更早`() {
        val clicks = listOf(
            click("今日词", ageMillis = 3_600_000L),
            click("本周词", ageMillis = 3 * dayMillis),
            click("更早词", ageMillis = 20 * dayMillis),
        )
        val result = planned(
            SearchHistoryPlanner.plan(clicks = clicks, retentionDays = 30, nowMillis = now),
        )
        val byQuery = result.entries.associateBy { it.query }
        assertEquals(HistoryGroup.TODAY, byQuery.getValue("今日词").group)
        assertEquals(HistoryGroup.WEEK, byQuery.getValue("本周词").group)
        assertEquals(HistoryGroup.OLDER, byQuery.getValue("更早词").group)
    }

    @Test
    fun `输入时刻乱序 输出仍按最后使用时刻定序`() {
        val clicks = listOf(
            click("丙", ageMillis = 9_000L),
            click("甲", ageMillis = 1_000L),
            click("乙", ageMillis = 5_000L),
        )
        val result = planned(SearchHistoryPlanner.plan(clicks = clicks, nowMillis = now))
        assertEquals(listOf("甲", "乙", "丙"), result.entries.map { it.query })
    }

    @Test
    fun `未闭合引号语法错查询 淘汰为 INVALID_QUERY`() {
        val result = planned(
            SearchHistoryPlanner.plan(clicks = listOf(click("「未闭合")), nowMillis = now),
        )
        assertEquals(0, result.entries.size)
        assertEquals(EliminationReason.INVALID_QUERY, result.eliminated.single().reason)
    }

    @Test
    fun `去抖聚合 点开状态取或 命中数取大`() {
        val result = planned(
            SearchHistoryPlanner.plan(
                clicks = listOf(
                    click("聚合词", ageMillis = 10_000L, hitCount = 2, opened = false),
                    click("聚合词", ageMillis = 9_000L, hitCount = 0, opened = true),
                ),
                debounceWindowSeconds = 5,
                nowMillis = now,
            ),
        )
        val entry = result.entries.single()
        assertEquals(true, entry.openedResult)
        assertEquals(2, entry.hitCount)
    }

    @Test
    fun `混合夹具两次规划 展示清单与淘汰明细逐字段一致`() {
        val clicks = listOf(
            click("重复词", ageMillis = 10_000L),
            click("重复词", ageMillis = 9_000L),
            click("零结果", hitCount = 0, opened = false),
            click("老词", ageMillis = 40 * dayMillis),
            click("新词"),
        )
        val first = planned(
            SearchHistoryPlanner.plan(
                clicks = clicks, retentionDays = 30, maxEntries = 2, nowMillis = now,
            ),
        )
        val second = planned(
            SearchHistoryPlanner.plan(
                clicks = clicks, retentionDays = 30, maxEntries = 2, nowMillis = now,
            ),
        )
        assertEquals(first.entries, second.entries)
        assertEquals(first.eliminated, second.eliminated)
    }
}
