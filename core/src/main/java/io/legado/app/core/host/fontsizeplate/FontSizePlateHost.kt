package io.legado.app.core.host.fontsizeplate

import io.legado.app.core.host.fontsizeplate.FontPlate
import io.legado.app.core.host.fontsizeplate.FontSizePlateStats
import io.legado.app.core.host.fontsizeplate.PlateEvent
import io.legado.app.core.host.fontsizeplate.PlateMark
import io.legado.app.core.host.fontsizeplate.PlateStage
import io.legado.app.core.host.fontsizeplate.PlateState

/**
 * 字号面板状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：字号恒钳到 [minSize, maxSize]，越界计 clamped；
 * - 判据②：五档预设 12/14/16/18/20sp 按 min/max 缩放；SetPreset 越界计 invalid 不改；
 * - 判据③：Nudge 步长 0.5sp，钳后无变化不计接受事件；
 * - 判据④：SetSize 后 dirty=true，Commit 清 dirty；
 * - 判据⑤：行距钳到 [1.0, 2.5]，越界同样计 clamped；
 * - 判据⑥：Ready / Degraded(有钳制) / Empty(未提交且非预设) / Failed。
 */
class FontSizePlateHost {

    /** 五档预设原始字号（sp），按下标线性缩放到 [minSize, maxSize]。 */
    private val presetRawSp: FloatArray = floatArrayOf(12f, 14f, 16f, 18f, 20f)

    /** Nudge 单步步长（sp）。 */
    private val nudgeStepSp: Float = 0.5f

    /** 行距下限。 */
    private val lineMin: Float = 1.0f

    /** 行距上限。 */
    private val lineMax: Float = 2.5f

    private fun initialPlate(): FontPlate =
        FontPlate(sizeSp = 16f, lineSpacing = 1.5f, minSize = 12f, maxSize = 20f)

    /** 当前面板快照（不可变，外部只读）。 */
    var state: PlateState = PlateState(plate = initialPlate(), presetIndex = 2, dirty = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PlateStage = PlateStage.Ready
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PlateMark = PlateMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FontSizePlateStats = FontSizePlateStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；预设、微调、直设与提交在此收口，避免旁路直接改态。 */
    fun dispatch(event: PlateEvent): PlateState {
        if (event !is PlateEvent.Reset) {
            stats = stats.copy(eventTotal = stats.eventTotal + 1)
        }
        return when (event) {
            is PlateEvent.SetPreset -> onSetPreset(event.index)
            is PlateEvent.Nudge -> onNudge(event.delta)
            is PlateEvent.SetSize -> onSetSize(event.valueSp)
            is PlateEvent.SetLineSpacing -> onSetLineSpacing(event.value)
            PlateEvent.Commit -> onCommit()
            PlateEvent.Reset -> onReset()
        }
    }

    /** 判据②：合法预设落位；越界下标计 invalid 且不改状态。 */
    private fun onSetPreset(index: Int): PlateState {
        if (index < 0 || index >= presetRawSp.size) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = PlateMark.INVALID
            lastHint = "preset-out-of-range"
            refreshStage()
            return state
        }
        val scaled = presetValue(index)
        state = state.copy(
            plate = state.plate.copy(sizeSp = scaled),
            presetIndex = index,
            dirty = false,
        )
        stats = stats.copy(presetCount = stats.presetCount + 1)
        lastMark = PlateMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    /** 判据③：步长 0.5sp 微调；钳后无变化拒收，不落 dirty。 */
    private fun onNudge(delta: Float): PlateState {
        if (!delta.isFinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = PlateStage.Failed
            reason = "nudge delta is not finite"
            lastMark = PlateMark.INVALID
            lastHint = "nan-nudge"
            return state
        }
        val candidate = state.plate.sizeSp + delta * nudgeStepSp
        val clamped = candidate.coerceIn(state.plate.minSize, state.plate.maxSize)
        if (clamped == state.plate.sizeSp) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = PlateMark.REJECTED
            lastHint = "nudge-no-change"
            refreshStage()
            return state
        }
        val outOfBounds = clamped != candidate
        state = state.copy(
            plate = state.plate.copy(sizeSp = clamped),
            presetIndex = -1,
            dirty = true,
        )
        if (outOfBounds) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = PlateMark.CLAMPED
            lastHint = "nudge-clamped"
        } else {
            lastMark = PlateMark.DIRTY
            lastHint = "nudge"
        }
        refreshStage()
        return state
    }

    /** 判据①④：直设字号，落 dirty；越界计 clamped。 */
    private fun onSetSize(valueSp: Float): PlateState {
        if (valueSp.isNaN()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = PlateStage.Failed
            reason = "size is NaN"
            lastMark = PlateMark.INVALID
            lastHint = "nan-size"
            return state
        }
        val clamped = valueSp.coerceIn(state.plate.minSize, state.plate.maxSize)
        val outOfBounds = clamped != valueSp
        state = state.copy(
            plate = state.plate.copy(sizeSp = clamped),
            presetIndex = -1,
            dirty = true,
        )
        if (outOfBounds) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = PlateMark.CLAMPED
            lastHint = "size-clamped"
        } else {
            lastMark = PlateMark.DIRTY
            lastHint = "set-size"
        }
        refreshStage()
        return state
    }

    /** 判据⑤：行距钳到 [1.0, 2.5]，越界计 clamped。 */
    private fun onSetLineSpacing(value: Float): PlateState {
        if (value.isNaN()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = PlateStage.Failed
            reason = "lineSpacing is NaN"
            lastMark = PlateMark.INVALID
            lastHint = "nan-line-spacing"
            return state
        }
        val clamped = value.coerceIn(lineMin, lineMax)
        val outOfBounds = clamped != value
        state = state.copy(plate = state.plate.copy(lineSpacing = clamped))
        if (outOfBounds) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = PlateMark.CLAMPED
            lastHint = "line-spacing-clamped"
        } else {
            lastMark = PlateMark.PLAIN
            lastHint = null
        }
        refreshStage()
        return state
    }

    /** 判据④：提交清 dirty。 */
    private fun onCommit(): PlateState {
        state = state.copy(dirty = false)
        stats = stats.copy(commitCount = stats.commitCount + 1)
        lastMark = PlateMark.COMMITTED
        lastHint = null
        refreshStage()
        return state
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): PlateState {
        state = PlateState(plate = initialPlate(), presetIndex = 2, dirty = false)
        stage = PlateStage.Ready
        reason = null
        lastMark = PlateMark.PLAIN
        lastHint = null
        return state
    }

    /** 预设值线性缩放到 [minSize, maxSize] 并再钳一次兜底。 */
    private fun presetValue(index: Int): Float {
        val raw = presetRawSp[index]
        val t = (raw - 12f) / 8f
        val scaled = state.plate.minSize + t * (state.plate.maxSize - state.plate.minSize)
        return scaled.coerceIn(state.plate.minSize, state.plate.maxSize)
    }

    /** 按口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == PlateStage.Failed) return
        stage = when {
            state.dirty && state.presetIndex < 0 -> PlateStage.Empty
            stats.clampedCount > 0 -> PlateStage.Degraded
            else -> PlateStage.Ready
        }
    }
}
