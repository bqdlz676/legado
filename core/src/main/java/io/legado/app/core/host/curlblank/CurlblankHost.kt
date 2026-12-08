package io.legado.app.core.host.curlblank

/**
 * 螭龙卷身空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：身长、卷数、线宽 ≥0 合法，负值落 Failed；归因优先级为身长为零 → 卷数为零 → 线宽非法；
 * 命中任一空态落 Empty 并给出对应文案键与建议键；全部合法落 Ready；本包不做除法，不涉除零。
 */
class CurlblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        bodyLength = 0,
        coilCount = 0,
        lineWidth = 0,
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
    var stats: CurlblankStats = CurlblankStats.Empty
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
        if (e.bodyLength < 0 || e.coilCount < 0 || e.lineWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "curlblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.bodyLength == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                bodyZeroCount = stats.bodyZeroCount + 1,
            )
            lastMark = BlankMark.BODY_ZERO
            lastHint = "curlblank-body-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.BODY_ZERO,
                messageKey = "curlblank-body-zero",
                adviceKey = "curlblank-advice-set-body",
                resolved = false,
                bodyLength = 0,
                coilCount = e.coilCount,
                lineWidth = e.lineWidth,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.coilCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                coilZeroCount = stats.coilZeroCount + 1,
            )
            lastMark = BlankMark.COIL_ZERO
            lastHint = "curlblank-coil-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.COIL_ZERO,
                messageKey = "curlblank-coil-zero",
                adviceKey = "curlblank-advice-set-coil",
                resolved = false,
                bodyLength = e.bodyLength,
                coilCount = 0,
                lineWidth = e.lineWidth,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.lineWidth == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                widthInvalidCount = stats.widthInvalidCount + 1,
            )
            lastMark = BlankMark.WIDTH_INVALID
            lastHint = "curlblank-width-invalid"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.WIDTH_INVALID,
                messageKey = "curlblank-width-invalid",
                adviceKey = "curlblank-advice-set-width",
                resolved = false,
                bodyLength = e.bodyLength,
                coilCount = e.coilCount,
                lineWidth = 0,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "curlblank-ready",
            adviceKey = "curlblank-advice-none",
            resolved = true,
            bodyLength = e.bodyLength,
            coilCount = e.coilCount,
            lineWidth = e.lineWidth,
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
            bodyLength = 0,
            coilCount = 0,
            lineWidth = 0,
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
    }
}
