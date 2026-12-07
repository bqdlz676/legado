package io.legado.app.core.host.jasmineblank

/**
 * 迎春纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：小花数、枝长、枝数 ≥0 才合法；小花数为负或枝数为负落 Failed（INVALID）；枝长为负落 Failed（LENGTH_ILLEGAL）；
 * 小花数为零落 Empty（FLOWER_ZERO）；枝长为零落 Empty（LENGTH_ILLEGAL）；枝数为零落 Empty（BRANCH_ZERO）；
 * 归因优先级：非法负值 → 小花数为零 → 枝长为零 → 枝数为零 → Ready；本包不做除法，不涉除零；
 * nowMs 仅入参透传，不取系统时钟。
 */
class JasmineblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        flowerCount = 0,
        branchLength = 0,
        branchCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: JasmineblankStats = JasmineblankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        if (e.flowerCount < 0 || e.branchCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "jasmineblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.branchLength < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1, lengthIllegalCount = stats.lengthIllegalCount + 1)
            lastMark = BlankMark.LENGTH_ILLEGAL
            lastHint = "jasmineblank-length-illegal"
            reasonCode = CODE_INVALID_INPUT
            state = BlankResolution(
                reason = BlankReason.LENGTH_ILLEGAL,
                messageKey = "jasmineblank-length-illegal",
                adviceKey = "jasmineblank-advice-check-length",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = e.branchLength,
                branchCount = e.branchCount,
            )
            stage = BlankStage.Failed
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, flowerZeroCount = stats.flowerZeroCount + 1)
            lastMark = BlankMark.FLOWER_ZERO
            lastHint = "jasmineblank-flower-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.FLOWER_ZERO,
                messageKey = "jasmineblank-flower-zero",
                adviceKey = "jasmineblank-advice-set-flowers",
                resolved = false,
                flowerCount = 0,
                branchLength = e.branchLength,
                branchCount = e.branchCount,
            )
            stage = BlankStage.Empty
            return state
        }
        if (e.branchLength == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, lengthIllegalCount = stats.lengthIllegalCount + 1)
            lastMark = BlankMark.LENGTH_ILLEGAL
            lastHint = "jasmineblank-length-illegal"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.LENGTH_ILLEGAL,
                messageKey = "jasmineblank-length-illegal",
                adviceKey = "jasmineblank-advice-set-length",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = 0,
                branchCount = e.branchCount,
            )
            stage = BlankStage.Empty
            return state
        }
        if (e.branchCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, branchZeroCount = stats.branchZeroCount + 1)
            lastMark = BlankMark.BRANCH_ZERO
            lastHint = "jasmineblank-branch-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.BRANCH_ZERO,
                messageKey = "jasmineblank-branch-zero",
                adviceKey = "jasmineblank-advice-set-branches",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = e.branchLength,
                branchCount = 0,
            )
            stage = BlankStage.Empty
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.READY
        lastHint = ""
        reasonCode = 0
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "jasmineblank-ready",
            adviceKey = "jasmineblank-advice-none",
            resolved = true,
            flowerCount = e.flowerCount,
            branchLength = e.branchLength,
            branchCount = e.branchCount,
        )
        stage = BlankStage.Ready
        return state
    }

    private fun onReset(): BlankResolution {
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            flowerCount = 0,
            branchLength = 0,
            branchCount = 0,
        )
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
    }
}
