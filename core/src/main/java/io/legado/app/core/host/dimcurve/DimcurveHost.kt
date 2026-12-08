package io.legado.app.core.host.dimcurve

import io.legado.app.core.host.dimcurve.CurveShape
import io.legado.app.core.host.dimcurve.CurveState
import io.legado.app.core.host.dimcurve.DimcurveEvent
import io.legado.app.core.host.dimcurve.DimcurveMark
import io.legado.app.core.host.dimcurve.DimcurveStage
import io.legado.app.core.host.dimcurve.DimcurveStats

/**
 * 亮度曲线状态机迁移器（纯 JVM，可单测，不碰 WindowManager）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 0–100 滑块经感知曲线换算实际不透明度：LINEAR 直通 t、QUADRATIC 取 t²、CUBIC 取 t³；
 *   对比度保底值随滑块上抬，最低钉在 [MIN_FLOOR]。
 * - ② 滑块越界钳到 [0, 100]、保底偏置越界钳到 [0, 0.30]，越界计 `clamped`。
 * - ③ 低滑区间（≤ [FLOOR_HOLD_SLIDER]）对比度保底锁定在 MIN_FLOOR，计 `floorHold`。
 * - ④ 曲线形状可切换，切形计 `shaped`，档位与偏置保持不变。
 * - ⑤ 保底偏置非有限浮点（NaN / Inf）进 Failed，不产生 NaN 状态。
 * - ⑥ 四态 Ready / Degraded（钳制或保底锁定）/ Empty（未设滑块）/ Failed（携带 reason）。
 *
 * Host 不取系统时钟；时间类入参一律由壳层以 Long 下发。
 */
class DimcurveHost {

    private companion object {
        const val MIN_SLIDER = 0
        const val MAX_SLIDER = 100
        const val MIN_FLOOR = 0.50f
        const val MAX_FLOOR = 1.00f
        const val MIN_BIAS = 0f
        const val MAX_BIAS = 0.30f

        /** 保底锁定阈值：滑块 ≤ 此值时对比度钉在 MIN_FLOOR（判据③）。 */
        const val FLOOR_HOLD_SLIDER = 10
    }

    /** 当前曲线输出快照（不可变，外部只读）。 */
    var state: CurveState = CurveState(
        slider = MIN_SLIDER,
        shape = CurveShape.LINEAR,
        opacity = 0f,
        contrastFloor = MIN_FLOOR,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；视觉层按枚举分流，Failed 一旦落定不被常规事件覆盖。 */
    var stage: DimcurveStage = DimcurveStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null；原因只读透出供界面提示，不再参与判定。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记；逐分支可观测，测试按标记判定走了哪条迁移路径。 */
    var lastMark: DimcurveMark = DimcurveMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DimcurveStats = DimcurveStats.Empty
        private set

    private var slider: Int = MIN_SLIDER
    private var shape: CurveShape = CurveShape.LINEAR
    private var bias: Float = 0f
    private var everSet: Boolean = false
    private var degraded: Boolean = false
    private var lastClamped: Boolean = false
    private var shaped: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: DimcurveEvent): CurveState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DimcurveEvent.SetSlider -> onSetSlider(event.value)
            is DimcurveEvent.SetShape -> onSetShape(event.shape)
            is DimcurveEvent.SetFloorBias -> onSetFloorBias(event.bias)
            is DimcurveEvent.Reset -> onReset()
        }
    }

    private fun onSetSlider(raw: Int): CurveState {
        if (stage == DimcurveStage.Failed) {
            reject()
            return state
        }
        val value = raw.coerceIn(MIN_SLIDER, MAX_SLIDER)
        lastClamped = value != raw
        if (lastClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        slider = value
        everSet = true
        shaped = false
        apply()
        return state
    }

    private fun onSetShape(target: CurveShape): CurveState {
        if (stage == DimcurveStage.Failed) {
            reject()
            return state
        }
        shape = target
        everSet = true
        shaped = true
        lastClamped = false
        stats = stats.copy(shapeChangeCount = stats.shapeChangeCount + 1)
        apply()
        return state
    }

    private fun onSetFloorBias(raw: Float): CurveState {
        if (stage == DimcurveStage.Failed) {
            reject()
            return state
        }
        if (!raw.isFinite()) {
            fail("保底偏置含非有限浮点值：$raw")
            return state
        }
        val b = raw.coerceIn(MIN_BIAS, MAX_BIAS)
        lastClamped = b != raw
        if (lastClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        bias = b
        everSet = true
        shaped = false
        apply()
        return state
    }

    private fun onReset(): CurveState {
        slider = MIN_SLIDER
        shape = CurveShape.LINEAR
        bias = 0f
        everSet = false
        degraded = false
        lastClamped = false
        shaped = false
        reason = null
        lastMark = DimcurveMark.PLAIN
        state = CurveState(
            slider = MIN_SLIDER,
            shape = CurveShape.LINEAR,
            opacity = 0f,
            contrastFloor = MIN_FLOOR,
        )
        stage = DimcurveStage.Empty
        return state
    }

    /** 按当前滑块 / 形状 / 偏置重算快照，保底锁定优先于钳制与切形标记。 */
    private fun apply() {
        val t = slider / 100f
        val opacity = when (shape) {
            CurveShape.LINEAR -> t
            CurveShape.QUADRATIC -> t * t
            CurveShape.CUBIC -> t * t * t
        }
        val floorHold = slider <= FLOOR_HOLD_SLIDER
        val floor = if (floorHold) {
            MIN_FLOOR
        } else {
            (MIN_FLOOR + bias * 0.50f + 0.50f * t).coerceIn(MIN_FLOOR, MAX_FLOOR)
        }
        if (floorHold) {
            degraded = true
            stats = stats.copy(floorHoldCount = stats.floorHoldCount + 1)
        }
        state = CurveState(
            slider = slider,
            shape = shape,
            opacity = opacity,
            contrastFloor = floor,
        )
        lastMark = when {
            floorHold -> DimcurveMark.FLOORHOLD
            lastClamped -> DimcurveMark.CLAMPED
            shaped -> DimcurveMark.SHAPED
            else -> DimcurveMark.PLAIN
        }
        shaped = false
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    private fun refreshStage() {
        stage = when {
            stage == DimcurveStage.Failed -> DimcurveStage.Failed
            !everSet -> DimcurveStage.Empty
            degraded -> DimcurveStage.Degraded
            else -> DimcurveStage.Ready
        }
    }

    private fun reject() {
        lastMark = DimcurveMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = DimcurveStage.Failed
        lastMark = DimcurveMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
