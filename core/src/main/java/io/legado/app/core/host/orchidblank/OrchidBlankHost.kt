package io.legado.app.core.host.orchidblank

/**
 * 兰叶空态收口状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 收口口径：叶数为零、本宽为零落 Empty（可补救空态）；叶长为零落 Failed（非法）；
 * 任一项为负落 Failed（入参非法）；每类空态绑定稳定文案键与建议文案键，供壳层取展示与补救文案。
 * nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class OrchidBlankHost {

    /** 当前收口结果（不可变，外部只读）。 */
    var state: BlankResult = BlankResult(
        blankKind = BlankKind.NONE,
        copyKey = "",
        advice = "",
        leafCount = 0,
        leafLength = 0,
        pageWidth = 0,
        nowMs = 0L,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.NONE
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: OrchidBlankStats = OrchidBlankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResult {
        if (e.leafCount < 0 || e.leafLength < 0 || e.pageWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "orchidblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.leafCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                leafZeroCount = stats.leafZeroCount + 1,
            )
            lastMark = BlankMark.LEAF_ZERO
            lastHint = COPY_LEAF_ZERO
            reasonCode = 0
            state = BlankResult(
                blankKind = BlankKind.LEAF_ZERO,
                copyKey = COPY_LEAF_ZERO,
                advice = ADVICE_LEAF,
                leafCount = 0,
                leafLength = e.leafLength,
                pageWidth = e.pageWidth,
                nowMs = e.nowMs,
            )
            stage = BlankStage.Empty
            return state
        }
        if (e.leafLength == 0) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                lengthIllegalCount = stats.lengthIllegalCount + 1,
            )
            lastMark = BlankMark.LENGTH_ILLEGAL
            lastHint = COPY_LENGTH_ILLEGAL
            reasonCode = CODE_ILLEGAL_LENGTH
            state = BlankResult(
                blankKind = BlankKind.LENGTH_ILLEGAL,
                copyKey = COPY_LENGTH_ILLEGAL,
                advice = ADVICE_LENGTH,
                leafCount = e.leafCount,
                leafLength = 0,
                pageWidth = e.pageWidth,
                nowMs = e.nowMs,
            )
            stage = BlankStage.Failed
            return state
        }
        if (e.pageWidth == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                widthZeroCount = stats.widthZeroCount + 1,
            )
            lastMark = BlankMark.WIDTH_ZERO
            lastHint = COPY_WIDTH_ZERO
            reasonCode = 0
            state = BlankResult(
                blankKind = BlankKind.WIDTH_ZERO,
                copyKey = COPY_WIDTH_ZERO,
                advice = ADVICE_WIDTH,
                leafCount = e.leafCount,
                leafLength = e.leafLength,
                pageWidth = 0,
                nowMs = e.nowMs,
            )
            stage = BlankStage.Empty
            return state
        }
        reasonCode = 0
        lastMark = BlankMark.NONE
        lastHint = ""
        state = BlankResult(
            blankKind = BlankKind.NONE,
            copyKey = "",
            advice = "",
            leafCount = e.leafCount,
            leafLength = e.leafLength,
            pageWidth = e.pageWidth,
            nowMs = e.nowMs,
        )
        stage = BlankStage.Ready
        return state
    }

    private fun onReset(): BlankResult {
        state = BlankResult(
            blankKind = BlankKind.NONE,
            copyKey = "",
            advice = "",
            leafCount = 0,
            leafLength = 0,
            pageWidth = 0,
            nowMs = 0L,
        )
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.NONE
        lastHint = ""
        return state
    }

    companion object {
        const val COPY_LEAF_ZERO = "orchidblank-leaf-zero"
        const val ADVICE_LEAF = "orchidblank-advice-leaf"
        const val COPY_LENGTH_ILLEGAL = "orchidblank-length-illegal"
        const val ADVICE_LENGTH = "orchidblank-advice-length"
        const val COPY_WIDTH_ZERO = "orchidblank-width-zero"
        const val ADVICE_WIDTH = "orchidblank-advice-width"

        const val CODE_INVALID_INPUT = 1
        const val CODE_ILLEGAL_LENGTH = 2
    }
}
