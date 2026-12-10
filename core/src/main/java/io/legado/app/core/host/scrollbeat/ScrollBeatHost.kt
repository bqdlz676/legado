package io.legado.app.core.host.scrollbeat

import io.legado.app.core.host.scrollbeat.BeatEvent
import io.legado.app.core.host.scrollbeat.BeatMark
import io.legado.app.core.host.scrollbeat.BeatStage
import io.legado.app.core.host.scrollbeat.BeatState
import io.legado.app.core.host.scrollbeat.ScrollBeatStats
import kotlin.math.abs

/**
 * 滚动节奏状态机迁移器（纯 JVM，可单测）。
 *
 * 职责：接收 [BeatEvent]，依据本包冻结的迁移规则产出下一个 [BeatState] 与显式
 * [BeatStage]。视觉侧不得就地改状态，只能发事件；时间毫秒值由事件携带，本包不读系统时钟。
 *
 * 迁移要点（对应派单判据）：
 * - 判据 ①：Drag 累加 offset 并钳到 [0, maxPx]，触顶 / 触底置标志并计 overscroll；
 * - 判据 ②：速度按 delta/dt 算，dtMs=0 时不更新速度，计 rejected；
 * - 判据 ③：Fling 后每 tick 按 [DECAY] 衰减，|v| < [SETTLE_EPS] 停止，计 settled；
 * - 判据 ④：到达边界立即清速度（不回弹），计 stopped；
 * - 判据 ⑤：静止时 Tick 无副作用且不计事件；
 * - 判据 ⑥：Ready 常规；Degraded 有 overscroll；Empty 未布局（maxPx=0）；Failed 保留位。
 */
class ScrollBeatHost {

    /** 当前位置快照（不可变，外部只读）。 */
    var state: BeatState = BeatState(offsetPx = 0, velocityPx = 0f, atTop = true, atBottom = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BeatStage = BeatStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BeatMark = BeatMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ScrollBeatStats = ScrollBeatStats.Empty
        private set

    /** 可滚范围上限；未布局为 0。 */
    private var maxPx: Int = 0

    /** 当前交互模式：空闲 / 拖动 / 惯性。 */
    private var mode: Mode = Mode.IDLE

    /** 是否曾越界；一旦出现持续保持 Degraded。 */
    private var overscrollSeen: Boolean = false

    private enum class Mode { IDLE, DRAG, FLING }

    /** 事件入口；静止 Tick 直接返回且不计事件。 */
    fun dispatch(event: BeatEvent): BeatState {
        if (event is BeatEvent.Tick && mode == Mode.IDLE && state.velocityPx == 0f) {
            return state
        }
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BeatEvent.Drag -> onDrag(event.deltaPx, event.dtMs)
            BeatEvent.Release -> onRelease()
            is BeatEvent.Fling -> onFling(event.velocityPx)
            is BeatEvent.Tick -> onTick(event.nowMs, event.dtMs)
            is BeatEvent.Clamp -> onClamp(event.maxPx)
        }
    }

    private fun onDrag(delta: Int, dt: Int): BeatState {
        mode = Mode.DRAG
        // 判据 ②：dtMs=0 不更新速度，offset 也不移动。
        if (dt <= 0) {
            lastMark = BeatMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            recomputeStage()
            return state
        }

        val upper = if (maxPx > 0) maxPx else 0
        val rawOffset = state.offsetPx + delta
        val belowTop = rawOffset < 0
        val aboveBottom = maxPx > 0 && rawOffset > maxPx
        val over = belowTop || aboveBottom
        val clamped = rawOffset < 0 || rawOffset > upper
        val nextOffset = rawOffset.coerceIn(0, upper)
        val atTop = nextOffset <= 0
        val atBottom = maxPx > 0 && nextOffset >= maxPx

        var velocity = delta.toFloat() / dt.toFloat()
        val stopped = atTop || atBottom
        if (stopped) {
            // 判据 ④：到达边界立即清速度，不回弹。
            velocity = 0f
        }
        if (over) {
            overscrollSeen = true
        }
        state = BeatState(nextOffset, velocity, atTop, atBottom)
        lastMark = when {
            stopped -> BeatMark.STOPPED
            over -> BeatMark.OVERSCROLL
            clamped -> BeatMark.CLAMPED
            else -> BeatMark.PLAIN
        }
        stats = stats.copy(
            clampedCount = stats.clampedCount + if (clamped) 1 else 0,
            overscrollCount = stats.overscrollCount + if (over) 1 else 0,
            stoppedCount = stats.stoppedCount + if (stopped) 1 else 0,
        )
        recomputeStage()
        return state
    }

    private fun onRelease(): BeatState {
        mode = Mode.IDLE
        state = state.copy(velocityPx = 0f)
        lastMark = BeatMark.PLAIN
        recomputeStage()
        return state
    }

    private fun onFling(v: Float): BeatState {
        // 非有限速度会进衰减/位移算术，Inf 位移 coerceIn 夹不回来，先拒入。
        if (!v.isFinite()) {
            lastMark = BeatMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            recomputeStage()
            return state
        }
        mode = Mode.FLING
        state = state.copy(velocityPx = v)
        lastMark = BeatMark.PLAIN
        recomputeStage()
        return state
    }

    private fun onTick(nowMs: Long, dtMs: Int): BeatState {
        if (mode != Mode.FLING) {
            lastMark = BeatMark.INVALID
            return state
        }
        // 判据 ④：贴边惯性立即清速度，不回弹。
        if (state.atTop || state.atBottom) {
            mode = Mode.IDLE
            state = state.copy(velocityPx = 0f)
            stats = stats.copy(stoppedCount = stats.stoppedCount + 1)
            lastMark = BeatMark.STOPPED
            recomputeStage()
            return state
        }
        val decayed = state.velocityPx * DECAY
        // 判据 ③：惯性衰减到阈值内自然停止。
        if (abs(decayed) < SETTLE_EPS) {
            mode = Mode.IDLE
            state = state.copy(velocityPx = 0f)
            stats = stats.copy(settledCount = stats.settledCount + 1)
            lastMark = BeatMark.SETTLED
        } else {
            state = state.copy(velocityPx = decayed)
            lastMark = BeatMark.PLAIN
        }
        recomputeStage()
        return state
    }

    private fun onClamp(max: Int): BeatState {
        maxPx = max
        val upper = if (max > 0) max else 0
        val next = state.offsetPx.coerceIn(0, upper)
        val atTop = next <= 0
        val atBottom = max > 0 && next >= max
        val velocity = if (atTop || atBottom) 0f else state.velocityPx
        state = BeatState(next, velocity, atTop, atBottom)
        lastMark = BeatMark.PLAIN
        recomputeStage()
        return state
    }

    /** 按布局状态与越界标记落四态；统计累计值不在复位时清零。 */
    private fun recomputeStage() {
        stage = when {
            maxPx <= 0 -> BeatStage.Empty
            overscrollSeen -> BeatStage.Degraded
            else -> BeatStage.Ready
        }
    }

    companion object {
        /** 判据 ③：惯性每帧衰减系数。 */
        const val DECAY: Float = 0.92f

        /** 判据 ③：惯性停止速度阈值（像素 / 毫秒）。 */
        const val SETTLE_EPS: Float = 20f
    }
}
