package io.legado.app.core.host.gestureedge2

import io.legado.app.core.host.gestureedge2.Edge2Event
import io.legado.app.core.host.gestureedge2.Edge2Mark
import io.legado.app.core.host.gestureedge2.Edge2Side
import io.legado.app.core.host.gestureedge2.Edge2Stage
import io.legado.app.core.host.gestureedge2.Edge2State
import kotlin.math.max

/**
 * 边缘手势判定宿主（纯 JVM，可单测）。
 *
 * - 起点到四边内距取最近边；内距 ≤ 阈值记命中；
 * - 拖拽比例沿边法线向内折算：位移 / 版面边长 * 1000，整数截断并钳到 0–1000；
 * - 画布非正 / 起点越界 / 阈值为负：Failed；画布内但未命中：Degraded；无样本：Empty。
 */
class Gestureedge2Host(
    private var edgeThresholdPx: Int = 24,
) {

    /** 当前边缘判定快照（不可变，外部只读）。 */
    var state: Edge2State = Edge2State(
        side = Edge2Side.NONE,
        hit = false,
        insetPx = 0,
        dragRatio = 0,
        reason = "",
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Edge2Stage = Edge2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Edge2Mark = Edge2Mark.NEAR_MISS
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Gestureedge2Stats = Gestureedge2Stats.Empty
        private set

    /** 替换边缘阈值；负值拒收，保持原阈值不变。 */
    fun configure(edgeThresholdPx: Int) {
        if (edgeThresholdPx >= 0) {
            this.edgeThresholdPx = edgeThresholdPx
        }
    }

    /** 状态机入口：只收 [Edge2Event]，不落平台类型。 */
    fun handle(event: Edge2Event) {
        when (event) {
            is Edge2Event.Observe -> onObserve(event)
            Edge2Event.Reset -> onReset()
        }
    }

    private fun onReset() {
        state = Edge2State(Edge2Side.NONE, false, 0, 0, "")
        stage = Edge2Stage.Empty
        reason = ""
        lastMark = Edge2Mark.NEAR_MISS
    }

    private fun onObserve(e: Edge2Event.Observe) {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (e.canvasW <= 0 || e.canvasH <= 0) {
            reject("canvas non-positive: ${e.canvasW}x${e.canvasH}")
            return
        }
        if (edgeThresholdPx < 0) {
            reject("threshold negative")
            return
        }
        if (e.startX < 0 || e.startX >= e.canvasW || e.startY < 0 || e.startY >= e.canvasH) {
            reject("start out of canvas")
            return
        }
        val left = e.startX
        val right = e.canvasW - 1 - e.startX
        val top = e.startY
        val bottom = e.canvasH - 1 - e.startY
        var side = Edge2Side.LEFT
        var inset = left
        if (right < inset) {
            side = Edge2Side.RIGHT
            inset = right
        }
        if (top < inset) {
            side = Edge2Side.TOP
            inset = top
        }
        if (bottom < inset) {
            side = Edge2Side.BOTTOM
            inset = bottom
        }
        val hit = inset <= edgeThresholdPx
        val inward = when (side) {
            Edge2Side.LEFT -> e.endX - e.startX
            Edge2Side.RIGHT -> e.startX - e.endX
            Edge2Side.TOP -> e.endY - e.startY
            Edge2Side.BOTTOM -> e.startY - e.endY
            Edge2Side.NONE -> 0
        }
        val extent = if (side == Edge2Side.LEFT || side == Edge2Side.RIGHT) e.canvasW else e.canvasH
        val drag = max(inward, 0)
        val raw = if (extent > 0) ((drag.toLong() * 1000L) / extent.toLong()).toInt() else 0
        val ratio = raw.coerceIn(0, 1000)
        state = Edge2State(
            side = side,
            hit = hit,
            insetPx = inset,
            dragRatio = ratio,
            reason = "",
        )
        reason = ""
        lastMark = if (hit) Edge2Mark.PLAIN else Edge2Mark.NEAR_MISS
        stats = if (hit) {
            stats.copy(finishedCount = stats.finishedCount + 1)
        } else {
            stats.copy(clampedCount = stats.clampedCount + 1)
        }
        stage = if (hit) Edge2Stage.Ready else Edge2Stage.Degraded
    }

    private fun reject(msg: String) {
        state = Edge2State(Edge2Side.NONE, false, 0, 0, msg)
        stage = Edge2Stage.Failed
        reason = msg
        lastMark = Edge2Mark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
