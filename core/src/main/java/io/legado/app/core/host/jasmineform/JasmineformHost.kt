package io.legado.app.core.host.jasmineform

/**
 * 迎春纹花形配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：小花数、枝长、朵径 ≥0 合法，负值落 Failed；小花数为零落 FLOWER_ZERO，朵径为零落 DIAMETER_ZERO，枝长为零落 LENGTH_ZERO；
 * 每花层高 = 枝长 / 小花数（整数商，除法前先判小花数为零）；朵距 = 层高 - 朵径；
 * 层高 < 朵径判过挤落 Degraded，建议小花数按朵径反推；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class JasmineformHost {

    /** 当前配比结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        flowerCount = 0,
        branchLength = 0,
        flowerDiameter = 0,
        layerHeight = 0,
        flowerGap = 0,
        crowded = false,
        advisedCount = 0,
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
    var stats: JasmineformStats = JasmineformStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        if (e.flowerCount < 0 || e.branchLength < 0 || e.flowerDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "jasmineform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, flowerZeroCount = stats.flowerZeroCount + 1)
            lastMark = FormMark.FLOWER_ZERO
            lastHint = "jasmineform-flower-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.FLOWER_ZERO,
                messageKey = "jasmineform-flower-zero",
                adviceKey = "jasmineform-advice-set-flowers",
                resolved = false,
                flowerCount = 0,
                branchLength = e.branchLength,
                flowerDiameter = e.flowerDiameter,
                layerHeight = 0,
                flowerGap = 0 - e.flowerDiameter,
                crowded = true,
                advisedCount = DEFAULT_FLOWER_COUNT,
            )
            stage = FormStage.Empty
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, diameterZeroCount = stats.diameterZeroCount + 1)
            lastMark = FormMark.DIAMETER_ZERO
            lastHint = "jasmineform-diameter-zero"
            reasonCode = 0
            val layer = e.branchLength / e.flowerCount
            state = FormResolution(
                reason = FormReason.DIAMETER_ZERO,
                messageKey = "jasmineform-diameter-zero",
                adviceKey = "jasmineform-advice-set-diameter",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = e.branchLength,
                flowerDiameter = 0,
                layerHeight = layer,
                flowerGap = layer,
                crowded = false,
                advisedCount = e.flowerCount,
            )
            stage = FormStage.Empty
            return state
        }
        if (e.branchLength == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, lengthZeroCount = stats.lengthZeroCount + 1)
            lastMark = FormMark.LENGTH_ZERO
            lastHint = "jasmineform-length-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.LENGTH_ZERO,
                messageKey = "jasmineform-length-zero",
                adviceKey = "jasmineform-advice-set-length",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = 0,
                flowerDiameter = e.flowerDiameter,
                layerHeight = 0,
                flowerGap = 0 - e.flowerDiameter,
                crowded = true,
                advisedCount = e.flowerCount,
            )
            stage = FormStage.Empty
            return state
        }
        val layerHeight = e.branchLength / e.flowerCount
        val flowerGap = layerHeight - e.flowerDiameter
        val crowded = layerHeight < e.flowerDiameter
        val advisedCount = if (crowded) {
            val back = e.branchLength / e.flowerDiameter
            if (back < 1) 1 else back
        } else {
            e.flowerCount
        }
        if (crowded) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1, crowdedCount = stats.crowdedCount + 1)
            lastMark = FormMark.CROWDED
            lastHint = "jasmineform-crowded"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.CROWDED,
                messageKey = "jasmineform-crowded",
                adviceKey = "jasmineform-advice-reduce-flowers",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = e.branchLength,
                flowerDiameter = e.flowerDiameter,
                layerHeight = layerHeight,
                flowerGap = flowerGap,
                crowded = true,
                advisedCount = advisedCount,
            )
            stage = FormStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "jasmineform-ready",
            adviceKey = "jasmineform-advice-none",
            resolved = true,
            flowerCount = e.flowerCount,
            branchLength = e.branchLength,
            flowerDiameter = e.flowerDiameter,
            layerHeight = layerHeight,
            flowerGap = flowerGap,
            crowded = false,
            advisedCount = advisedCount,
        )
        stage = FormStage.Ready
        return state
    }

    private fun onReset(): FormResolution {
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            flowerCount = 0,
            branchLength = 0,
            flowerDiameter = 0,
            layerHeight = 0,
            flowerGap = 0,
            crowded = false,
            advisedCount = 0,
        )
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val DEFAULT_FLOWER_COUNT = 6
    }
}
