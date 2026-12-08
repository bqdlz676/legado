package io.legado.app.core.host.pomeblank

/**
 * 石榴纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：果径、籽数、本宽 ≥0 合法，负值落 Failed；归因优先级为果径为零 → 籽数为零 → 本宽为零；
 * 命中任一空态落 Empty 并给出对应文案键与建议键；全部合法落 Ready；本包不做除法，不涉除零。
 */
class PomeblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        fruitDiameter = 0,
        seedCount = 0,
        width = 0,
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
    var stats: PomeblankStats = PomeblankStats.Empty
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
        if (e.fruitDiameter < 0 || e.seedCount < 0 || e.width < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "pomeblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.fruitDiameter == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                diameterZeroCount = stats.diameterZeroCount + 1,
            )
            lastMark = BlankMark.DIAMETER_ZERO
            lastHint = "pomeblank-diameter-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.DIAMETER_ZERO,
                messageKey = "pomeblank-diameter-zero",
                adviceKey = "pomeblank-advice-set-diameter",
                resolved = false,
                fruitDiameter = 0,
                seedCount = e.seedCount,
                width = e.width,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.seedCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                seedZeroCount = stats.seedZeroCount + 1,
            )
            lastMark = BlankMark.SEED_ZERO
            lastHint = "pomeblank-seed-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.SEED_ZERO,
                messageKey = "pomeblank-seed-zero",
                adviceKey = "pomeblank-advice-add-seed",
                resolved = false,
                fruitDiameter = e.fruitDiameter,
                seedCount = 0,
                width = e.width,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.width == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                widthInvalidCount = stats.widthInvalidCount + 1,
            )
            lastMark = BlankMark.WIDTH_INVALID
            lastHint = "pomeblank-width-invalid"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.WIDTH_INVALID,
                messageKey = "pomeblank-width-invalid",
                adviceKey = "pomeblank-advice-set-width",
                resolved = false,
                fruitDiameter = e.fruitDiameter,
                seedCount = e.seedCount,
                width = 0,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "pomeblank-ready",
            adviceKey = "pomeblank-advice-none",
            resolved = true,
            fruitDiameter = e.fruitDiameter,
            seedCount = e.seedCount,
            width = e.width,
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
            fruitDiameter = 0,
            seedCount = 0,
            width = 0,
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
