package io.legado.app.core.host.longpress

import kotlin.math.max

import io.legado.app.core.host.longpress.LongpressEvent
import io.legado.app.core.host.longpress.LongpressMark
import io.legado.app.core.host.longpress.LongpressSnapshot
import io.legado.app.core.host.longpress.LongpressStage
import io.legado.app.core.host.longpress.LongpressVerdict
import io.legado.app.core.host.longpress.LongpressStats

/**
 * 长按判定迁移器（纯 JVM，可单测）。
 *
 * 判定口径（阈值入参，整数几何）：
 * - 按住时长 = 抬起时刻 - 按下时刻；漂移 = 触点相对锚点的切比雪夫距离；
 * - 漂移超阈 → 拖选；未超阈且时长达标 → 长按命中；否则短按取消；
 * - 时刻为负、抬起早于按下、阈值为负：落对应拒收或非法态，不抛异常；
 * - 四态 Ready / Degraded(有损耗) / Empty(无样本) / Failed(非法入参)。
 */
class LongpressHost {

    /** 初始占位快照：未收口。 */
    var state: LongpressSnapshot = LongpressSnapshot(
        verdict = LongpressVerdict.CANCEL,
        holdMs = 0L,
        driftPx = 0,
        settled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: LongpressStage = LongpressStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LongpressMark = LongpressMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LongpressStats = LongpressStats.Empty
        private set

    /** 长按所需时长（ms），默认 500。 */
    private var holdMsThreshold: Long = 500L

    /** 允许漂移（px），默认 10。 */
    private var driftThresholdPx: Int = 10

    /** 锚点坐标。 */
    private var downX: Int = 0

    private var downY: Int = 0

    /** 按下时刻。 */
    private var downTimeMs: Long = 0L

    /** 行程中最大漂移。 */
    private var maxDriftPx: Int = 0

    /** 是否处于按下态。 */
    private var hasDown: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: LongpressEvent): LongpressSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LongpressEvent.Down -> onDown(event.x, event.y, event.nowMs)
            is LongpressEvent.Move -> onMove(event.x, event.y, event.nowMs)
            is LongpressEvent.Release -> onRelease(event.nowMs)
            is LongpressEvent.Configure -> onConfigure(event.holdMs, event.driftPx)
            LongpressEvent.Reset -> onReset()
        }
    }

    /** 按下：记录锚点与时刻，复位行程漂移。 */
    fun down(x: Int, y: Int, nowMs: Long): LongpressSnapshot {
        if (nowMs < 0L) {
            return markInvalid("negative-down-time", "down time is negative")
        }
        downX = x
        downY = y
        downTimeMs = nowMs
        maxDriftPx = 0
        hasDown = true
        lastMark = LongpressMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    /** 移动：累计最大漂移；无锚点的移动拒收。 */
    fun move(x: Int, y: Int, nowMs: Long): LongpressSnapshot {
        if (nowMs < 0L) {
            return markInvalid("negative-move-time", "move time is negative")
        }
        if (!hasDown) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = LongpressMark.CANCEL
            lastHint = "move-before-down"
            refreshStage()
            return state
        }
        val drift = chebyshev(x, y, downX, downY)
        if (drift > maxDriftPx) maxDriftPx = drift
        lastMark = LongpressMark.PLAIN
        lastHint = ""
        return state
    }

    /** 抬起：按时长与漂移收口三态。 */
    fun release(nowMs: Long): LongpressSnapshot {
        if (nowMs < 0L) {
            return markInvalid("negative-release-time", "release time is negative")
        }
        if (!hasDown) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = LongpressMark.CANCEL
            lastHint = "release-before-down"
            refreshStage()
            return state
        }
        if (nowMs < downTimeMs) {
            return markInvalid("release-before-down-clock", "release precedes down")
        }
        val hold = nowMs - downTimeMs
        val verdict = when {
            maxDriftPx > driftThresholdPx -> LongpressVerdict.DRAG_SELECT
            hold >= holdMsThreshold -> LongpressVerdict.LONG_HIT
            else -> LongpressVerdict.CANCEL
        }
        state = LongpressSnapshot(
            verdict = verdict,
            holdMs = hold,
            driftPx = maxDriftPx,
            settled = true,
        )
        when (verdict) {
            LongpressVerdict.LONG_HIT -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = LongpressMark.LONG
            }
            LongpressVerdict.DRAG_SELECT -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = LongpressMark.DRAG
            }
            LongpressVerdict.CANCEL -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = LongpressMark.CANCEL
            }
        }
        lastHint = ""
        hasDown = false
        refreshStage()
        return state
    }

    /** 重设阈值；负值落非法态，不覆盖既有阈值。 */
    fun configure(holdMs: Long, driftPx: Int): LongpressSnapshot {
        if (holdMs < 0L || driftPx < 0) {
            return markInvalid("negative-threshold", "threshold is negative")
        }
        holdMsThreshold = holdMs
        driftThresholdPx = driftPx
        lastMark = LongpressMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onDown(x: Int, y: Int, nowMs: Long): LongpressSnapshot = down(x, y, nowMs)

    private fun onMove(x: Int, y: Int, nowMs: Long): LongpressSnapshot = move(x, y, nowMs)

    private fun onRelease(nowMs: Long): LongpressSnapshot = release(nowMs)

    private fun onConfigure(holdMs: Long, driftPx: Int): LongpressSnapshot = configure(holdMs, driftPx)

    /** 切比雪夫距离：横纵偏移的最大值。 */
    private fun chebyshev(x: Int, y: Int, ox: Int, oy: Int): Int =
        max(abs(x - ox), abs(y - oy))

    private fun abs(v: Int): Int = if (v < 0) -v else v

    private fun markInvalid(hint: String, cause: String): LongpressSnapshot {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = LongpressMark.INVALID
        lastHint = hint
        stage = LongpressStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): LongpressSnapshot {
        state = LongpressSnapshot(
            verdict = LongpressVerdict.CANCEL,
            holdMs = 0L,
            driftPx = 0,
            settled = false,
        )
        holdMsThreshold = 500L
        driftThresholdPx = 10
        downX = 0
        downY = 0
        downTimeMs = 0L
        maxDriftPx = 0
        hasDown = false
        stats = stats.copy(finishedCount = 0)
        stage = LongpressStage.Empty
        reason = ""
        lastMark = LongpressMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == LongpressStage.Failed) return
        stage = when {
            stats.rejectedCount > 0 || stats.clampedCount > 0 -> LongpressStage.Degraded
            stats.finishedCount == 0 -> LongpressStage.Empty
            else -> LongpressStage.Ready
        }
    }
}
