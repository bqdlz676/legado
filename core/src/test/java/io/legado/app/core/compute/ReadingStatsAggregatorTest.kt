package io.legado.app.core.compute

import io.legado.app.core.compute.ReadingStatsAggregator.SessionEvent
import io.legado.app.core.compute.ReadingStatsAggregator.StatsOutcome.Aggregated
import io.legado.app.core.compute.ReadingStatsAggregator.StatsOutcome.Empty
import io.legado.app.core.compute.ReadingStatsAggregator.StatsOutcome.InsufficientData
import io.legado.app.core.compute.ReadingStatsAggregator.StatsOutcome.PartiallyAggregated
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReadingStatsAggregator] 阅读量与时长汇总纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：单会话汇总、跨零点切分、挂机剔除、重复上报去重、跳读单计、
 * 日 / 周 / 月分桶、连续天数、最长单次、日均按有阅读天，以及事件空 / 结束早于开始 /
 * 时长 0 / 挂机阈非正 / 时间戳非有限等拒绝分支、同输入确定性。每条用例标注「改坏哪条
 * 生产规则会让它红」。
 */
class ReadingStatsAggregatorTest {

    /** 一日毫秒数（夹具日界除数，与生产默认一致）。 */
    private val dayMs: Double = ReadingStatsAggregator.DEFAULT_DAY_MS

    /** 夹具日界锚点：epoch 0 即第 0 日 0 点；纯算术日界，不调系统日历。 */
    private val anchorMs: Double = 0.0

    /** 夹具挂机阈值：1 小时；短于它算有效阅读。 */
    private val idleThresholdMs: Double = 60.0 * 60.0 * 1000.0

    /** 夹具快捷构造会话；默认同章连续、100 字、时长 10 分钟。 */
    private fun ev(id: String, start: Double, end: Double, startCh: Int = 1, endCh: Int = 1, chars: Int = 100): SessionEvent =
        SessionEvent(id, start, end, startCh, endCh, chars)

    /** 十分钟毫秒数：夹具短会话基准时长。 */
    private val tenMin: Double = 10.0 * 60.0 * 1000.0

