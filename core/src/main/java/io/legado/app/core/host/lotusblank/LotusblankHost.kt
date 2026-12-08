package io.legado.app.core.host.lotusblank

/**
 * 莲纹压印·空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣数、花径、层数 ≥0 合法，负值落 Failed；归因优先级为花径非法 → 瓣数为零 → 层数为零；
 * 花径 <=0 判非法落 Failed 并给修复建议；瓣数为零、层数为零落 Empty 并给补充建议；全部合法落 Ready。
 * 本包不做除法，不涉除零；nowMs 仅入参透传。
 */
class LotusblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        petalCount = 0,
        flowerDiameter = 0,
        layerCount = 0,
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
    var stats: LotusblankStats = LotusblankStats.Empty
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
        if (e.petalCount < 0 || e.flowerDiameter < 0 || e.layerCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "lotusblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.flowerDiameter <= 0) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                diameterIllegalCount = stats.diameterIllegalCount + 1,
            )
            lastMark = BlankMark.DIAMETER_ILLEGAL
            lastHint = "lotusblank-diameter-illegal"
            reasonCode = CODE_DIAMETER_ILLEGAL
            state = BlankResolution(
                reason = BlankReason.DIAMETER_ILLEGAL,
                messageKey = "lotusblank-diameter-illegal",
                adviceKey = "lotusblank-advice-fix-diameter",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                layerCount = e.layerCount,
            )
            configured = true
            stage = BlankStage.Failed
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                petalZeroCount = stats.petalZeroCount + 1,
            )
            lastMark = BlankMark.PETAL_ZERO
            lastHint = "lotusblank-petal-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.PETAL_ZERO,
                messageKey = "lotusblank-petal-zero",
                adviceKey = "lotusblank-advice-add-petal",
                resolved = false,
                petalCount = 0,
                flowerDiameter = e.flowerDiameter,
                layerCount = e.layerCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.layerCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                layerZeroCount = stats.layerZeroCount + 1,
            )
            lastMark = BlankMark.LAYER_ZERO
            lastHint = "lotusblank-layer-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.LAYER_ZERO,
                messageKey = "lotusblank-layer-zero",
                adviceKey = "lotusblank-advice-add-layer",
                resolved = false,
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                layerCount = 0,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "lotusblank-ready",
            adviceKey = "lotusblank-advice-none",
            resolved = true,
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            layerCount = e.layerCount,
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
            petalCount = 0,
            flowerDiameter = 0,
            layerCount = 0,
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
        const val CODE_DIAMETER_ILLEGAL = 2
    }
}
