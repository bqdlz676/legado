package io.legado.app.core.host.plumblank

/**
 * 梅纹压印·空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：花数、枝长、段数 ≥0 合法，负值落 Failed；归因优先级为枝长非法 → 花数为零 → 段数为零；
 * 枝长 <=0 判非法落 Failed 并给修复建议；花数为零、段数为零落 Empty 并给补充建议；全部合法落 Ready。
 * 本包不做除法，不涉除零；nowMs 仅入参透传。
 */
class PlumblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        flowerCount = 0,
        branchLength = 0,
        segmentCount = 0,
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
    var stats: PlumblankStats = PlumblankStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        if (e.flowerCount < 0 || e.branchLength < 0 || e.segmentCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "plumblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.branchLength <= 0) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                branchIllegalCount = stats.branchIllegalCount + 1,
            )
            lastMark = BlankMark.BRANCH_ILLEGAL
            lastHint = "plumblank-branch-illegal"
            reasonCode = CODE_BRANCH_ILLEGAL
            state = BlankResolution(
                reason = BlankReason.BRANCH_ILLEGAL,
                messageKey = "plumblank-branch-illegal",
                adviceKey = "plumblank-advice-fix-branch",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = e.branchLength,
                segmentCount = e.segmentCount,
            )
            configured = true
            stage = BlankStage.Failed
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                flowerZeroCount = stats.flowerZeroCount + 1,
            )
            lastMark = BlankMark.FLOWER_ZERO
            lastHint = "plumblank-flower-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.FLOWER_ZERO,
                messageKey = "plumblank-flower-zero",
                adviceKey = "plumblank-advice-add-flower",
                resolved = false,
                flowerCount = 0,
                branchLength = e.branchLength,
                segmentCount = e.segmentCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.segmentCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                segmentZeroCount = stats.segmentZeroCount + 1,
            )
            lastMark = BlankMark.SEGMENT_ZERO
            lastHint = "plumblank-segment-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.SEGMENT_ZERO,
                messageKey = "plumblank-segment-zero",
                adviceKey = "plumblank-advice-add-segment",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = e.branchLength,
                segmentCount = 0,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "plumblank-ready",
            adviceKey = "plumblank-advice-none",
            resolved = true,
            flowerCount = e.flowerCount,
            branchLength = e.branchLength,
            segmentCount = e.segmentCount,
        )
        configured = true
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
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
            segmentCount = 0,
        )
        configured = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val CODE_BRANCH_ILLEGAL = 2
    }
}
