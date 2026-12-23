package io.legado.app.core.host.readingtimer

import io.legado.app.core.host.readingtimer.DAY_MS
import io.legado.app.core.host.readingtimer.SEGMENT_MIN_MS
import io.legado.app.core.host.readingtimer.SESSION_CAP_MS
import io.legado.app.core.host.readingtimer.ReadingTimerStats
import io.legado.app.core.host.readingtimer.TimerEvent
import io.legado.app.core.host.readingtimer.TimerMark
import io.legado.app.core.host.readingtimer.TimerStage
import io.legado.app.core.host.readingtimer.TimerState

/**
 * 阅读计时状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 前台开口段累计，后台结算暂停；开口段不读时钟，起点 / 截止全靠事件携带的 atMs（判据①）；
 * - 入账时按周一 00:00 自然周切日，跨周片段拆成两段分别进周账（判据②）；
 * - 单段超 4 小时只记 4 小时，超额计 capped（判据③）；
 * - 不足 30 秒的片段不入账，计 dropped（判据④）；
 * - [TimerEvent.Tick] 只刷新最近时间戳并回报累计值，不改动开口段与账目，重复调用结果一致（判据⑤）；
 * - 时间倒流 / 负时间戳进 Failed；有丢弃片段为 Degraded；从未开始为 Empty（判据⑥）。
 *
 * 边界兜底：后台态重复 Background、无开口段时 Flush 一律拒绝不崩；周账与累计值互不覆盖。
 */
class ReadingTimerHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: TimerState = TimerState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TimerStage = TimerStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TimerMark = TimerMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingTimerStats = ReadingTimerStats.Empty
        private set

    /** 各自然周入账时长（毫秒），只读视图供观测与单测。 */
    val weekly: Map<String, Long>
        get() = weekBreakdown.toMap()

    private var sessionStartMs: Long? = null
    private var accumulatedMs: Long = 0L
    private var weekKey: String = ""
    private var foreground: Boolean = false
    private val weekBreakdown: MutableMap<String, Long> = mutableMapOf()
    private var openSegmentStartMs: Long? = null
    private var lastAtMs: Long = 0L

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TimerEvent): TimerState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = TimerMark.PLAIN
        return when (event) {
            is TimerEvent.Foreground -> onForeground(event.atMs)
            is TimerEvent.Background -> onBackground(event.atMs)
            is TimerEvent.Tick -> onTick(event.atMs)
            TimerEvent.Flush -> onFlush()
        }
    }

    /** Tick 专用：幂等回报当前累计值，不改动任何账目与开口段。 */
    fun tick(atMs: Long): Long {
        lastAtMs = atMs
        return accumulatedMs
    }

    private fun onForeground(atMs: Long): TimerState {
        if (foreground) {
            lastMark = TimerMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        if (atMs < 0L) {
            stage = TimerStage.Failed
            reason = "时间戳为负：$atMs"
            lastMark = TimerMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        sessionStartMs = atMs
        openSegmentStartMs = atMs
        lastAtMs = atMs
        foreground = true
        weekKey = weekKeyOf(atMs)
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onBackground(atMs: Long): TimerState {
        if (!foreground) {
            lastMark = TimerMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        val start = sessionStartMs
        if (start != null && atMs < start) {
            stage = TimerStage.Failed
            reason = "时间倒流：截止 $atMs 早于开口 $start"
            lastMark = TimerMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            foreground = false
            sessionStartMs = null
            openSegmentStartMs = null
            return snapshot()
        }
        if (start != null) {
            bookSegment(start, atMs)
        }
        foreground = false
        sessionStartMs = null
        openSegmentStartMs = null
        lastAtMs = atMs
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onTick(atMs: Long): TimerState {
        lastAtMs = atMs
        return snapshot()
    }

    private fun onFlush(): TimerState {
        val open = openSegmentStartMs
        if (!foreground || open == null) {
            lastMark = TimerMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        bookSegment(open, lastAtMs)
        openSegmentStartMs = lastAtMs
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    /** 结算一段开口时长：先封顶，再剔短段，最后按自然周切分入账。 */
    private fun bookSegment(startMs: Long, endMs: Long) {
        if (endMs <= startMs) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return
        }
        val raw = endMs - startMs
        var booked = raw
        if (raw > SESSION_CAP_MS) {
            booked = SESSION_CAP_MS
            stats = stats.copy(cappedCount = stats.cappedCount + 1)
            lastMark = TimerMark.CAPPED
        }
        if (booked < SEGMENT_MIN_MS) {
            stats = stats.copy(droppedCount = stats.droppedCount + 1)
            lastMark = TimerMark.DROPPED
            return
        }
        var cursor = startMs
        while (true) {
            val key = weekKeyOf(cursor)
            // 周界 = 下一个周一 00:00：mondayOf(cursor) 是本周一的天序号，
            // 下周一需再加 7 天；写成 +1 会退回本周一，游标不前进，跨周/同周入账都死循环。
            val boundary = (mondayOf(cursor) + 7) * DAY_MS
            if (endMs <= boundary) {
                addToWeek(key, endMs - cursor)
                break
            }
            addToWeek(key, boundary - cursor)
            cursor = boundary
        }
        accumulatedMs += booked
    }

    private fun addToWeek(key: String, partMs: Long) {
        weekBreakdown[key] = (weekBreakdown[key] ?: 0L) + partMs
    }

    private fun mondayOf(atMs: Long): Long {
        val days = Math.floorDiv(atMs, DAY_MS)
        return days - Math.floorMod(days + 3, 7)
    }

    private fun weekKeyOf(atMs: Long): String = "week-${mondayOf(atMs)}"

    private fun deriveStage(): TimerStage {
        if (stats.droppedCount > 0) {
            return TimerStage.Degraded
        }
        if (!foreground && accumulatedMs == 0L && weekBreakdown.isEmpty()) {
            return TimerStage.Empty
        }
        return TimerStage.Ready
    }

    private fun snapshot(): TimerState {
        state = TimerState(
            sessionStartMs = sessionStartMs,
            accumulatedMs = accumulatedMs,
            weekKey = weekKey,
            foreground = foreground,
        )
        return state
    }
}
