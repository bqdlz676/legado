package io.legado.app.core.host.peachform

/**
 * 桃纹压印果形配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：果宽、果高 ≥0 合法，负值落 Failed；果宽为零/果高为零落 Empty；
 * 高宽比千分比 = 果高 * 1000 / 果宽（整数商，除法前先判果宽为零）；
 * 千分比 <800 判过扁落 Degraded；建议果高 = 果宽 * 800 / 1000，正常态维持现状；
 * nowMs 仅入参透传，不取系统时钟。
 */
class PeachformHost {

    /** 当前配比结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        fruitWidth = 0,
        fruitHeight = 0,
        ratioPerMille = 0,
        flat = false,
        suggestedHeight = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FormStage = FormStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PeachformStats = PeachformStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        if (e.fruitWidth < 0 || e.fruitHeight < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "peachform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.fruitWidth == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                widthZeroCount = stats.widthZeroCount + 1,
            )
            lastMark = FormMark.WIDTH_ZERO
            lastHint = "peachform-width-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.WIDTH_ZERO,
                messageKey = "peachform-width-zero",
                adviceKey = "peachform-advice-set-width",
                resolved = false,
                fruitWidth = 0,
                fruitHeight = e.fruitHeight,
                ratioPerMille = 0,
                flat = true,
                suggestedHeight = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.fruitHeight == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                heightZeroCount = stats.heightZeroCount + 1,
            )
            lastMark = FormMark.HEIGHT_ZERO
            lastHint = "peachform-height-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.HEIGHT_ZERO,
                messageKey = "peachform-height-zero",
                adviceKey = "peachform-advice-set-height",
                resolved = false,
                fruitWidth = e.fruitWidth,
                fruitHeight = 0,
                ratioPerMille = 0,
                flat = true,
                suggestedHeight = e.fruitWidth * FLAT_BOUND / 1000,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val ratioPerMille = (e.fruitHeight.toLong() * 1000L / e.fruitWidth).toInt()
        val flat = ratioPerMille < FLAT_BOUND
        val suggestedHeight = if (flat) {
            e.fruitWidth * FLAT_BOUND / 1000
        } else {
            e.fruitHeight
        }
        if (flat) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                flatCount = stats.flatCount + 1,
            )
            lastMark = FormMark.FLAT
            lastHint = "peachform-flat"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.FLAT,
                messageKey = "peachform-flat",
                adviceKey = "peachform-advice-raise-height",
                resolved = false,
                fruitWidth = e.fruitWidth,
                fruitHeight = e.fruitHeight,
                ratioPerMille = ratioPerMille,
                flat = true,
                suggestedHeight = suggestedHeight,
            )
            configured = true
            stage = FormStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "peachform-ready",
            adviceKey = "peachform-advice-none",
            resolved = true,
            fruitWidth = e.fruitWidth,
            fruitHeight = e.fruitHeight,
            ratioPerMille = ratioPerMille,
            flat = false,
            suggestedHeight = suggestedHeight,
        )
        configured = true
        stage = FormStage.Ready
        return state
    }

    private fun onReset(): FormResolution {
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            fruitWidth = 0,
            fruitHeight = 0,
            ratioPerMille = 0,
            flat = false,
            suggestedHeight = 0,
        )
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val FLAT_BOUND = 800
    }
}
