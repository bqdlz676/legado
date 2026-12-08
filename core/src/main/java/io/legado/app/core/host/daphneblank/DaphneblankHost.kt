package io.legado.app.core.host.daphneblank

/**
 * 瑞香纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：簇数、簇径、花序数 ≥0 才合法；簇数为负或花序数为负落 Failed（INVALID）；
 * 簇径为负落 Failed（DIAMETER_ILLEGAL）；簇数为零落 Empty（COUNT_ZERO）；
 * 花序数为零落 Empty（SPIKE_ZERO）；归因优先级：非法负值 → 簇径非法 → 簇数为零 → 花序数为零 → Ready；
 * 本包不做除法，不涉除零；nowMs 仅入参透传，不取系统时钟。
 */
class DaphneblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        clusterCount = 0,
        clusterDiameter = 0,
        spikeCount = 0,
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
    var stats: DaphneblankStats = DaphneblankStats.Empty
        private set

    private var configured: Boolean = false

    /**
     * 事件入口。
     * 每来一条事件先累计 eventTotal 再分派，统计计数与判定路径解耦，复位后累计读数仍可追溯全部过往事件。
     */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        if (e.clusterCount < 0 || e.spikeCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "daphneblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.clusterDiameter < 0) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                diameterIllegalCount = stats.diameterIllegalCount + 1,
            )
            lastMark = BlankMark.DIAMETER_ILLEGAL
            lastHint = "daphneblank-diameter-illegal"
            reasonCode = CODE_INVALID_INPUT
            state = BlankResolution(
                reason = BlankReason.DIAMETER_ILLEGAL,
                messageKey = "daphneblank-diameter-illegal",
                adviceKey = "daphneblank-advice-check-diameter",
                resolved = false,
                clusterCount = e.clusterCount,
                clusterDiameter = e.clusterDiameter,
                spikeCount = e.spikeCount,
            )
            configured = true
            stage = BlankStage.Failed
            return state
        }
        if (e.clusterCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                countZeroCount = stats.countZeroCount + 1,
            )
            lastMark = BlankMark.COUNT_ZERO
            lastHint = "daphneblank-count-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.COUNT_ZERO,
                messageKey = "daphneblank-count-zero",
                adviceKey = "daphneblank-advice-set-count",
                resolved = false,
                clusterCount = 0,
                clusterDiameter = e.clusterDiameter,
                spikeCount = e.spikeCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.spikeCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                spikeZeroCount = stats.spikeZeroCount + 1,
            )
            lastMark = BlankMark.SPIKE_ZERO
            lastHint = "daphneblank-spike-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.SPIKE_ZERO,
                messageKey = "daphneblank-spike-zero",
                adviceKey = "daphneblank-advice-set-spikes",
                resolved = false,
                clusterCount = e.clusterCount,
                clusterDiameter = e.clusterDiameter,
                spikeCount = 0,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.READY
        lastHint = ""
        reasonCode = 0
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "daphneblank-ready",
            adviceKey = "daphneblank-advice-none",
            resolved = true,
            clusterCount = e.clusterCount,
            clusterDiameter = e.clusterDiameter,
            spikeCount = e.spikeCount,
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
            clusterCount = 0,
            clusterDiameter = 0,
            spikeCount = 0,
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
