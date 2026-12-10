package io.legado.app.core.host.gesturetap

import io.legado.app.core.host.gesturetap.TapDecision
import io.legado.app.core.host.gesturetap.TapEvent
import io.legado.app.core.host.gesturetap.TapMark
import io.legado.app.core.host.gesturetap.TapStage
import io.legado.app.core.host.gesturetap.TapState
import kotlin.math.sqrt

/**
 * 点击与长按判定迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 位移在容差内、时长 ≥ 长按阈值：[TapDecision.LONG_PRESS]；
 * - 位移在容差内、时长不足：[TapDecision.TAP]；
 * - 位移越容差：[TapDecision.JITTER_IGNORED]，时长再长也不算长按；
 * - 抬起早于按下 / 阈值为负：落非法态，不抛异常；
 * - 抬起无配对按下：按乱序拒收；
 * - 四态 Ready / Degraded(出现抖动) / Empty(无样本) / Failed(非法入参)。
 */
class GesturetapHost {

    /** 当前判定快照（不可变，外部只读）。 */
    var state: TapState = TapState(
        decision = TapDecision.TAP,
        durationMs = 0L,
        displacementPx = 0.0F,
        downX = 0,
        downY = 0,
        upX = 0,
        upY = 0,
        pending = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TapStage = TapStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TapMark = TapMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GesturetapStats = GesturetapStats.Empty
        private set

    /** 长按阈值（ms），默认 400。 */
    private var longPressMs: Long = 400L

    /** 抖动容差（px），默认 8。 */
    private var slopPx: Float = 8.0F

    /** 是否存在已按下未抬起的配对。 */
    private var hasDown: Boolean = false

    /** 最近一次按下时刻（nowMs 入参，不读系统钟）。 */
    private var downTimeMs: Long = 0L

    /** 是否完成过至少一次配对判定。 */
    private var resolvedOnce: Boolean = false

    /** 事件入口：先累计事件总数，再按封闭集合分发到按下 / 抬起 / 配置 / 复位。
     * 为什么单设入口：壳层只发事件不直改配对状态与阈值，保证按下抬起成对计数口径一致。 */
    fun dispatch(event: TapEvent): TapState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TapEvent.Down -> onDown(event.x, event.y, event.nowMs)
            is TapEvent.Up -> onUp(event.x, event.y, event.nowMs)
            is TapEvent.Configure -> onConfigure(event.longPressMs, event.slopPx)
            TapEvent.Reset -> onReset()
        }
    }

    /** 配置判定阈值；负值落非法态，不覆盖既有阈值。 */
    fun configure(longPressMs: Long, slopPx: Float): TapState {
        if (longPressMs < 0L || slopPx < 0.0F) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = TapMark.INVALID
            lastHint = "negative-threshold"
            stage = TapStage.Failed
            reason = "threshold is negative"
            return state
        }
        this.longPressMs = longPressMs
        this.slopPx = slopPx
        lastMark = TapMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onDown(x: Int, y: Int, nowMs: Long): TapState {
        if (nowMs < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = TapMark.INVALID
            lastHint = "negative-down-time"
            stage = TapStage.Failed
            reason = "down time is negative"
            return state
        }
        hasDown = true
        downTimeMs = nowMs
        state = state.copy(downX = x, downY = y, upX = x, upY = y, pending = true)
        lastMark = TapMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onUp(x: Int, y: Int, nowMs: Long): TapState {
        if (!hasDown) {
            // 乱序：抬起没有配对按下，拒收且不改判定快照。
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = TapMark.REJECTED
            lastHint = "up-without-down"
            return state
        }
        if (nowMs < downTimeMs) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = TapMark.INVALID
            lastHint = "negative-duration"
            stage = TapStage.Failed
            reason = "up time before down time"
            return state
        }
        val durationMs = nowMs - downTimeMs
        val dx = (x - state.downX).toFloat()
        val dy = (y - state.downY).toFloat()
        val displacement = Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat()
        hasDown = false
        state = state.copy(
            durationMs = durationMs,
            displacementPx = displacement,
            upX = x,
            upY = y,
            pending = false,
        )
        when {
            displacement > slopPx -> {
                // 判据③：位移越容差即抖动丢弃，时长不参与判定。
                state = state.copy(decision = TapDecision.JITTER_IGNORED)
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = TapMark.JITTER
                lastHint = "jitter-out-of-slop"
            }
            durationMs >= longPressMs -> {
                // 判据②：容差内且时长达标，判长按。
                state = state.copy(decision = TapDecision.LONG_PRESS)
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = TapMark.LONG_PRESS
                lastHint = ""
            }
            else -> {
                // 判据①：容差内且时长不足，判点击。
                state = state.copy(decision = TapDecision.TAP)
                lastMark = TapMark.TAP
                lastHint = ""
            }
        }
        resolvedOnce = true
        refreshStage()
        return state
    }

    private fun onConfigure(longPressMs: Long, slopPx: Float): TapState =
        configure(longPressMs, slopPx)

    private fun onReset(): TapState {
        state = TapState(
            decision = TapDecision.TAP,
            durationMs = 0L,
            displacementPx = 0.0F,
            downX = 0,
            downY = 0,
            upX = 0,
            upY = 0,
            pending = false,
        )
        hasDown = false
        resolvedOnce = false
        longPressMs = 400L
        slopPx = 8.0F
        stage = TapStage.Empty
        reason = ""
        lastMark = TapMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == TapStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> TapStage.Degraded
            !resolvedOnce -> TapStage.Empty
            else -> TapStage.Ready
        }
    }
}
