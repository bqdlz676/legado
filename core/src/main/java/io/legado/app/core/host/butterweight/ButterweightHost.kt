package io.legado.app.core.host.butterweight

/**
 * 压印深度测算状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：压深、纸厚 ≥0 合法，负值落 Failed；纸厚为 0 落 Empty；压深严格大于纸厚判压破纸面落 Failed；
 * 凸高 = 纸厚 - 压深；压穿 = 压深 > 纸厚 × 3 / 5（先乘后除，纸厚已判非零）；
 * 压穿时建议压深取纸厚 3/5，合规时回写原压深。nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class ButterweightHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: WeightResult = WeightResult(
        pressDepth = 0,
        paperThickness = 0,
        reliefHeight = 0,
        pressedThrough = false,
        advisedDepth = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: WeightStage = WeightStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WeightMark = WeightMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ButterweightStats = ButterweightStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WeightEvent): WeightResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.Measure -> onMeasure(event)
            WeightEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(e: WeightEvent.Measure): WeightResult {
        if (e.pressDepth < 0 || e.paperThickness < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WeightMark.INVALID
            lastHint = "butterweight-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = WeightStage.Failed
            return state
        }
        if (e.paperThickness == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.THICK_ZERO
            lastHint = "butterweight-thick-zero"
            reasonCode = 0
            state = WeightResult(
                pressDepth = e.pressDepth,
                paperThickness = 0,
                reliefHeight = 0,
                pressedThrough = false,
                advisedDepth = 0,
            )
            configured = true
            stage = WeightStage.Empty
            return state
        }
        if (e.pressDepth > e.paperThickness) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WeightMark.OVER_PRESS
            lastHint = "butterweight-over-press"
            reasonCode = CODE_OVER_PRESS
            stage = WeightStage.Failed
            return state
        }
        val threshold = e.paperThickness * THROUGH_NUM / THROUGH_DEN
        val relief = e.paperThickness - e.pressDepth
        val pressedThrough = e.pressDepth > threshold
        val advisedDepth = if (pressedThrough) threshold else e.pressDepth
        state = WeightResult(
            pressDepth = e.pressDepth,
            paperThickness = e.paperThickness,
            reliefHeight = relief,
            pressedThrough = pressedThrough,
            advisedDepth = advisedDepth,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            throughCount = stats.throughCount + if (pressedThrough) 1 else 0,
            depthTotal = stats.depthTotal + e.pressDepth,
            thickTotal = stats.thickTotal + e.paperThickness,
        )
        lastMark = if (pressedThrough) WeightMark.THROUGH else WeightMark.READY
        lastHint = if (pressedThrough) "butterweight-pressed-through" else ""
        refreshStage(pressedThrough)
        return state
    }

    private fun onReset(): WeightResult {
        state = WeightResult(
            pressDepth = 0,
            paperThickness = 0,
            reliefHeight = 0,
            pressedThrough = false,
            advisedDepth = 0,
        )
        configured = false
        stage = WeightStage.Empty
        reasonCode = 0
        lastMark = WeightMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(through: Boolean) {
        if (stage == WeightStage.Failed) return
        stage = when {
            !configured -> WeightStage.Empty
            through -> WeightStage.Degraded
            else -> WeightStage.Ready
        }
    }

    companion object {
        /** 压穿分子：纸厚 × 3 / 5。 */
        const val THROUGH_NUM = 3

        /** 压穿分母：纸厚 × 3 / 5。 */
        const val THROUGH_DEN = 5

        const val CODE_INVALID_INPUT = 1

        const val CODE_OVER_PRESS = 2
    }
}
