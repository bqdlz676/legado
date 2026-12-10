package io.legado.app.core.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 有效时长归因单测：主路径（前台翻页 / 滚动计精读）与边界（空序列、单事件、全后台、全熄屏、
 * 阈值 0、阈值极大、跨零点、一万事件、上限小于阈值、乱序、重复、相等时间戳、跳读、超长截断、
 * 未闭合尾部）逐条锁定。纯 JVM；单测只写不跑，编译留待云端 CI。
 */
class EffectiveReadingAttributorTest {

    private companion object {
        const val IDLE: Long = 5_000L
        const val CAP: Long = 30 * 60_000L
        const val HUGE: Long = 1_000_000_000L
    }

    private fun ev(kind: ReadingEventKind, atMs: Long) = ReadingSessionEvent(kind, atMs)

    private fun params(
        idle: Long = IDLE,
        cap: Long = CAP,
        split: Boolean = false,
        dayMs: Long = EffectiveReadingAttributor.DEFAULT_DAY_MS,
    ) = AttributionParams(idleThresholdMs = idle, singleIntervalCapMs = cap, splitAcrossMidnight = split, dayMs = dayMs)

    private fun asNormal(r: AttributionResult): AttributionResult = when (r.verdict) {
        is AttributionVerdict.Normal -> r
        else -> error("期望 Normal，实际：${r.verdict::class.simpleName}")
    }

    private fun asRejected(r: AttributionResult): AttributionVerdict.Rejected = when (r.verdict) {
        is AttributionVerdict.Rejected -> r.verdict
        else -> error("期望 Rejected，实际：${r.verdict::class.simpleName}")
    }

    private fun asInsufficient(r: AttributionResult): AttributionVerdict.InsufficientData = when (r.verdict) {
        is AttributionVerdict.InsufficientData -> r.verdict
        else -> error("期望 InsufficientData，实际：${r.verdict::class.simpleName}")
    }

    @Test
    fun `空序列落数据不足`() {
        val r = EffectiveReadingAttributor.attribute(emptyList(), params())
        assertEquals(EffectiveReadingAttributor.REASON_EMPTY_EVENTS, asInsufficient(r).reason)
        assertEquals(0, r.intervals.size)
        assertEquals(0L, r.effectiveMs)
    }

    @Test
    fun `单事件落数据不足`() {
        val r = EffectiveReadingAttributor.attribute(listOf(ev(ReadingEventKind.FOREGROUND, 0L)), params())
        asInsufficient(r)
        assertEquals(0, r.intervals.size)
    }

