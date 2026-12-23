package io.legado.app.core.host.petalblank

/**
 * 花边空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：总长、花距、花瓣数 ≥0 合法，负值落 Failed；归因优先级为总长为零 → 花距为零 → 花瓣为零；
 * 命中任一空态落 Empty 并给出对应文案键与建议键；全部合法落 Ready；本包不做除法，不涉除零。
 */
class PetalblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        totalLength = 0,
        pitch = 0,
        petalCount = 0,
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
    var stats: PetalblankStats = PetalblankStats.Empty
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
        if (e.totalLength < 0 || e.pitch < 0 || e.petalCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "blank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.totalLength == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                lengthZeroCount = stats.lengthZeroCount + 1,
            )
            lastMark = BlankMark.LENGTH_ZERO
            lastHint = "blank-length-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.LENGTH_ZERO,
                messageKey = "blank-length-zero",
                adviceKey = "blank-advice-shorten-edge",
                resolved = false,
                totalLength = 0,
                pitch = e.pitch,
                petalCount = e.petalCount,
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
            lastHint = "blank-pitch-invalid"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.PITCH_INVALID,
                messageKey = "blank-pitch-invalid",
                adviceKey = "blank-advice-set-pitch",
                resolved = false,
                totalLength = e.totalLength,
                pitch = 0,
                petalCount = e.petalCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                petalZeroCount = stats.petalZeroCount + 1,
            )
            lastMark = BlankMark.PETAL_ZERO
            lastHint = "blank-petal-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.PETAL_ZERO,
                messageKey = "blank-petal-zero",
                adviceKey = "blank-advice-add-petals",
                resolved = false,
                totalLength = e.totalLength,
                pitch = e.pitch,
                petalCount = 0,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "blank-ready",
            adviceKey = "blank-advice-none",
            resolved = true,
            totalLength = e.totalLength,
            pitch = e.pitch,
            petalCount = e.petalCount,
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
            totalLength = 0,
            pitch = 0,
            petalCount = 0,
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
