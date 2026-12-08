package io.legado.app.core.host.knotweedblank

/**
 * 蓼穗纹空态状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：穗长、粒数、本宽 ≥0 合法；穗长或粒数为零落 Empty；本宽为零落 Degraded；
 * 本宽为负落 Failed（非法本宽）；穗长或粒数为负落 Failed（其余非法）；全部正常落 Ready。
 * 空态结论只给文案键与建议键，不做任何折算；nowMs 仅入参透传。
 */
class KnotweedblankHost {

    /** 当前空态结论（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        spikeLength = 0,
        grainCount = 0,
        panelWidth = 0,
        capturedAt = 0L,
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
    var stats: KnotweedblankStats = KnotweedblankStats.Empty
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
        if (e.spikeLength < 0 || e.grainCount < 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "knotweedblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.panelWidth < 0) {
            stats = stats.copy(
                failedCount = stats.failedCount + 1,
                illegalPanelCount = stats.illegalPanelCount + 1,
            )
            lastMark = BlankMark.FAILED
            lastHint = "knotweedblank-illegal-panel"
            reasonCode = CODE_ILLEGAL_PANEL
            state = BlankResolution(
                reason = BlankReason.ILLEGAL_PANEL,
                messageKey = "knotweedblank-illegal-panel",
                adviceKey = "knotweedblank-advice-fix-panel",
                resolved = false,
                spikeLength = e.spikeLength,
                grainCount = e.grainCount,
                panelWidth = e.panelWidth,
                capturedAt = e.nowMs,
            )
            configured = true
            stage = BlankStage.Failed
            return state
        }
        if (e.spikeLength == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                zeroLengthCount = stats.zeroLengthCount + 1,
            )
            lastMark = BlankMark.EMPTY
            lastHint = "knotweedblank-zero-length"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.ZERO_LENGTH,
                messageKey = "knotweedblank-zero-length",
                adviceKey = "knotweedblank-advice-set-length",
                resolved = false,
                spikeLength = 0,
                grainCount = e.grainCount,
                panelWidth = e.panelWidth,
                capturedAt = e.nowMs,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.grainCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                zeroGrainCount = stats.zeroGrainCount + 1,
            )
            lastMark = BlankMark.EMPTY
            lastHint = "knotweedblank-zero-grain"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.ZERO_GRAIN,
                messageKey = "knotweedblank-zero-grain",
                adviceKey = "knotweedblank-advice-set-grain",
                resolved = false,
                spikeLength = e.spikeLength,
                grainCount = 0,
                panelWidth = e.panelWidth,
                capturedAt = e.nowMs,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.panelWidth == 0) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            lastMark = BlankMark.DEGRADED
            lastHint = "knotweedblank-zero-panel"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.ZERO_PANEL,
                messageKey = "knotweedblank-zero-panel",
                adviceKey = "knotweedblank-advice-set-panel",
                resolved = false,
                spikeLength = e.spikeLength,
                grainCount = e.grainCount,
                panelWidth = 0,
                capturedAt = e.nowMs,
            )
            configured = true
            stage = BlankStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.READY
        lastHint = ""
        reasonCode = 0
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "knotweedblank-ready",
            adviceKey = "knotweedblank-advice-none",
            resolved = true,
            spikeLength = e.spikeLength,
            grainCount = e.grainCount,
            panelWidth = e.panelWidth,
            capturedAt = e.nowMs,
        )
        configured = true
        stage = BlankStage.Ready
        return state
    }

    private fun onReset(): BlankResolution {
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            spikeLength = 0,
            grainCount = 0,
            panelWidth = 0,
            capturedAt = 0L,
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
        const val CODE_ILLEGAL_PANEL = 2
    }
}
