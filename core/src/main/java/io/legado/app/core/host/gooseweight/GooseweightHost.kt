package io.legado.app.core.host.gooseweight

/**
 * 雁阵纹压印·压深纸厚主机（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：
 * 1. 压深、纸厚任一为负先落 Failed；纸厚为零落 Empty（无承印参照）。
 * 2. 压穿判据：压深严格大于临界深度；临界深度 = 纸厚 × 3 / 5，纸厚已先判零。
 * 3. 背面凸高 = 压深 × 2 / 3，整数商；压穿时建议压深取临界深度，下限一像素。
 * 4. 纯 JVM，无平台依赖与协程；nowMs 仅入参透传；包间互不 import。
 */
class GooseweightHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: WeightResult = WeightResult(
        pressDepth = 0,
        paperThickness = 0,
        convexHeight = 0,
        pierced = false,
        thresholdDepth = 0,
        suggestedPressDepth = 0,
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
    var stats: GooseweightStats = GooseweightStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；压穿判定只在本宿主管，壳层不直改测算结果。 */
    fun dispatch(event: WeightEvent): WeightResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.Press -> onPress(event)
            WeightEvent.Reset -> onReset()
        }
    }

    private fun onPress(e: WeightEvent.Press): WeightResult {
        if (e.pressDepth < 0 || e.paperThickness < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WeightMark.INVALID
            lastHint = "gooseweight-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = WeightStage.Failed
            return state
        }
        if (e.paperThickness == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.PAPER_ZERO
            lastHint = "gooseweight-paper-zero"
            reasonCode = 0
            state = WeightResult(
                pressDepth = e.pressDepth,
                paperThickness = 0,
                convexHeight = 0,
                pierced = false,
                thresholdDepth = 0,
                suggestedPressDepth = 0,
            )
            configured = true
            stage = WeightStage.Empty
            return state
        }

        val thresholdDepth = e.paperThickness * PIERCE_NUMERATOR / PIERCE_DENOMINATOR
        val pierced = e.pressDepth > thresholdDepth
        val convexHeight = e.pressDepth * CONVEX_NUMERATOR / CONVEX_DENOMINATOR
        val suggestedRaw = if (pierced) thresholdDepth else e.pressDepth
        val suggestedPressDepth = if (pierced) {
            if (suggestedRaw < SUGGEST_FLOOR) SUGGEST_FLOOR else suggestedRaw
        } else {
            suggestedRaw
        }

        state = WeightResult(
            pressDepth = e.pressDepth,
            paperThickness = e.paperThickness,
            convexHeight = convexHeight,
            pierced = pierced,
            thresholdDepth = thresholdDepth,
            suggestedPressDepth = suggestedPressDepth,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            pierceCount = stats.pierceCount + if (pierced) 1 else 0,
            depthTotal = stats.depthTotal + e.pressDepth,
            paperTotal = stats.paperTotal + e.paperThickness,
        )
        lastMark = if (pierced) WeightMark.PIERCE else WeightMark.READY
        lastHint = if (pierced) "gooseweight-pierce" else ""
        refreshStage(pierced)
        return state
    }

    private fun onReset(): WeightResult {
        state = WeightResult(
            pressDepth = 0,
            paperThickness = 0,
            convexHeight = 0,
            pierced = false,
            thresholdDepth = 0,
            suggestedPressDepth = 0,
        )
        configured = false
        stage = WeightStage.Empty
        reasonCode = 0
        lastMark = WeightMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(pierce: Boolean) {
        if (stage == WeightStage.Failed) return
        stage = when {
            !configured -> WeightStage.Empty
            pierce -> WeightStage.Degraded
            else -> WeightStage.Ready
        }
    }

    companion object {
        /** 压穿临界分子：纸厚 × 3。 */
        const val PIERCE_NUMERATOR = 3

        /** 压穿临界分母：纸厚 / 5。 */
        const val PIERCE_DENOMINATOR = 5

        /** 凸高分子：压深 × 2。 */
        const val CONVEX_NUMERATOR = 2

        /** 凸高分母：压深 / 3。 */
        const val CONVEX_DENOMINATOR = 3

        /** 建议压深下限：临界深度过薄时也至少保留一像素压痕。 */
        const val SUGGEST_FLOOR = 1

        const val CODE_INVALID_INPUT = 1
    }
}
