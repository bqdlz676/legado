package io.legado.app.core.host.brocadejoin

// 接缝对齐状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。

class BrocadejoinHost {

    /** 当前接缝结论（不可变，外部只读）。 */
    var state: JoinResolution = blankState()
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: JoinStage = JoinStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: JoinMark = JoinMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BrocadejoinStats = BrocadejoinStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: JoinEvent): JoinResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is JoinEvent.Inspect -> onInspect(event)
            JoinEvent.Reset -> onReset()
        }
    }

    private fun absDiff(a: Int, b: Int): Int {
        return if (a >= b) a - b else b - a
    }

    private fun onInspect(e: JoinEvent.Inspect): JoinResolution {
        if (e.seamA < 0 || e.seamB < 0 || e.lineW < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = JoinMark.INVALID
            lastHint = "brocadejoin-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = JoinStage.Failed
            return state
        }
        if (e.lineW == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = JoinMark.INVALID
            lastHint = "brocadejoin-line-zero"
            reasonCode = CODE_LINE_ZERO
            stage = JoinStage.Failed
            return state
        }
        if (e.seamA == 0 && e.seamB == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = JoinMark.EMPTY_SEAM
            lastHint = "brocadejoin-empty-seam"
            reasonCode = 0
            state = JoinResolution(
                reason = JoinReason.EMPTY_SEAM,
                messageKey = "brocadejoin-empty-seam",
                adviceKey = "brocadejoin-advice-set-seam",
                resolved = false,
                seamA = 0,
                seamB = 0,
                lineW = e.lineW,
                diff = 0,
                aligned = true,
                mismatchCount = 0,
                suggestedOffset = 0,
            )
            stage = JoinStage.Empty
            return state
        }
        val diff = absDiff(e.seamA, e.seamB)
        val aligned = diff <= ALIGN_TOLERANCE
        val mismatchCount = if (aligned) 0 else 1
        val suggestedOffset = e.seamA - e.seamB
        if (!aligned && diff > e.lineW * BROKEN_MULTIPLIER) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                brokenCount = stats.brokenCount + 1,
            )
            lastMark = JoinMark.BROKEN
            lastHint = "brocadejoin-broken"
            reasonCode = CODE_BROKEN
            state = JoinResolution(
                reason = JoinReason.BROKEN,
                messageKey = "brocadejoin-broken",
                adviceKey = "brocadejoin-advice-realign",
                resolved = false,
                seamA = e.seamA,
                seamB = e.seamB,
                lineW = e.lineW,
                diff = diff,
                aligned = false,
                mismatchCount = mismatchCount,
                suggestedOffset = suggestedOffset,
            )
            stage = JoinStage.Failed
            return state
        }
        if (!aligned) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                mismatchSessionCount = stats.mismatchSessionCount + 1,
            )
            lastMark = JoinMark.MISALIGNED
            lastHint = "brocadejoin-misaligned"
            reasonCode = 0
            state = JoinResolution(
                reason = JoinReason.MISALIGNED,
                messageKey = "brocadejoin-misaligned",
                adviceKey = "brocadejoin-advice-shift",
                resolved = false,
                seamA = e.seamA,
                seamB = e.seamB,
                lineW = e.lineW,
                diff = diff,
                aligned = false,
                mismatchCount = mismatchCount,
                suggestedOffset = suggestedOffset,
            )
            stage = JoinStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = JoinMark.READY
        lastHint = ""
        reasonCode = 0
        state = JoinResolution(
            reason = JoinReason.READY,
            messageKey = "brocadejoin-ready",
            adviceKey = "brocadejoin-advice-none",
            resolved = true,
            seamA = e.seamA,
            seamB = e.seamB,
            lineW = e.lineW,
            diff = diff,
            aligned = true,
            mismatchCount = 0,
            suggestedOffset = suggestedOffset,
        )
        stage = JoinStage.Ready
        return state
    }

    private fun onReset(): JoinResolution {
        state = blankState()
        stage = JoinStage.Empty
        reasonCode = 0
        lastMark = JoinMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val CODE_LINE_ZERO = 2
        const val CODE_BROKEN = 3
        const val ALIGN_TOLERANCE = 1
        const val BROKEN_MULTIPLIER = 2

        private fun blankState() = JoinResolution(
            reason = JoinReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            seamA = 0,
            seamB = 0,
            lineW = 0,
            diff = 0,
            aligned = false,
            mismatchCount = 0,
            suggestedOffset = 0,
        )
    }
}
