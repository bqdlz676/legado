package io.legado.app.core.host.gestureswipe

import io.legado.app.core.host.gestureswipe.SwipeDirection
import io.legado.app.core.host.gestureswipe.SwipeEvent
import io.legado.app.core.host.gestureswipe.SwipeMark
import io.legado.app.core.host.gestureswipe.SwipeStage
import io.legado.app.core.host.gestureswipe.SwipeState
import kotlin.math.sqrt

/**
 * 滑动方向与速度判定迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 横轴位移 ≥ 纵轴位移：左右向；否则上下向；首末重合记 NONE；
 * - 速度 = 首末距离 / 时长，恒非负；
 * - 有效翻页 = 距离达阈值且速度达阈值；
 * - 轨迹点不足两次 / 时长非正 / 负阈值：落对应拒收或非法态，不抛异常；
 * - 四态 Ready / Degraded(有无效轨迹) / Empty(无样本) / Failed(非法入参)。
 */
class GestureswipeHost {

    /** 当前轨迹分析快照（不可变，外部只读）。 */
    var state: SwipeState = SwipeState(
        direction = SwipeDirection.NONE,
        distancePx = 0.0F,
        velocityPxPerMs = 0.0F,
        effective = false,
        pointCount = 0,
        durationMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SwipeStage = SwipeStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SwipeMark = SwipeMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GestureswipeStats = GestureswipeStats.Empty
        private set

    /** 最小有效位移（px），默认 30。 */
    private var minDistancePx: Float = DEFAULT_MIN_DISTANCE_PX

    /** 最小有效速度（px / ms），默认 0.2。 */
    private var minVelocityPxPerMs: Float = DEFAULT_MIN_VELOCITY_PX

    /** 累积采样点（首末两点参与分析）。 */
    private val points: MutableList<SwipePoint> = mutableListOf()

    /** 是否完成过至少一次成功分析。 */
    private var analyzedOnce: Boolean = false

    /** 事件入口：先累计事件总数，再按封闭集合分发到采样 / 配置 / 分析 / 复位。
     * 为什么单设入口：壳层只发事件不直改采样点列表与阈值，保证各类动作共用同一计数口径。 */
    fun dispatch(event: SwipeEvent): SwipeState {
        return when (event) {
            is SwipeEvent.AddPoint -> onAddPoint(event.x, event.y, event.nowMs)
            is SwipeEvent.Configure -> onConfigure(event.minDistancePx, event.minVelocityPxPerMs)
            SwipeEvent.Analyze -> analyze()
            SwipeEvent.Reset -> onReset()
        }
    }

    /** 追加采样点；负时刻落非法态。 */
    fun addPoint(x: Int, y: Int, nowMs: Long): SwipeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (nowMs < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = SwipeMark.INVALID
            lastHint = "negative-point-time"
            stage = SwipeStage.Failed
            reason = "point time is negative"
            return state
        }
        points.add(SwipePoint(x = x, y = y, timeMs = nowMs))
        lastMark = SwipeMark.PLAIN
        lastHint = ""
        return state
    }

    /** 配置判定阈值；负值落非法态，不覆盖既有阈值。 */
    fun configure(minDistancePx: Float, minVelocityPxPerMs: Float): SwipeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (minDistancePx < 0.0F || minVelocityPxPerMs < 0.0F) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = SwipeMark.INVALID
            lastHint = "negative-threshold"
            stage = SwipeStage.Failed
            reason = "threshold is negative"
            return state
        }
        this.minDistancePx = minDistancePx
        this.minVelocityPxPerMs = minVelocityPxPerMs
        lastMark = SwipeMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    /** 用首末两点完成方向 / 速度 / 有效性分析。 */
    fun analyze(): SwipeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (points.size < 2) {
            // 轨迹点不足两次，拒收且不改分析快照。
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = SwipeMark.REJECTED
            lastHint = "fewer-than-two-points"
            return state
        }
        val first = points.first()
        val last = points.last()
        val durationMs = last.timeMs - first.timeMs
        if (durationMs <= 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = SwipeMark.INVALID
            lastHint = "duration-non-positive"
            stage = SwipeStage.Failed
            reason = "duration is non-positive"
            return state
        }
        val dx = (last.x - first.x).toFloat()
        val dy = (last.y - first.y).toFloat()
        val distance = Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat()
        val velocity = if (distance <= 0.0F) 0.0F else distance / durationMs.toFloat()
        val direction = resolveDirection(dx, dy)
        val reachDistance = distance >= minDistancePx
        val reachVelocity = velocity >= minVelocityPxPerMs
        val effective = reachDistance && reachVelocity
        state = SwipeState(
            direction = direction,
            distancePx = distance,
            velocityPxPerMs = velocity,
            effective = effective,
            pointCount = points.size,
            durationMs = durationMs,
        )
        when {
            effective -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = SwipeMark.SWIPE
                lastHint = ""
            }
            !reachDistance -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = SwipeMark.SHORT
                lastHint = "distance-below-min"
            }
            else -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = SwipeMark.SLOW
                lastHint = "velocity-below-min"
            }
        }
        analyzedOnce = true
        refreshStage()
        return state
    }

    private fun onAddPoint(x: Int, y: Int, nowMs: Long): SwipeState = addPoint(x, y, nowMs)

    private fun onConfigure(minDistancePx: Float, minVelocityPxPerMs: Float): SwipeState =
        configure(minDistancePx, minVelocityPxPerMs)

    private fun resolveDirection(dx: Float, dy: Float): SwipeDirection = when {
        dx == 0.0F && dy == 0.0F -> SwipeDirection.NONE
        Math.abs(dx) >= Math.abs(dy) -> if (dx > 0.0F) SwipeDirection.RIGHT else SwipeDirection.LEFT
        else -> if (dy > 0.0F) SwipeDirection.DOWN else SwipeDirection.UP
    }

    private fun onReset(): SwipeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        state = SwipeState(
            direction = SwipeDirection.NONE,
            distancePx = 0.0F,
            velocityPxPerMs = 0.0F,
            effective = false,
            pointCount = 0,
            durationMs = 0L,
        )
        points.clear()
        analyzedOnce = false
        minDistancePx = DEFAULT_MIN_DISTANCE_PX
        minVelocityPxPerMs = DEFAULT_MIN_VELOCITY_PX
        stage = SwipeStage.Empty
        reason = ""
        lastMark = SwipeMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == SwipeStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> SwipeStage.Degraded
            !analyzedOnce -> SwipeStage.Empty
            else -> SwipeStage.Ready
        }
    }

    /** 内部采样点：坐标 Int，时刻 nowMs 入参。 */
    private data class SwipePoint(val x: Int, val y: Int, val timeMs: Long)

    private companion object {
        /** 默认最小有效位移（px）；字段初值与复位回退共用同一口径。 */
        const val DEFAULT_MIN_DISTANCE_PX: Float = 30.0F

        /** 默认最小有效速度（px / ms）；字段初值与复位回退共用同一口径。 */
        const val DEFAULT_MIN_VELOCITY_PX: Float = 0.2F
    }
}
