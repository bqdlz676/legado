package io.legado.app.core.host.ringarc

import io.legado.app.core.host.ringarc.ArcPoint
import io.legado.app.core.host.ringarc.ArcState
import io.legado.app.core.host.ringarc.RingarcEvent
import io.legado.app.core.host.ringarc.RingarcMark
import io.legado.app.core.host.ringarc.RingarcStage
import io.legado.app.core.host.ringarc.RingarcStats
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 圆弧端点状态机迁移器（纯 JVM，可单测；不读系统钟、不持平台类型）。
 *
 * 迁移要点：
 * - 进度千分比夹紧到 [0, 1000]；扫过角度 = 进度/1000 × 360，钳在 [0, 360]；
 * - 起点固定在环顶 -90°；角位归一化到 [0, 359]；
 * - 端点坐标走定点三角表（Q=10000），半径 × 表值四舍五入回整数像素；
 * - 半径非正落 Empty；进度越界夹紧后落 Degraded；数据源报错落 Failed。
 */
class RingarcHost {

    /** 当前圆弧快照（不可变，外部只读）。 */
    var state: ArcState = emptyState()
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: RingarcStage = RingarcStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RingarcMark = RingarcMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RingarcStats = RingarcStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RingarcEvent): ArcState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RingarcEvent.SetSpec -> onSetSpec(
                progressMilli = event.progressMilli,
                radius = event.radius,
                centerX = event.centerX,
                centerY = event.centerY,
            )
            RingarcEvent.Reset -> onReset()
            is RingarcEvent.DataMissing -> onDataMissing(event.reason)
        }
    }

    private fun onSetSpec(progressMilli: Int, radius: Int, centerX: Int, centerY: Int): ArcState {
        if (radius <= 0) {
            lastMark = RingarcMark.EMPTY_RADIUS
            reason = "radius non-positive"
            stage = RingarcStage.Empty
            stats = stats.copy(emptyRadiusCount = stats.emptyRadiusCount + 1)
            return state
        }
        var clamped = false
        var progress = progressMilli
        if (progress < 0) {
            progress = 0
            clamped = true
        }
        if (progress > MILLI_FULL) {
            progress = MILLI_FULL
            clamped = true
        }
        val sweep = (progress * DEG_FULL / MILLI_FULL).coerceAtMost(DEG_FULL)
        val full = progress >= MILLI_FULL
        val start = pointAt(START_DEG, radius, centerX, centerY)
        val end = pointAt(START_DEG + sweep, radius, centerX, centerY)
        state = ArcState(start = start, end = end, sweepDegrees = sweep, fullCircle = full)
        reason = ""
        stage = if (clamped) RingarcStage.Degraded else RingarcStage.Ready
        lastMark = if (clamped) RingarcMark.CLAMPED else RingarcMark.PLAIN
        stats = stats.copy(
            successCount = stats.successCount + 1,
            clampedCount = if (clamped) stats.clampedCount + 1 else stats.clampedCount,
            fullCircleCount = if (full) stats.fullCircleCount + 1 else stats.fullCircleCount,
        )
        return state
    }

    private fun onReset(): ArcState {
        state = emptyState()
        stage = RingarcStage.Empty
        reason = ""
        lastMark = RingarcMark.PLAIN
        return state
    }

    private fun onDataMissing(reason: String): ArcState {
        this.reason = reason
        stage = RingarcStage.Failed
        lastMark = RingarcMark.INVALID
        return state
    }

    /** 角位归一化后查定点三角表，坐标四舍五入回整数像素。 */
    private fun pointAt(angleDeg: Int, radius: Int, cx: Int, cy: Int): ArcPoint {
        val a = ((angleDeg % DEG_FULL) + DEG_FULL) % DEG_FULL
        val cosFixed = cosTable[a]
        val sinFixed = sinTable[a]
        val x = cx + mulFixed(radius, cosFixed)
        val y = cy + mulFixed(radius, sinFixed)
        return ArcPoint(angleDeg = a, x = x, y = y)
    }

    private fun mulFixed(radius: Int, fixed: Int): Int = (radius * fixed + Q / 2) / Q

    companion object {
        /** 进度满值（千分比）。 */
        const val MILLI_FULL: Int = 1000

        /** 整圆角度。 */
        const val DEG_FULL: Int = 360

        /** 起点方位：环顶（数学坐标 -90°）。 */
        const val START_DEG: Int = -90

        /** 定点缩放：三角表值 = 真值 × 10000。 */
        private const val Q: Int = 10000

        private val sinTable: IntArray = IntArray(DEG_FULL) { a ->
            (sin(a * PI / 180.0) * Q).roundToInt()
        }

        private val cosTable: IntArray = IntArray(DEG_FULL) { a ->
            (cos(a * PI / 180.0) * Q).roundToInt()
        }

        private fun emptyState(): ArcState = ArcState(
            start = ArcPoint(angleDeg = 270, x = 0, y = 0),
            end = ArcPoint(angleDeg = 270, x = 0, y = 0),
            sweepDegrees = 0,
            fullCircle = false,
        )
    }
}
