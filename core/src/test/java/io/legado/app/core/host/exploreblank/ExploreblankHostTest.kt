package io.legado.app.core.host.exploreblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 探索空白态归因 Host 测试：逐类核对五种成因与有内容态，覆盖非法入参、空态、极端值与确定性。
 * 为什么每个用例先断言结论类型再断言出口：归因错了，出口再对也算口径漂移。
 */
class ExploreblankHostTest {

    private val host = ExploreblankHost()
    private val stats = ExploreblankStats()
    private val nowMs = 1_700_000_000_000L

    /** 有内容：源可达、无筛选、有条目，归 Populated。 */
    @Test
    fun `有内容正常展示`() {
        val result = host.judge(10, 3, reachable = true, activeFilterCount = 0, loadFailed = false, nowMs)
        assertTrue(result is ExploreOutcome.Populated)
        assertEquals(10, host.entryCountOf(result))
        assertEquals(ExploreExit.REFRESH, result.exit)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 未配置书源边界：源数为零，出口添加书源。 */
    @Test
    fun `未配置书源兜底`() {
        val result = host.judge(0, 0, reachable = true, activeFilterCount = 0, loadFailed = false, nowMs)
        assertTrue(result is ExploreOutcome.SourceNotConfigured)
        assertEquals(ExploreExit.ADD_SOURCE, result.exit)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 离线边界：网络不可达，出口重试。 */
    @Test
    fun `离线兜底`() {
        val result = host.judge(0, 3, reachable = false, activeFilterCount = 0, loadFailed = false, nowMs)
        assertTrue(result is ExploreOutcome.Offline)
        assertEquals(ExploreExit.RETRY, result.exit)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 筛选过窄边界：有筛选且条目滤空，出口放宽筛选。 */
    @Test
    fun `筛选过窄兜底`() {
        val result = host.judge(0, 3, reachable = true, activeFilterCount = 2, loadFailed = false, nowMs)
        assertTrue(result is ExploreOutcome.FilterTooNarrow)
        assertEquals(ExploreExit.CLEAR_FILTER, result.exit)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 目录为空边界：无筛选、源正常但条目为空，出口回书架。 */
    @Test
    fun `目录为空兜底`() {
        val result = host.judge(0, 3, reachable = true, activeFilterCount = 0, loadFailed = false, nowMs)
        assertTrue(result is ExploreOutcome.CatalogEmpty)
        assertEquals(ExploreExit.BROWSE_SHELF, result.exit)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 加载失败边界：loadFailed 置位优先归失败，出口重试。 */
    @Test
    fun `加载失败兜底`() {
        val result = host.judge(0, 3, reachable = true, activeFilterCount = 0, loadFailed = true, nowMs)
        assertTrue(result is ExploreOutcome.LoadFailed)
        assertEquals(ExploreExit.RETRY, result.exit)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 非法入参边界：负计数兜底到加载失败。 */
    @Test
    fun `非法入参兜底`() {
        val result = host.judge(-1, 3, reachable = true, activeFilterCount = 0, loadFailed = false, nowMs)
        assertTrue(result is ExploreOutcome.LoadFailed)
        assertEquals(0, host.entryCountOf(result))
        assertTrue(result.reason.isNotEmpty())
    }

    /** 极端数值：超大条目数正常展示，零与负值均不崩。 */
    @Test
    fun `极端入参不抛异常`() {
        val huge = host.judge(Int.MAX_VALUE, 1, reachable = true, activeFilterCount = 0, loadFailed = false, nowMs)
        assertTrue(huge is ExploreOutcome.Populated)
        val zero = host.judge(0, 0, reachable = false, activeFilterCount = -1, loadFailed = false, nowMs)
        assertTrue(zero is ExploreOutcome.LoadFailed)
    }

    /** 确定性：同一入参两次判定结果相等。 */
    @Test
    fun `重复判定结果一致`() {
        val first = host.judge(0, 3, reachable = true, activeFilterCount = 2, loadFailed = false, nowMs)
        val second = host.judge(0, 3, reachable = true, activeFilterCount = 2, loadFailed = false, nowMs)
        assertEquals(first, second)
    }

    /** 批次统计：成因计数与空态率口径正确。 */
    @Test
    fun `批次汇总统计`() {
        val results = listOf(
            host.judge(10, 3, true, 0, false, nowMs),
            host.judge(0, 0, true, 0, false, nowMs),
            host.judge(0, 3, false, 0, false, nowMs),
            host.judge(0, 3, true, 2, false, nowMs),
            host.judge(0, 3, true, 0, false, nowMs),
            host.judge(0, 3, true, 0, true, nowMs),
        )
        val summary = stats.summarize(results)
        assertEquals(6, summary.total)
        assertEquals(1, summary.populated)
        assertEquals(5, summary.emptyCount)
        assertEquals(5.0 / 6.0, summary.emptyRate, 1e-9)
        assertEquals(1, stats.countCause(results, ExploreCause.SOURCE_NOT_CONFIGURED))
        assertEquals(1, stats.countCause(results, ExploreCause.OFFLINE))
        assertEquals(1, stats.countCause(results, ExploreCause.FILTER_TOO_NARROW))
        assertEquals(1, stats.countCause(results, ExploreCause.CATALOG_EMPTY))
        assertEquals(1, stats.countCause(results, ExploreCause.LOAD_FAILED))
        assertTrue(stats.everyEmptyHasExit(results))
    }

    /** 空批次统计：零值兜底，不除零。 */
    @Test
    fun `空批次统计`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.emptyRate, 1e-9)
        assertFalse(stats.hasAnyLoadFailed(emptyList()))
    }
}