    @Test
    fun `负时间戳落不可受理`() {
        val r = EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, -1L), ev(ReadingEventKind.PAGE_TURN, 1_000L)), params(),
        )
        assertEquals(EffectiveReadingAttributor.REASON_NEGATIVE_TIMESTAMP, asRejected(r).reason)
        assertEquals(0, r.intervals.size)
        assertEquals(0L, r.trimmedMs)
    }

    @Test
    fun `负空闲阈值落不可受理`() {
        val r = EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 1_000L)), params(idle = -1L),
        )
        assertEquals(EffectiveReadingAttributor.REASON_NEGATIVE_IDLE_THRESHOLD, asRejected(r).reason)
    }

    @Test
    fun `负单片上限落不可受理`() {
        val r = EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 1_000L)), params(cap = -1L),
        )
        assertEquals(EffectiveReadingAttributor.REASON_NEGATIVE_CAP, asRejected(r).reason)
    }

    @Test
    fun `非正日界毫秒落不可受理`() {
        val r = EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 1_000L)), params(dayMs = 0L),
        )
        assertEquals(EffectiveReadingAttributor.REASON_INVALID_DAY_MS, asRejected(r).reason)
    }

    @Test
    fun `前台翻页滚动计精读区间`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 1_000L),
                ev(ReadingEventKind.SCROLL, 2_000L), ev(ReadingEventKind.EXIT_READING, 3_000L)), params(),
        ))
        assertEquals(1, r.intervals.size)
        assertEquals(1_000L, r.intervals.first().startMs)
        assertEquals(3_000L, r.intervals.first().endMs)
        assertEquals(2_000L, r.effectiveMs)
        assertEquals(2L, r.effectiveSeconds)
        assertEquals(false, r.hasUnclosedTail)
    }

    @Test
    fun `退出前台时段进后台桶`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 1_000L),
                ev(ReadingEventKind.BACKGROUND, 2_000L), ev(ReadingEventKind.FOREGROUND, 5_000L),
                ev(ReadingEventKind.SCROLL, 6_000L), ev(ReadingEventKind.EXIT_READING, 7_000L)), params(),
        ))
        assertEquals(3_000L, r.trimmedByReason.backgroundMs)
        assertEquals(2_000L, r.effectiveMs)
    }

    @Test
    fun `熄屏时段进熄屏桶`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.SCREEN_OFF, 1_000L), ev(ReadingEventKind.SCREEN_ON, 4_000L),
                ev(ReadingEventKind.PAGE_TURN, 5_000L), ev(ReadingEventKind.EXIT_READING, 6_000L)), params(),
        ))
        assertEquals(3_000L, r.trimmedByReason.screenOffMs)
        assertEquals(1_000L, r.effectiveMs)
    }

    @Test
    fun `超空闲阈值时段进空闲桶`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 1_000L),
                ev(ReadingEventKind.PAGE_TURN, 8_000L), ev(ReadingEventKind.EXIT_READING, 9_000L)), params(idle = 5_000L),
        ))
        assertEquals(8_000L, r.trimmedByReason.idleMs)
        assertEquals(1_000L, r.effectiveMs)
    }

    @Test
    fun `跳章落点到下次动作进跳读桶`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.CHAPTER_JUMP, 1_000L),
                ev(ReadingEventKind.PAGE_TURN, 2_000L), ev(ReadingEventKind.EXIT_READING, 3_000L)), params(),
        ))
        assertEquals(1_000L, r.trimmedByReason.jumpMs)
        assertEquals(1_000L, r.effectiveMs)
    }

    @Test
    fun `超长单片截断余量进超长桶且后续区间保留`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 1_000L),
                ev(ReadingEventKind.PAGE_TURN, 2_400_000L), ev(ReadingEventKind.BACKGROUND, 2_401_000L),
                ev(ReadingEventKind.FOREGROUND, 3_000_000L), ev(ReadingEventKind.PAGE_TURN, 3_010_000L),
                ev(ReadingEventKind.EXIT_READING, 3_020_000L)), params(idle = HUGE, cap = 1_800_000L),
        ))
        assertEquals(2, r.intervals.size)
        assertEquals(1_800_000L, r.intervals.first().endMs - r.intervals.first().startMs)
        assertEquals(3_020_000L, r.intervals.last().endMs)
        assertEquals(600_000L, r.trimmedByReason.oversizeCapMs)
    }

    @Test
    fun `乱序事件先稳定排序再归因`() {
        val ordered = listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 1_000L),
            ev(ReadingEventKind.SCROLL, 2_000L), ev(ReadingEventKind.EXIT_READING, 3_000L))
        val a = asNormal(EffectiveReadingAttributor.attribute(ordered, params()))
        val b = asNormal(EffectiveReadingAttributor.attribute(ordered.reversed(), params()))
        assertEquals(a.effectiveMs, b.effectiveMs)
        assertEquals(a.intervals, b.intervals)
    }

    @Test
    fun `同类型同毫秒重复事件去重不重复计时`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.FOREGROUND, 0L),
                ev(ReadingEventKind.PAGE_TURN, 1_000L), ev(ReadingEventKind.EXIT_READING, 2_000L)), params(),
        ))
        assertEquals(1, r.duplicateEventCount)
        assertEquals(1_000L, r.effectiveMs)
    }

    @Test
    fun `相等时间戳零长段不计有效也不进裁剪桶`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 0L),
                ev(ReadingEventKind.EXIT_READING, 0L)), params(),
        ))
        assertEquals(0L, r.effectiveMs)
        assertEquals(0L, r.trimmedMs)
    }

    @Test
    fun `阈值为零时正长间隙全归空闲`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 1_000L),
                ev(ReadingEventKind.EXIT_READING, 2_000L)), params(idle = 0L),
        ))
        assertEquals(0L, r.effectiveMs)
        assertEquals(2_000L, r.trimmedByReason.idleMs)
    }

    @Test
    fun `阈值极大时动作间隙全计有效`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 1_000L),
                ev(ReadingEventKind.EXIT_READING, 90_000L)), params(idle = HUGE),
        ))
        assertEquals(89_000L, r.effectiveMs)
    }

    @Test
    fun `跨零点拆分开启时区间在边界切开`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 80_000_000L), ev(ReadingEventKind.PAGE_TURN, 80_001_000L),
                ev(ReadingEventKind.EXIT_READING, 90_000_000L)), params(idle = HUGE, cap = HUGE, split = true),
        ))
        assertEquals(2, r.intervals.size)
        assertEquals(86_400_000L, r.intervals[0].endMs)
        assertEquals(86_400_000L, r.intervals[1].startMs)
    }

    @Test
    fun `跨零点拆分关闭时区间整段保留`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 80_000_000L), ev(ReadingEventKind.PAGE_TURN, 80_001_000L),
                ev(ReadingEventKind.EXIT_READING, 90_000_000L)), params(idle = HUGE, split = false),
        ))
        assertEquals(1, r.intervals.size)
    }

    @Test
    fun `无退出阅读事件标未闭合尾部`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 1_000L),
                ev(ReadingEventKind.SCROLL, 2_000L)), params(),
        ))
        assertEquals(true, r.hasUnclosedTail)
        assertEquals(2_000L, r.intervals.last().endMs)
    }

    @Test
    fun `有退出阅读事件尾部闭合`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 1_000L),
                ev(ReadingEventKind.EXIT_READING, 2_000L)), params(),
        ))
        assertEquals(false, r.hasUnclosedTail)
    }

    @Test
    fun `全后台序列有效秒为零并进后台桶`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.BACKGROUND, 0L), ev(ReadingEventKind.BACKGROUND, 1_000L),
                ev(ReadingEventKind.BACKGROUND, 2_000L)), params(),
        ))
        assertEquals(0L, r.effectiveMs)
        assertEquals(2_000L, r.trimmedByReason.backgroundMs)
    }

    @Test
    fun `全熄屏序列有效秒为零并进熄屏桶`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.SCREEN_OFF, 0L), ev(ReadingEventKind.SCREEN_OFF, 1_000L)), params(),
        ))
        assertEquals(0L, r.effectiveMs)
        assertEquals(1_000L, r.trimmedByReason.screenOffMs)
    }

    @Test
    fun `单片上限小于阈值时按上限截断`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 100L),
                ev(ReadingEventKind.PAGE_TURN, 3_000L), ev(ReadingEventKind.EXIT_READING, 3_100L)),
            params(idle = HUGE, cap = 1_000L),
        ))
        assertEquals(1_000L, r.intervals.first().endMs - r.intervals.first().startMs)
        assertEquals(2_000L, r.trimmedByReason.oversizeCapMs)
    }

    @Test
    fun `一万事件两次归因结果逐位相等`() {
        val events = buildList {
            add(ev(ReadingEventKind.FOREGROUND, 0L))
            for (i in 1 until 10_000) add(ev(ReadingEventKind.PAGE_TURN, i * 100L))
        }
        val a = EffectiveReadingAttributor.attribute(events, params(idle = HUGE))
        val b = EffectiveReadingAttributor.attribute(events, params(idle = HUGE))
        assertEquals(a, b)
        assertTrue(a.intervals.isNotEmpty())
    }

    @Test
    fun `有效秒按毫秒向下取整`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 100L),
                ev(ReadingEventKind.EXIT_READING, 1_600L)), params(idle = HUGE),
        ))
        assertEquals(1_500L, r.effectiveMs)
        assertEquals(1L, r.effectiveSeconds)
    }

    @Test
    fun `混合序列有效与裁剪之和等于总跨度`() {
        val events = listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.PAGE_TURN, 1_000L),
            ev(ReadingEventKind.BACKGROUND, 2_000L), ev(ReadingEventKind.FOREGROUND, 5_000L),
            ev(ReadingEventKind.SCREEN_OFF, 5_500L), ev(ReadingEventKind.SCREEN_ON, 7_000L),
            ev(ReadingEventKind.PAGE_TURN, 7_500L), ev(ReadingEventKind.EXIT_READING, 8_000L))
        val r = asNormal(EffectiveReadingAttributor.attribute(events, params()))
        assertEquals(8_000L, r.effectiveMs + r.trimmedMs)
        assertEquals(r.trimmedMs, r.trimmedByReason.totalMs)
    }

    @Test
    fun `滚动动作刷新最近操作时刻`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.FOREGROUND, 0L), ev(ReadingEventKind.SCROLL, 1_000L),
                ev(ReadingEventKind.EXIT_READING, 2_000L)), params(),
        ))
        assertEquals(1_000L, r.effectiveMs)
    }

    @Test
    fun `亮屏后重新翻页恢复有效`() {
        val r = asNormal(EffectiveReadingAttributor.attribute(
            listOf(ev(ReadingEventKind.SCREEN_OFF, 1_000L), ev(ReadingEventKind.SCREEN_ON, 2_000L),
                ev(ReadingEventKind.PAGE_TURN, 3_000L), ev(ReadingEventKind.EXIT_READING, 4_000L)), params(),
        ))
        assertEquals(1_000L, r.trimmedByReason.screenOffMs)
        assertEquals(1_000L, r.effectiveMs)
    }

    @Test
    fun `不可受理分支五桶全零且区间为空`() {
        val r = EffectiveReadingAttributor.attribute(listOf(ev(ReadingEventKind.FOREGROUND, -5L)), params())
        asRejected(r)
        assertEquals(0, r.intervals.size)
        assertEquals(0L, r.trimmedByReason.totalMs)
        assertEquals(0L, r.effectiveSeconds)
    }
}
