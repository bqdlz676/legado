package io.legado.app.core.host.gestureswipe2

import io.legado.app.core.host.gestureswipe2.Swipe2Direction
import io.legado.app.core.host.gestureswipe2.Swipe2Event
import io.legado.app.core.host.gestureswipe2.Swipe2Mark
import io.legado.app.core.host.gestureswipe2.Swipe2Stage
import io.legado.app.core.host.gestureswipe2.Swipe2State
import kotlin.math.max

/**
 * 翻页滑动判定宿主（纯 JVM，可单测）。
 *
 * - 横轴 |dx| ≥ 纵轴 |dy|：左右向；否则上下向；首末重合记 NONE；
 * - 速度 px/s = 位移 * 1000 / 时长，时长先判零再除，Int×Long 显式转 Long；
 * - 有效翻页 = 位移达阈值且速度达阈值；
 * - 时长非正 / 阈值为负：Failed；样本有效但未达阈值：Degraded；无样本：Empty。
 */
class Gestureswipe2Host(
    private var minDistancePx: Int = 30,
    private var minVelocityPxPerSec: Int = 300,
) {

    /** 当前轨迹分析快照（不可变，外部只读）。 */
    var state: Swipe2State = Swipe2State(
        direction = Swipe2Direction.NONE,
        dx = 0,
        dy = 0,
        displacementPx = 0,
        velocityPxPerSec = 0,
        effective = false,
        reason = "",
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Swipe2Stage = Swipe2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Swipe2Mark = Swipe2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Gestureswipe2Stats = Gestureswipe2Stats.Empty
        private set

    /** 替换判定阈值；负值整组拒收，保持原阈值不变。 */
    fun configure(minDistancePx: Int, minVelocityPxPerSec: Int) {
        if (minDistancePx >= 0 && minVelocityPxPerSec >= 0) {
            this.minDistancePx = minDistancePx
            this.minVelocityPxPerSec = minVelocityPxPerSec
        }
    }

    /** 状态机入口：只收 [Swipe2Event]，不落平台类型。 */
    fun handle(event: Swipe2Event) {
        when (event) {
            is Swipe2Event.Track -> onTrack(event)
            Swipe2Event.Reset -> onReset()
        }
    }

    private fun onReset() {
        state = Swipe2State(
            direction = Swipe2Direction.NONE,
            dx = 0,
            dy = 0,
            displacementPx = 0,
            velocityPxPerSec = 0,
            effective = false,
            reason = "",
        )
        stage = Swipe2Stage.Empty
        reason = ""
        lastMark = Swipe2Mark.PLAIN
    }

    private fun onTrack(e: Swipe2Event.Track) {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        val durationMs = e.endMs - e.startMs
        if (durationMs <= 0) {
            reject("duration non-positive: $durationMs")
            return
        }
        if (minDistancePx < 0 || minVelocityPxPerSec < 0) {
            reject("threshold negative")
            return
        }
        val dx = e.endX - e.startX
        val dy = e.endY - e.startY
        val absDx = absOf(dx)
        val absDy = absOf(dy)
        val displacement = max(absDx, absDy)
        val direction = when {
            displacement == 0 -> Swipe2Direction.NONE
            absDx >= absDy -> if (dx < 0) Swipe2Direction.LEFT else Swipe2Direction.RIGHT
            else -> if (dy < 0) Swipe2Direction.UP else Swipe2Direction.DOWN
        }
        val velocity = ((displacement.toLong() * 1000L) / durationMs).toInt()
        val distanceOk = displacement >= minDistancePx
        val velocityOk = velocity >= minVelocityPxPerSec
        val effective = distanceOk && velocityOk
        val mark = when {
            !distanceOk -> Swipe2Mark.SHORT_DISPLACEMENT
            !velocityOk -> Swipe2Mark.SLOW_VELOCITY
            else -> Swipe2Mark.PLAIN
        }
        state = Swipe2State(
            direction = direction,
            dx = dx,
            dy = dy,
            displacementPx = displacement,
            velocityPxPerSec = velocity,
            effective = effective,
            reason = "",
        )
        lastMark = mark
        reason = ""
        stats = when {
            effective -> stats.copy(finishedCount = stats.finishedCount + 1)
            displacement == 0 -> stats.copy(rejectedCount = stats.rejectedCount + 1)
            else -> stats.copy(clampedCount = stats.clampedCount + 1)
        }
        stage = if (effective) Swipe2Stage.Ready else Swipe2Stage.Degraded
    }

    private fun reject(msg: String) {
        state = Swipe2State(
            direction = Swipe2Direction.NONE,
            dx = 0,
            dy = 0,
            displacementPx = 0,
            velocityPxPerSec = 0,
            effective = false,
            reason = msg,
        )
        stage = Swipe2Stage.Failed
        reason = msg
        lastMark = Swipe2Mark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun absOf(v: Int): Int = if (v < 0) -v else v
}
