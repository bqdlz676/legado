package io.legado.app.core.compute

import io.legado.app.core.compute.ReadingPaceEstimator.AggregateOutcome.Aggregated
import io.legado.app.core.compute.ReadingPaceEstimator.DayRecord
import io.legado.app.core.compute.ReadingPaceEstimator.PaceOutcome.Estimated
import io.legado.app.core.compute.ReadingPaceEstimator.PaceOutcome.InsufficientData
import io.legado.app.core.compute.ReadingPaceEstimator.PaceOutcome.Skewed
import io.legado.app.core.compute.ReadingPaceEstimator.PaceOutcome.Sparse
import io.legado.app.core.compute.ReadingPaceEstimator.ReadingEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReadingPaceEstimator] 阅读时长与速度估计纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：单段估速、超长停顿剔除、瞬时误触剔除、剩余时长区间、
 * 跨日累计、连续天数、昼夜分账，以及事件 0 / 时间戳倒退 / 有效时长 0 / 字数 0 /
 * 剩余字数为负 / 日期非法等拒绝分支、同输入确定性。每条用例标注「改坏哪条生产规则
 * 会让它红」。
 */
class ReadingPaceEstimatorTest {

    /** 夹具快捷构造事件；默认日间、推进 100 字。 */
    private fun ev(t: Long, chars: Int = 100, night: Boolean = false): ReadingEvent =
        ReadingEvent(timestampMs = t, charsAdvanced = chars, isNight = night)

    /** 夹具快捷构造单日记录。 */
    private fun day(
        key: String,
        chars: Int = 100,
        activeMs: Long = 60_000L,
        nightMs: Long = 0L,
        dayMs: Long = 60_000L,
    ): DayRecord = DayRecord(key, chars, activeMs, nightMs, dayMs)

