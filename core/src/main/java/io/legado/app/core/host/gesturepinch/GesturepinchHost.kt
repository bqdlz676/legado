package io.legado.app.core.host.gesturepinch

import io.legado.app.core.host.gesturepinch.PinchEvent
import io.legado.app.core.host.gesturepinch.PinchMark
import io.legado.app.core.host.gesturepinch.PinchStage
import io.legado.app.core.host.gesturepinch.PinchState

/**
 * 双指缩放倍率迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 原始倍率 = 当前距离 / 前次距离，输出倍率夹紧到上下限；
 * - 当前距离为零记重叠，倍率落到下限；
 * - 前次距离为零且当前距离非零：倍率无定义，落非法态；
 * - 负距离 / 非法上下限：落非法态，不抛异常；
 * - 四态 Ready / Degraded(有夹紧) / Empty(无样本) / Failed(非法入参)。
 */
class GesturepinchHost {

    /** 当前测量快照（不可变，外部只读）。 */
    var state: PinchState = PinchState(
        scale = 1.0F,
        rawScale = 1.0F,
        overlap = false,
        clamped = false,
        minScale = 0.5F,
        maxScale = 2.0F,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PinchStage = PinchStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PinchMark = PinchMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GesturepinchStats = GesturepinchStats.Empty
        private set

    /** 倍率下限，默认 0.5。 */
    private var minScale: Float = 0.5F

    /** 倍率上限，默认 2.0。 */
    private var maxScale: Float = 2.0F

    /** 是否完成过至少一次成功测量。 */
    private var measuredOnce: Boolean = false

    /** 事件入口：测量 / 配置事件在各自入口累计事件总数，复位不计；壳层只发事件不直改内部距离与上下限。 */
    fun dispatch(event: PinchEvent): PinchState {
        return when (event) {
            is PinchEvent.Measure -> onMeasure(event.prevDistance, event.currentDistance)
            is PinchEvent.Configure -> onConfigure(event.minScale, event.maxScale)
            PinchEvent.Reset -> onReset()
        }
    }

    /** 一次前后距离测量：算原始倍率并夹紧上下限。 */
    fun measure(prevDistance: Float, currentDistance: Float): PinchState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (!prevDistance.isFinite() || !currentDistance.isFinite() ||
            prevDistance < 0.0F || currentDistance < 0.0F
        ) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = PinchMark.INVALID
            lastHint = "invalid-distance"
            stage = PinchStage.Failed
            reason = "distance is non-finite or negative"
            return state
        }
        if (prevDistance == 0.0F && currentDistance > 0.0F) {
            // 零除无定义：前次重合而当前分开，倍率不可推导。
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = PinchMark.INVALID
            lastHint = "zero-prev-distance"
            stage = PinchStage.Failed
            reason = "prev distance is zero"
            return state
        }
        val rawScale = if (prevDistance == 0.0F) 1.0F else currentDistance / prevDistance
        val overlap = currentDistance <= 0.0F
        val clamped = rawScale < minScale || rawScale > maxScale
        val scale = rawScale.coerceIn(minScale, maxScale)
        state = PinchState(
            scale = scale,
            rawScale = rawScale,
            overlap = overlap,
            clamped = clamped,
            minScale = minScale,
            maxScale = maxScale,
        )
        when {
            clamped -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = PinchMark.CLAMPED
                lastHint = "scale-clamped"
            }
            scale > 1.0F -> lastMark = PinchMark.ZOOM_IN
            scale < 1.0F -> lastMark = PinchMark.ZOOM_OUT
            else -> lastMark = PinchMark.STEADY
        }
        stats = stats.copy(finishedCount = stats.finishedCount + 1)
        measuredOnce = true
        refreshStage()
        return state
    }

    /** 配置倍率上下限；下限非正或下限大于上限落非法态。 */
    fun configure(minScale: Float, maxScale: Float): PinchState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (!minScale.isFinite() || !maxScale.isFinite() ||
            minScale <= 0.0F || maxScale < minScale
        ) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = PinchMark.INVALID
            lastHint = "invalid-scale-range"
            stage = PinchStage.Failed
            reason = "scale range is invalid"
            return state
        }
        this.minScale = minScale
        this.maxScale = maxScale
        lastMark = PinchMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onMeasure(prevDistance: Float, currentDistance: Float): PinchState =
        measure(prevDistance, currentDistance)

    private fun onConfigure(minScale: Float, maxScale: Float): PinchState =
        configure(minScale, maxScale)

    private fun onReset(): PinchState {
        state = PinchState(
            scale = 1.0F,
            rawScale = 1.0F,
            overlap = false,
            clamped = false,
            minScale = 0.5F,
            maxScale = 2.0F,
        )
        measuredOnce = false
        minScale = 0.5F
        maxScale = 2.0F
        stage = PinchStage.Empty
        reason = ""
        lastMark = PinchMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == PinchStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> PinchStage.Degraded
            !measuredOnce -> PinchStage.Empty
            else -> PinchStage.Ready
        }
    }
}
