package io.legado.app.core.host.pearblank

/**
 * 梨花纹压印空态收口状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：原因码 1 瓣数为零、2 花径非法、3 花数为零，均落 Empty 并出稳定文案键与建议；
 * 其余原因码落 Failed；空态恒 resolved = false；nowMs 仅入参透传，不取系统时钟。
 */
class PearblankHost {

    /** 当前空态结论（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.UNKNOWN,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        code = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.UNKNOWN
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PearblankStats = PearblankStats.Empty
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
        when (e.code) {
            CODE_PETAL_ZERO -> {
                stats = stats.copy(
                    emptyCount = stats.emptyCount + 1,
                    petalZeroCount = stats.petalZeroCount + 1,
                )
                lastMark = BlankMark.PETAL_ZERO
                lastHint = "pearblank-petal-zero"
                reasonCode = 0
                state = BlankResolution(
                    reason = BlankReason.PETAL_ZERO,
                    messageKey = "pearblank-petal-zero",
                    adviceKey = "pearblank-advice-set-petals",
                    resolved = false,
                    code = e.code,
                )
                configured = true
                stage = BlankStage.Empty
            }
            CODE_DIAMETER_INVALID -> {
                stats = stats.copy(
                    emptyCount = stats.emptyCount + 1,
                    diameterInvalidCount = stats.diameterInvalidCount + 1,
                )
                lastMark = BlankMark.DIAMETER_INVALID
                lastHint = "pearblank-diameter-invalid"
                reasonCode = 0
                state = BlankResolution(
                    reason = BlankReason.DIAMETER_INVALID,
                    messageKey = "pearblank-diameter-invalid",
                    adviceKey = "pearblank-advice-check-diameter",
                    resolved = false,
                    code = e.code,
                )
                configured = true
                stage = BlankStage.Empty
            }
            CODE_FLOWER_ZERO -> {
                stats = stats.copy(
                    emptyCount = stats.emptyCount + 1,
                    flowerZeroCount = stats.flowerZeroCount + 1,
                )
                lastMark = BlankMark.FLOWER_ZERO
                lastHint = "pearblank-flower-zero"
                reasonCode = 0
                state = BlankResolution(
                    reason = BlankReason.FLOWER_ZERO,
                    messageKey = "pearblank-flower-zero",
                    adviceKey = "pearblank-advice-set-flowers",
                    resolved = false,
                    code = e.code,
                )
                configured = true
                stage = BlankStage.Empty
            }
            else -> {
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
                lastMark = BlankMark.UNKNOWN
                lastHint = "pearblank-unknown-code"
                reasonCode = CODE_UNKNOWN
                state = BlankResolution(
                    reason = BlankReason.UNKNOWN,
                    messageKey = "pearblank-unknown-code",
                    adviceKey = "pearblank-advice-review-input",
                    resolved = false,
                    code = e.code,
                )
                configured = true
                stage = BlankStage.Failed
            }
        }
        return state
    }

    private fun onReset(): BlankResolution {
        state = BlankResolution(
            reason = BlankReason.UNKNOWN,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            code = 0,
        )
        configured = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.UNKNOWN
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_UNKNOWN = 9
        const val CODE_PETAL_ZERO = 1
        const val CODE_DIAMETER_INVALID = 2
        const val CODE_FLOWER_ZERO = 3
    }
}