    @Test
    fun `单段有效间隔算出字每分钟速度`() {
        // 红点：有效间隔未累计时长 / 字数，或速度算成每秒，pace 与 summary 断言会红。
        val events = listOf(ev(0), ev(60_000), ev(120_000), ev(180_000))
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = 800)
        assertTrue(result is Estimated)
        val estimated = result as Estimated
        // 400 字 / 3 分钟 ≈ 133.33 字每分钟。
        assertEquals(133.333, estimated.pace, 0.01)
        assertEquals(400, estimated.summary.charsRead)
        assertEquals(180_000L, estimated.summary.effectiveMs)
        assertEquals(3, estimated.summary.admissibleGaps)
    }

    @Test
    fun `超长停顿间隔切开不计入有效时长`() {
        // 红点：停顿间隔被算进 effectiveMs，或 longPauses 漏计，时长与计数断言会红。
        val pause = ReadingPaceEstimator.MAX_PAUSE_MS + 60_000L
        val events = listOf(
            ev(0),
            ev(60_000),
            ev(60_000 + pause),
            ev(60_000 + pause + 60_000),
            ev(60_000 + pause + 120_000),
        )
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = 300)
        assertTrue(result is Estimated)
        val summary = (result as Estimated).summary
        assertEquals(1, summary.longPauses)
        assertEquals(0, summary.instantTouches)
        // 三段有效间隔各 60 秒，停顿段不计。
        assertEquals(180_000L, summary.effectiveMs)
    }

    @Test
    fun `瞬时误触间隔剔除且其推进字数不计`() {
        // 红点：误触间隔被计时长，或误触条目的字数被算进 charsRead，时长 / 字数断言会红。
        val events = listOf(
            ev(0),
            ev(100), // 100ms < 300ms，误触
            ev(60_000),
            ev(120_000),
            ev(180_000),
        )
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = 300)
        assertTrue(result is Estimated)
        val summary = (result as Estimated).summary
        assertEquals(1, summary.instantTouches)
        assertEquals(180_000L, summary.effectiveMs)
        // 首条 100 + 三条有效各 100；误触条目的 100 不计。
        assertEquals(400, summary.charsRead)
    }

    @Test
    fun `剩余时长只给快慢区间且两端有序`() {
        // 红点：区间退化成单点、快慢端倒置，或低端点估为 0，区间断言会红。
        val events = listOf(ev(0), ev(60_000), ev(120_000), ev(180_000))
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = 800)
        val remaining = (result as Estimated).remaining
        assertEquals(800, remaining.remainingChars)
        assertTrue(remaining.lowMinutes > 0.0)
        assertTrue(remaining.lowMinutes < remaining.highMinutes)
    }

    @Test
    fun `跨日累计字数时长昼夜分别求和`() {
        // 红点：合计漏日 / 昼夜分账串账，total 断言会红。
        val records = listOf(
            day("2026-11-30", chars = 300, activeMs = 1_800_000, nightMs = 600_000, dayMs = 1_200_000),
            day("2026-12-01", chars = 200, activeMs = 1_200_000, nightMs = 0, dayMs = 1_200_000),
        )
        val outcome = ReadingPaceEstimator.aggregateDays(records)
        assertTrue(outcome is Aggregated)
        val aggregated = outcome as Aggregated
        assertEquals(2, aggregated.totalDays)
        assertEquals(500, aggregated.totalChars)
        assertEquals(3_000_000L, aggregated.totalActiveMs)
        assertEquals(600_000L, aggregated.nightMs)
        assertEquals(2_400_000L, aggregated.dayMs)
    }

    @Test
    fun `连续阅读天数按相邻日串计最长段`() {
        // 红点：断档未断开或日差判定错，streakDays 断言会红。28→29→30 连三天，02 断开。
        val records = listOf(
            day("2026-11-28"),
            day("2026-11-29"),
            day("2026-11-30"),
            day("2026-12-02"),
        )
        val outcome = ReadingPaceEstimator.aggregateDays(records)
        assertEquals(3, (outcome as Aggregated).streakDays)
    }

    @Test
    fun `夜间日间时长按事件标注分开统计`() {
        // 红点：昼夜分账串到同一侧，nightMs / dayMs 断言会红。
        val events = listOf(
            ev(0, night = false),
            ev(60_000, night = true),
            ev(120_000, night = false),
            ev(180_000, night = true),
        )
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = 100)
        val summary = (result as Estimated).summary
        assertEquals(120_000L, summary.nightMs)
        assertEquals(60_000L, summary.dayMs)
    }

    @Test
    fun `事件数为零拒绝估速`() {
        // 红点：空列表走进算速分支出默认结果，类型断言会红。
        val result = ReadingPaceEstimator.estimateSegment(emptyList(), remainingChars = 100)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `时间戳倒退拒绝估速`() {
        // 红点：倒退被静默排序或夹取，类型断言会红。
        val events = listOf(ev(100), ev(50))
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = 100)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("倒退"))
    }

    @Test
    fun `有效时长为零拒绝估速`() {
        // 红点：全误触仍出速度（分母 0 或默认值），类型断言会红。
        val events = listOf(ev(0), ev(100), ev(200))
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = 100)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("有效阅读时长为 0"))
    }

    @Test
    fun `计入字数为零拒绝估速`() {
        // 红点：字数 0 被默认速度兜底，类型断言会红。
        val events = listOf(ev(0, chars = 0), ev(60_000, chars = 0), ev(120_000, chars = 0), ev(180_000, chars = 0))
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = 100)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("字数"))
    }

    @Test
    fun `同输入两次调用结果一致确定性`() {
        // 红点：实现引入随机 / 顺序敏感的不稳定状态，两次结果不等会红。
        val events = listOf(ev(0), ev(60_000), ev(120_000), ev(180_000))
        val first = ReadingPaceEstimator.estimateSegment(events, remainingChars = 300)
        val second = ReadingPaceEstimator.estimateSegment(events, remainingChars = 300)
        assertEquals(first, second)
    }

    @Test
    fun `剩余字数为零标记读完且区间归零`() {
        // 红点：读完仍出非零区间或 done 未置位，字段断言会红。
        val events = listOf(ev(0), ev(60_000), ev(120_000), ev(180_000))
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = 0)
        assertTrue(result is Estimated)
        val estimated = result as Estimated
        assertTrue(estimated.done)
        assertEquals(0.0, estimated.remaining.lowMinutes, 0.0)
        assertEquals(0.0, estimated.remaining.highMinutes, 0.0)
    }

    @Test
    fun `剩余字数为负拒绝估速`() {
        // 红点：负剩余字数被夹取成 0 或默认值，类型断言会红。
        val events = listOf(ev(0), ev(60_000), ev(120_000), ev(180_000))
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = -5)
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("剩余字数"))
    }

    @Test
    fun `有效间隔不足归 Sparse 粗估`() {
        // 红点：样本少被直接放进 Estimated，类型断言会红。
        val events = listOf(ev(0), ev(60_000))
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = 100)
        assertTrue(result is Sparse)
        assertTrue((result as Sparse).reason.isNotBlank())
    }

    @Test
    fun `停顿误触占比过高归 Skewed 失真`() {
        // 红点：污染样本被放进 Estimated，类型断言会红。
        val pause = ReadingPaceEstimator.MAX_PAUSE_MS + 60_000L
        // 三段有效间隔夹三条停顿：有效数达 Sparse 下限，但剔除占比 3/6 = 50% 触 Skewed 阈值。
        val events = listOf(
            ev(0),
            ev(60_000),
            ev(60_000 + pause),
            ev(60_000 + pause + 60_000),
            ev(60_000 + 2 * pause + 60_000),
            ev(60_000 + 2 * pause + 120_000),
            ev(60_000 + 3 * pause + 120_000),
        )
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = 100)
        assertTrue(result is Skewed)
        assertTrue((result as Skewed).reason.contains("失真"))
    }

    @Test
    fun `日期键非 ISO 格式聚合拒绝`() {
        // 红点：坏日期被静默当成合法日参与连续天数，类型断言会红。
        val outcome = ReadingPaceEstimator.aggregateDays(listOf(day("2026/12/01")))
        assertTrue(outcome is ReadingPaceEstimator.AggregateOutcome.InsufficientData)
        assertTrue((outcome as ReadingPaceEstimator.AggregateOutcome.InsufficientData).reason.contains("ISO"))
    }

    @Test
    fun `时间戳为负拒绝估速`() {
        // 红点：负时间戳被夹取为 0 继续算速，类型断言会红。
        val events = listOf(ev(-1_000), ev(60_000))
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = 100)
        assertTrue(result is InsufficientData)
    }

    @Test
    fun `事件字数为负拒绝估速`() {
        // 红点：负字数被静默取 0 兜底，类型断言会红。
        val events = listOf(ev(0, chars = -1), ev(60_000), ev(120_000), ev(180_000))
        val result = ReadingPaceEstimator.estimateSegment(events, remainingChars = 100)
        assertTrue(result is InsufficientData)
    }
}
