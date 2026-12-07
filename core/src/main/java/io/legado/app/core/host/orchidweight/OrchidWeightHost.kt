package io.legado.app.core.host.orchidweight

/**
 * 兰叶压深测算状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：压深、纸厚 ≥0 合法，负值落 Failed；压深为 0 或纸厚为 0 落 Empty；
 * 凸高余量 = 纸厚 − 压深（整数差）；压穿线 = 纸厚 × 3 / 5（整数商，纸厚非零先拦）；
 * 压深严格大于压穿线判压穿并落 Degraded，等于边界不穿；建议压深 = 压穿线。
 * nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class OrchidWeightHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: WeightResult = WeightResult(
        pressDepth = 0,
        paperThick = 0,
        raisedHeight = 0,
        pierce = false,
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
    var stats: OrchidWeightStats = OrchidWeightStats.Empty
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
        if (e.pressDepth < 0 || e.paperThick < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WeightMark.INVALID
            lastHint = "orchidweight-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = WeightStage.Failed
            return state
        }
        if (e.pressDepth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.DEPTH_ZERO
            lastHint = "orchidweight-depth-zero"
            reasonCode = 0
            state = WeightResult(
                pressDepth = 0,
                paperThick = e.paperThick,
                raisedHeight = 0,
                pierce = false,
                advisedDepth = 0,
            )
            configured = true
            stage = WeightStage.Empty
            return state
        }
        if (e.paperThick == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.THICK_ZERO
            lastHint = "orchidweight-thick-zero"
            reasonCode = 0
            state = WeightResult(
                pressDepth = e.pressDepth,
                paperThick = 0,
                raisedHeight = 0,
                pierce = false,
                advisedDepth = 0,
            )
            configured = true
            stage = WeightStage.Empty
            return state
        }
        val raisedHeight = e.paperThick - e.pressDepth
        val pierceLimit = e.paperThick * PIERCE_NUMERATOR / PIERCE_DENOMINATOR
        val pierce = e.pressDepth > pierceLimit
        state = WeightResult(
            pressDepth = e.pressDepth,
            paperThick = e.paperThick,
            raisedHeight = raisedHeight,
            pierce = pierce,
            advisedDepth = pierceLimit,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            pierceCount = stats.pierceCount + if (pierce) 1 else 0,
            depthTotal = stats.depthTotal + e.pressDepth,
            thickTotal = stats.thickTotal + e.paperThick,
        )
        lastMark = if (pierce) WeightMark.PIERCE else WeightMark.READY
        lastHint = if (pierce) "orchidweight-pierce" else ""
        refreshStage(pierce)
        return state
    }

    private fun onReset(): WeightResult {
        state = WeightResult(
            pressDepth = 0,
            paperThick = 0,
            raisedHeight = 0,
            pierce = false,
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
    private fun refreshStage(pierce: Boolean) {
        if (stage == WeightStage.Failed) return
        stage = when {
            !configured -> WeightStage.Empty
            pierce -> WeightStage.Degraded
            else -> WeightStage.Ready
        }
    }

    companion object {
        /** 压穿线分子：纸厚的五分之三为安全压深。 */
        const val PIERCE_NUMERATOR = 3

        /** 压穿线分母：纸厚的五分之三为安全压深。 */
        const val PIERCE_DENOMINATOR = 5

        const val CODE_INVALID_INPUT = 1
    }
}
