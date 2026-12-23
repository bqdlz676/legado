package io.legado.app.core.host.knotweedform

/**
 * 蓼穗纹穗形状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：穗长、粒数 ≥0 合法，负值落 Failed；粒数为零落 Empty；穗长为零落 Empty；
 * 单粒落 Degraded（无间距可比）；间距 = 穗长 / (粒数 - 1)，过密判定间距 < 2，
 * 边界等于 2 不判密；穗宽 = 粒数 * 间距。除法前先判粒数减一为零；nowMs 仅入参透传。
 */
class KnotweedformHost {

    /** 当前穗形结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        spikeLength = 0,
        grainCount = 0,
        spacing = 0,
        spikeWidth = 0,
        dense = false,
        capturedAt = 0L,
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
    var stats: KnotweedformStats = KnotweedformStats.Empty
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
        if (e.spikeLength < 0 || e.grainCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "knotweedform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.grainCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FormMark.EMPTY
            lastHint = "knotweedform-no-grain"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.NO_GRAIN,
                messageKey = "knotweedform-no-grain",
                adviceKey = "knotweedform-advice-set-grain",
                resolved = false,
                spikeLength = e.spikeLength,
                grainCount = 0,
                spacing = 0,
                spikeWidth = 0,
                dense = false,
                capturedAt = e.nowMs,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.spikeLength == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FormMark.EMPTY
            lastHint = "knotweedform-no-length"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.NO_LENGTH,
                messageKey = "knotweedform-no-length",
                adviceKey = "knotweedform-advice-set-length",
                resolved = false,
                spikeLength = 0,
                grainCount = e.grainCount,
                spacing = 0,
                spikeWidth = 0,
                dense = false,
                capturedAt = e.nowMs,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.grainCount == 1) {
            val spacing = e.spikeLength
            val width = e.grainCount * spacing
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                singleCount = stats.singleCount + 1,
            )
            lastMark = FormMark.SINGLE
            lastHint = "knotweedform-single"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.SINGLE,
                messageKey = "knotweedform-single",
                adviceKey = "knotweedform-advice-add-grain",
                resolved = false,
                spikeLength = e.spikeLength,
                grainCount = e.grainCount,
                spacing = spacing,
                spikeWidth = width,
                dense = false,
                capturedAt = e.nowMs,
            )
            configured = true
            stage = FormStage.Degraded
            return state
        }
        val gaps = e.grainCount - 1
        val spacing = e.spikeLength / gaps
        val width = e.grainCount * spacing
        val dense = spacing < DENSE_SPACING
        if (dense) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                denseCount = stats.denseCount + 1,
            )
            lastMark = FormMark.DENSE
            lastHint = "knotweedform-dense"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.DENSE,
                messageKey = "knotweedform-dense",
                adviceKey = "knotweedform-advice-cut-grain",
                resolved = false,
                spikeLength = e.spikeLength,
                grainCount = e.grainCount,
                spacing = spacing,
                spikeWidth = width,
                dense = true,
                capturedAt = e.nowMs,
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
            messageKey = "knotweedform-ready",
            adviceKey = "knotweedform-advice-none",
            resolved = true,
            spikeLength = e.spikeLength,
            grainCount = e.grainCount,
            spacing = spacing,
            spikeWidth = width,
            dense = false,
            capturedAt = e.nowMs,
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
            spikeLength = 0,
            grainCount = 0,
            spacing = 0,
            spikeWidth = 0,
            dense = false,
            capturedAt = 0L,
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
        const val DENSE_SPACING = 2
    }
}