    @Test
    fun `单会话汇总出总时长有效时长与精读字数`() {
        // 红点：时长 / 字数未累计，或精读桶与跳读桶混算，合计断言会红。
        val events = listOf(ev("s1", 0.0, tenMin, chars = 300))
        val result = ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs)
        assertTrue(result is Aggregated)
        val aggregated = result as Aggregated
        assertEquals(tenMin, aggregated.day.totalMs, 0.001)
        assertEquals(tenMin, aggregated.day.effectiveMs, 0.001)
        assertEquals(300, aggregated.day.closeChars)
        assertEquals(0, aggregated.day.skippedChars)
        assertEquals(1, aggregated.day.activeDays)
        assertEquals(tenMin, aggregated.day.longestSessionMs, 0.001)
        assertEquals(1, aggregated.day.buckets.size)
    }

    @Test
    fun `跨零点会话按日界切成两段归入两日档`() {
        // 红点：跨零点会话整段压到起始日，或字数 / 时长未按段分摊，两日桶断言会红。
        val start = dayMs - 30.0 * 60.0 * 1000.0
        val end = dayMs + 30.0 * 60.0 * 1000.0
        val events = listOf(ev("s1", start, end, chars = 120))
        val result = ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs)
        assertTrue(result is Aggregated)
        val day = (result as Aggregated).day
        assertEquals(2, day.activeDays)
        assertEquals(60.0 * 60.0 * 1000.0, day.effectiveMs, 0.001)
        assertEquals(120, day.closeChars)
        assertEquals(2, day.buckets.size)
        assertEquals(30.0 * 60.0 * 1000.0, day.buckets[0].effectiveMs, 0.001)
        assertEquals(30.0 * 60.0 * 1000.0, day.buckets[1].effectiveMs, 0.001)
        assertEquals(60, day.buckets[0].closeChars)
        assertEquals(60, day.buckets[1].closeChars)
    }

    @Test
    fun `挂机超阈会话整段剔除进留痕不进统计`() {
        // 红点：挂机会话时长 / 字数被算进有效口径，或 dropped 漏记，剔除断言会红。
        val events = listOf(
            ev("idle", 0.0, 2.0 * 60.0 * 60.0 * 1000.0, chars = 900),
            ev("active", dayMs, dayMs + tenMin, chars = 120),
        )
        val result = ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs)
        assertTrue(result is PartiallyAggregated)
        val partial = result as PartiallyAggregated
        assertEquals(1, partial.dropped.size)
        assertTrue(partial.dropped[0].reason.contains("挂机超阈"))
        assertEquals(tenMin, partial.stats.effectiveMs, 0.001)
        assertEquals(120, partial.stats.closeChars)
        assertEquals(0, partial.stats.skippedChars)
    }

    @Test
    fun `同一时段重复上报按复合时间戳去重保留首条`() {
        // 红点：重复会话被算两遍，字数 / 时长翻倍，或 duplicates 漏记，断言会红。
        val events = listOf(
            ev("s1", 0.0, tenMin, chars = 100),
            ev("s1", 0.0, tenMin, chars = 100),
            ev("s2", dayMs, dayMs + tenMin, chars = 140),
        )
        val result = ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs)
        assertTrue(result is PartiallyAggregated)
        val partial = result as PartiallyAggregated
        assertEquals(1, partial.dropped.size)
        assertTrue(partial.dropped[0].reason.contains("重复上报"))
        // 去重后两段各 tenMin，有效时长 = 2 × tenMin（毫秒口径，与单会话用例一致）。
        assertEquals(2 * tenMin, partial.stats.effectiveMs, 0.001)
        assertEquals(240, partial.stats.closeChars)
    }

    @Test
    fun `章节不连续跳读字数单计跳读桶不进精读`() {
        // 红点：跳读字数混入精读桶，closeChars 断言会红。
        val events = listOf(ev("jump", 0.0, tenMin, startCh = 1, endCh = 5, chars = 200))
        val result = ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs)
        assertTrue(result is Aggregated)
        val day = (result as Aggregated).day
        assertEquals(0, day.closeChars)
        assertEquals(200, day.skippedChars)
        assertEquals(tenMin, day.effectiveMs, 0.001)
    }

    @Test
    fun `日汇总按日序号各成一桶`() {
        // 红点：两日会话被压进同一日桶，桶数 / 桶序号断言会红。
        val events = listOf(
            ev("d0", 0.0, tenMin),
            ev("d2", 2.0 * dayMs, 2.0 * dayMs + tenMin),
        )
        val day = (ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs) as Aggregated).day
        assertEquals(2, day.buckets.size)
        assertEquals(0, day.buckets[0].windowIndex)
        assertEquals(2, day.buckets[1].windowIndex)
    }

    @Test
    fun `周汇总按七天窗口归桶跨周各成一桶`() {
        // 红点：周档未按 7 天整除归桶，第 8 天落进第 0 周，桶序号断言会红。
        val events = listOf(
            ev("w0", 0.0, tenMin),
            ev("w1", 8.0 * dayMs, 8.0 * dayMs + tenMin),
        )
        val week = (ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs) as Aggregated).week
        assertEquals(2, week.buckets.size)
        assertEquals(0, week.buckets[0].windowIndex)
        assertEquals(1, week.buckets[1].windowIndex)
    }

    @Test
    fun `月汇总按三十天窗口归桶跨月各成一桶`() {
        // 红点：月档未按 30 天整除归桶，第 31 天落进第 0 月，桶序号断言会红。
        val events = listOf(
            ev("m0", 0.0, tenMin),
            ev("m1", 31.0 * dayMs, 31.0 * dayMs + tenMin),
        )
        val month = (ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs) as Aggregated).month
        assertEquals(2, month.buckets.size)
        assertEquals(0, month.buckets[0].windowIndex)
        assertEquals(1, month.buckets[1].windowIndex)
    }

    @Test
    fun `连续阅读天数按相邻日序号最长串计算`() {
        // 红点：断档未断开，连续天数被算成全部天数，streakDays 断言会红。
        val events = listOf(
            ev("d0", 0.0, tenMin),
            ev("d1", dayMs, dayMs + tenMin),
            ev("d2", 2.0 * dayMs, 2.0 * dayMs + tenMin),
            ev("d4", 4.0 * dayMs, 4.0 * dayMs + tenMin),
        )
        val day = (ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs) as Aggregated).day
        assertEquals(4, day.activeDays)
        assertEquals(3, day.streakDays)
    }

    @Test
    fun `最长单次取有效会话最大时长`() {
        // 红点：最长单次取成合计时长或最短会话，longestSessionMs 断言会红。
        val events = listOf(
            ev("short", 0.0, tenMin),
            ev("long", dayMs, dayMs + 25.0 * 60.0 * 1000.0),
        )
        val day = (ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs) as Aggregated).day
        assertEquals(25.0 * 60.0 * 1000.0, day.longestSessionMs, 0.001)
    }

    @Test
    fun `日均按有阅读天数摊薄空档不摊薄`() {
        // 红点：日均分母取自然天数（含空档），空档日被计入分母，均时长断言会红。
        val events = listOf(
            ev("d0", 0.0, tenMin),
            ev("d2", 2.0 * dayMs, 2.0 * dayMs + tenMin),
        )
        val day = (ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs) as Aggregated).day
        assertEquals(2, day.activeDays)
        assertEquals(20.0 * 60.0 * 1000.0, day.effectiveMs, 0.001)
        // 两日有阅读，日均 = 总时长 / 2；空档第 1 日不进分母。
        assertEquals(tenMin, day.avgEffectiveMsPerActiveDay, 0.001)
        assertEquals(100.0, day.avgCloseCharsPerActiveDay, 0.001)
    }

    @Test
    fun `事件为空返回空态拒绝汇总`() {
        // 红点：空表出了零值 Aggregated，或落 InsufficientData，分态断言会红。
        val result = ReadingStatsAggregator.aggregate(emptyList(), idleThresholdMs, anchorMs)
        assertTrue(result is Empty)
        assertTrue((result as Empty).reason.isNotBlank())
    }

    @Test
    fun `结束早于开始返回数据不足拒绝`() {
        // 红点：时段倒置被当成正常会话累计，拒绝态断言会红。
        val events = listOf(ev("bad", tenMin, 0.0))
        val result = ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("早于开始"))
    }

    @Test
    fun `时长为零返回数据不足拒绝`() {
        // 红点：0 时长会话出了零口径汇总，拒绝态断言会红。
        val events = listOf(ev("zero", 5_000.0, 5_000.0))
        val result = ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("时长为 0"))
    }

    @Test
    fun `挂机阈值非正返回数据不足拒绝`() {
        // 红点：阈值 ≤ 0 被当作无上限放行，拒绝态断言会红。
        val events = listOf(ev("s1", 0.0, tenMin))
        val result = ReadingStatsAggregator.aggregate(events, idleThresholdMs = 0.0, anchorMs)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("挂机阈值"))
    }

    @Test
    fun `时间戳非有限返回数据不足拒绝`() {
        // 红点：NaN / Infinity 时间戳被参与时长计算，拒绝态断言会红。
        val events = listOf(ev("nan", Double.NaN, tenMin))
        val result = ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("非有限"))
    }

    @Test
    fun `同输入两次汇总结果一致确定性`() {
        // 红点：汇总依赖入参顺序之外的隐式状态，两次结果不一致，比对断言会红。
        val events = listOf(
            ev("d0", 0.0, tenMin, startCh = 1, endCh = 2, chars = 120),
            ev("d1", dayMs, dayMs + tenMin, startCh = 1, endCh = 6, chars = 80),
            ev("d2", 2.0 * dayMs, 2.0 * dayMs + tenMin, chars = 160),
        )
        val first = ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs)
        val second = ReadingStatsAggregator.aggregate(events, idleThresholdMs, anchorMs)
        assertEquals(first.toString(), second.toString())
        val a = first as Aggregated
        val b = second as Aggregated
        assertEquals(a.day.effectiveMs, b.day.effectiveMs, 0.001)
        assertEquals(a.day.closeChars, b.day.closeChars)
        assertEquals(a.day.skippedChars, b.day.skippedChars)
        assertEquals(a.week.buckets.size, b.week.buckets.size)
        assertEquals(a.month.buckets.size, b.month.buckets.size)
    }
}
