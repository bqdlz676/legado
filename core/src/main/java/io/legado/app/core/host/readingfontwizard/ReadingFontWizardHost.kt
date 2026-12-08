package io.legado.app.core.host.readingfontwizard

import io.legado.app.core.host.readingfontwizard.ReadingFontWizardEvent
import io.legado.app.core.host.readingfontwizard.ReadingFontWizardMark
import io.legado.app.core.host.readingfontwizard.ReadingFontWizardStage
import io.legado.app.core.host.readingfontwizard.ReadingFontWizardStats
import io.legado.app.core.host.readingfontwizard.WizardState
import io.legado.app.core.host.readingfontwizard.WizardStep

/**
 * 阅读字体向导状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，步骤推进 / 回退与取值校验收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - 步骤顺序推进：未选字体就 PickSize / PickWeight 跳步被拒计 rejected；
 * - 字号钳到 [10, 32]（静默归一）；字重仅允许 300/400/500/600/700，其他回落 400 计 invalid；
 * - Back 逐级回退，CONFIRM 退回 PICK_WEIGHT 并清 confirmed；
 * - Confirm 只在 CONFIRM 步且家族非空时生效，否则 rejected；
 * - 重选家族保留既有字号字重，计 kept；三态 Ready / Degraded（有 invalid / kept）/ Empty（未开始）。
 */
class ReadingFontWizardHost {

    /** 当前向导快照（不可变，外部只读）。 */
    var state: WizardState = WizardState(
        step = WizardStep.PICK_FAMILY,
        family = null,
        sizeSp = DEFAULT_SIZE,
        weight = DEFAULT_WEIGHT,
        confirmed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingFontWizardStage = ReadingFontWizardStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingFontWizardMark = ReadingFontWizardMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingFontWizardStats = ReadingFontWizardStats.Empty
        private set

    /** 是否曾选定过家族：空态靠这个标志判，不能看 step。 */
    private var hasStarted: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingFontWizardEvent): WizardState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        val out = when (event) {
            is ReadingFontWizardEvent.PickFamily -> onPickFamily(event.family)
            is ReadingFontWizardEvent.PickSize -> onPickSize(event.sizeSp)
            is ReadingFontWizardEvent.PickWeight -> onPickWeight(event.weight)
            ReadingFontWizardEvent.Back -> onBack()
            ReadingFontWizardEvent.Confirm -> onConfirm()
            ReadingFontWizardEvent.Reset -> onReset()
        }
        deriveStage()
        return out
    }

    private fun onPickFamily(family: String): WizardState {
        if (family.isBlank()) {
            reject()
            return state
        }
        if (state.family == null) {
            state = state.copy(family = family, step = WizardStep.PICK_SIZE)
            hasStarted = true
            lastMark = ReadingFontWizardMark.PLAIN
            lastHint = null
            return state
        }
        if (state.family == family) {
            lastMark = ReadingFontWizardMark.PLAIN
            lastHint = null
            return state
        }
        // 重选家族：字号字重原样保留，不回退步骤、不重置取值（判据⑤）。
        state = state.copy(family = family)
        lastMark = ReadingFontWizardMark.KEPT
        lastHint = null
        stats = stats.copy(keptCount = stats.keptCount + 1)
        return state
    }

    private fun onPickSize(sizeSp: Float): WizardState {
        if (state.family == null || state.step != WizardStep.PICK_SIZE) {
            reject()
            return state
        }
        if (sizeSp.isNaN() || sizeSp.isInfinite()) {
            reject()
            return state
        }
        val clamped = sizeSp.coerceIn(SIZE_MIN, SIZE_MAX)
        state = state.copy(sizeSp = clamped, step = WizardStep.PICK_WEIGHT)
        lastMark = ReadingFontWizardMark.PLAIN
        lastHint = null
        return state
    }

    private fun onPickWeight(weight: Int): WizardState {
        if (state.family == null || state.step != WizardStep.PICK_WEIGHT) {
            reject()
            return state
        }
        val valid = weight in VALID_WEIGHTS
        val effWeight = if (valid) weight else DEFAULT_WEIGHT
        state = state.copy(weight = effWeight, step = WizardStep.CONFIRM)
        if (valid) {
            lastMark = ReadingFontWizardMark.PLAIN
        } else {
            lastMark = ReadingFontWizardMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        lastHint = null
        return state
    }

    private fun onBack(): WizardState {
        val nextStep = when (state.step) {
            WizardStep.PICK_FAMILY -> {
                reject()
                return state
            }
            WizardStep.PICK_SIZE -> WizardStep.PICK_FAMILY
            WizardStep.PICK_WEIGHT -> WizardStep.PICK_SIZE
            WizardStep.CONFIRM -> WizardStep.PICK_WEIGHT
        }
        // CONFIRM 回退时同时清 confirmed；其余步骤本就未确认。
        val clearedConfirmed = state.step == WizardStep.CONFIRM
        state = state.copy(step = nextStep, confirmed = if (clearedConfirmed) false else state.confirmed)
        lastMark = ReadingFontWizardMark.PLAIN
        lastHint = null
        return state
    }

    private fun onConfirm(): WizardState {
        if (state.step != WizardStep.CONFIRM || state.family == null) {
            reject()
            return state
        }
        state = state.copy(confirmed = true)
        lastMark = ReadingFontWizardMark.CONFIRMED
        lastHint = null
        return state
    }

    private fun onReset(): WizardState {
        state = WizardState(
            step = WizardStep.PICK_FAMILY,
            family = null,
            sizeSp = DEFAULT_SIZE,
            weight = DEFAULT_WEIGHT,
            confirmed = false,
        )
        hasStarted = false
        reason = null
        lastMark = ReadingFontWizardMark.PLAIN
        lastHint = null
        deriveStage()
        return state
    }

    private fun reject() {
        lastMark = ReadingFontWizardMark.REJECTED
        lastHint = null
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun deriveStage() {
        stage = when {
            reason != null -> ReadingFontWizardStage.Failed
            !hasStarted -> ReadingFontWizardStage.Empty
            stats.invalidCount > 0 || stats.keptCount > 0 -> ReadingFontWizardStage.Degraded
            else -> ReadingFontWizardStage.Ready
        }
    }

    companion object {
        /** 字号下界（sp）。 */
        const val SIZE_MIN: Float = 10f

        /** 字号上界（sp）。 */
        const val SIZE_MAX: Float = 32f

        /** 初始字号（sp）。 */
        const val DEFAULT_SIZE: Float = 16f

        /** 非法字重回落值。 */
        const val DEFAULT_WEIGHT: Int = 400

        /** 允许的字重集合。 */
        val VALID_WEIGHTS: Set<Int> = setOf(300, 400, 500, 600, 700)
    }
}
