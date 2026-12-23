package io.legado.app.core.host.lilacform

/**
 * 丁香纹层位配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：小花数、花序长 ≥0 合法，负值落 Failed；小花数为零落 FLOWER_ZERO，花序长为零落 LENGTH_ZERO；
 * 层高 = 花序长 / 小花数（整数商，除法前先判小花数为零），朵距 = 花序长 / max(小花数−1, 1)；
 * 层高 < 基准朵径判过挤落 Degraded；其余落 Ready。nowMs 仅入参透传，不取系统时钟。
 */
class LilacformHost {

    /** 当前层位结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        flowerCount = 0,
        racemeLength = 0,
        layerHeight = 0,
        innerGap = 0,
        crowded = false,
        flowerDiameter = FLOWER_DIAMETER,
        advisedLength = 0,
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
    var stats: LilacformStats = LilacformStats.Empty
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
        if (e.flowerCount < 0 || e.racemeLength < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "lilacform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                flowerZeroCount = stats.flowerZeroCount + 1,
            )
            lastMark = FormMark.FLOWER_ZERO
            lastHint = "lilacform-flower-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.FLOWER_ZERO,
                messageKey = "lilacform-flower-zero",
                adviceKey = "lilacform-advice-set-count",
                resolved = false,
                flowerCount = 0,
                racemeLength = e.racemeLength,
                layerHeight = 0,
                innerGap = 0,
                crowded = true,
                flowerDiameter = FLOWER_DIAMETER,
                advisedLength = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.racemeLength == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                lengthZeroCount = stats.lengthZeroCount + 1,
            )
            lastMark = FormMark.LENGTH_ZERO
            lastHint = "lilacform-length-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.LENGTH_ZERO,
                messageKey = "lilacform-length-zero",
                adviceKey = "lilacform-advice-set-length",
                resolved = false,
                flowerCount = e.flowerCount,
                racemeLength = 0,
                layerHeight = 0,
                innerGap = 0,
                crowded = false,
                flowerDiameter = FLOWER_DIAMETER,
                advisedLength = e.flowerCount * FLOWER_DIAMETER,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val layerHeight = e.racemeLength / e.flowerCount
        val gapBase = if (e.flowerCount - 1 > 1) e.flowerCount - 1 else 1
        val innerGap = e.racemeLength / gapBase
        val crowded = layerHeight < FLOWER_DIAMETER
        val advisedLength = e.flowerCount * FLOWER_DIAMETER
        if (crowded) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                crowdCount = stats.crowdCount + 1,
            )
            lastMark = FormMark.CROWDED
            lastHint = "lilacform-crowded"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.CROWDED,
                messageKey = "lilacform-crowded",
                adviceKey = "lilacform-advice-extend-length",
                resolved = false,
                flowerCount = e.flowerCount,
                racemeLength = e.racemeLength,
                layerHeight = layerHeight,
                innerGap = innerGap,
                crowded = true,
                flowerDiameter = FLOWER_DIAMETER,
                advisedLength = advisedLength,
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
            messageKey = "lilacform-ready",
            adviceKey = "lilacform-advice-none",
            resolved = true,
            flowerCount = e.flowerCount,
            racemeLength = e.racemeLength,
            layerHeight = layerHeight,
            innerGap = innerGap,
            crowded = false,
            flowerDiameter = FLOWER_DIAMETER,
            advisedLength = advisedLength,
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
            flowerCount = 0,
            racemeLength = 0,
            layerHeight = 0,
            innerGap = 0,
            crowded = false,
            flowerDiameter = FLOWER_DIAMETER,
            advisedLength = 0,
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
        const val FLOWER_DIAMETER = 6
    }
}
