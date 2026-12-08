package io.legado.app.core.host.bambblank

/**
 * 竹节纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：总高、节距、节径 ≥0 合法，负值落 Failed；归因优先级为总高为零 → 节距为零 → 节径为零；
 * 命中任一空态落 Empty 并给出对应文案键与建议键；全部合法落 Ready；本包不做除法，不涉除零。
 */
class BambblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        totalHeight = 0,
        pitch = 0,
        nodeDiameter = 0,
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
    var stats: BambblankStats = BambblankStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：归因检视与复位统一在此分派，外部不直接改内部归因结果，保证三态优先级与文案键口径收口一处。 */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        if (e.totalHeight < 0 || e.pitch < 0 || e.nodeDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "bambblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.totalHeight == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                heightZeroCount = stats.heightZeroCount + 1,
            )
            lastMark = BlankMark.HEIGHT_ZERO
            lastHint = "bambblank-height-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.HEIGHT_ZERO,
                messageKey = "bambblank-height-zero",
                adviceKey = "bambblank-advice-set-height",
                resolved = false,
                totalHeight = 0,
                pitch = e.pitch,
                nodeDiameter = e.nodeDiameter,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.pitch == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                pitchInvalidCount = stats.pitchInvalidCount + 1,
            )
            lastMark = BlankMark.PITCH_INVALID
            lastHint = "bambblank-pitch-invalid"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.PITCH_INVALID,
                messageKey = "bambblank-pitch-invalid",
                adviceKey = "bambblank-advice-set-pitch",
                resolved = false,
                totalHeight = e.totalHeight,
                pitch = 0,
                nodeDiameter = e.nodeDiameter,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.nodeDiameter == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                diameterZeroCount = stats.diameterZeroCount + 1,
            )
            lastMark = BlankMark.DIAMETER_ZERO
            lastHint = "bambblank-diameter-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.DIAMETER_ZERO,
                messageKey = "bambblank-diameter-zero",
                adviceKey = "bambblank-advice-add-diameter",
                resolved = false,
                totalHeight = e.totalHeight,
                pitch = e.pitch,
                nodeDiameter = 0,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "bambblank-ready",
            adviceKey = "bambblank-advice-none",
            resolved = true,
            totalHeight = e.totalHeight,
            pitch = e.pitch,
            nodeDiameter = e.nodeDiameter,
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
            totalHeight = 0,
            pitch = 0,
            nodeDiameter = 0,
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
