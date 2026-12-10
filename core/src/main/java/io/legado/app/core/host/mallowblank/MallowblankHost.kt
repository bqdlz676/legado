package io.legado.app.core.host.mallowblank

/**
 * 葵纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣数、花径、花数 ≥0 合法，负值落 Failed；归因优先级为瓣数为零 → 花径为零 → 花数为零；
 * 命中任一空态落 Empty 并给出对应文案键与建议键；全部为正落 Ready；本包不做除法，不涉除零。
 */
class MallowblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        petalCount = 0,
        flowerDiameter = 0,
        flowerCount = 0,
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
    var stats: MallowblankStats = MallowblankStats.Empty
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
        if (e.petalCount < 0 || e.flowerDiameter < 0 || e.flowerCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "mallowblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                petalZeroCount = stats.petalZeroCount + 1,
            )
            lastMark = BlankMark.PETAL_ZERO
            lastHint = "mallowblank-petal-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.PETAL_ZERO,
                messageKey = "mallowblank-petal-zero",
                adviceKey = "mallowblank-advice-add-petals",
                resolved = false,
                petalCount = 0,
                flowerDiameter = e.flowerDiameter,
                flowerCount = e.flowerCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                diameterInvalidCount = stats.diameterInvalidCount + 1,
            )
            lastMark = BlankMark.DIAMETER_INVALID
            lastHint = "mallowblank-diameter-invalid"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.DIAMETER_INVALID,
                messageKey = "mallowblank-diameter-invalid",
                adviceKey = "mallowblank-advice-set-diameter",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = 0,
                flowerCount = e.flowerCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                flowerZeroCount = stats.flowerZeroCount + 1,
            )
            lastMark = BlankMark.FLOWER_ZERO
            lastHint = "mallowblank-flower-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.FLOWER_ZERO,
                messageKey = "mallowblank-flower-zero",
                adviceKey = "mallowblank-advice-add-flowers",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                flowerCount = 0,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "mallowblank-ready",
            adviceKey = "mallowblank-advice-none",
            resolved = true,
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            flowerCount = e.flowerCount,
        )
        configured = true
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        stats = stats.copy(readyCount = stats.readyCount + 1)
        stage = BlankStage.Ready
        return state
    }

    private fun onReset(): BlankResolution {
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            petalCount = 0,
            flowerDiameter = 0,
            flowerCount = 0,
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
