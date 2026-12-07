package io.legado.app.core.host.craneweight

/**
 * 鹤纹压印测算状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：压深、纸厚 ≥0 合法，负值落 Failed；压深为 0 或纸厚为 0 落 Empty；
 * 压穿判定 = 压深严格大于纸厚 × 3 / 5（整数商，分子先乘后除，避免先除丢精度）；
 * 凸高余量 = 纸厚 - 压深；建议压深取纸厚 × 3 / 5，合规时回写原压深。
 * nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class CraneWeightHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: CraneWeightResult = CraneWeightResult(
        pressDepth = 0,
        paperThickness = 0,
        bulgeHeight = 0,
        punctured = false,
        advisedDepth = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: CraneWeightStage = CraneWeightStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CraneWeightMark = CraneWeightMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CraneWeightStats = CraneWeightStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: CraneWeightEvent): CraneWeightResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CraneWeightEvent.Measure -> onMeasure(event)
            CraneWeightEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(e: CraneWeightEvent.Measure): CraneWeightResult {
        if (e.pressDepth < 0 || e.paperThickness < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = CraneWeightMark.INVALID
            lastHint = "craneweight-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = CraneWeightStage.Failed
            return state
        }
        if (e.paperThickness == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = CraneWeightMark.PAPER_ZERO
            lastHint = "craneweight-paper-zero"
            reasonCode = 0
            state = CraneWeightResult(
                pressDepth = e.pressDepth,
                paperThickness = 0,
                bulgeHeight = 0,
                punctured = false,
                advisedDepth = 0,
            )
            configured = true
            stage = CraneWeightStage.Empty
            return state
        }
        if (e.pressDepth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = CraneWeightMark.DEPTH_ZERO
            lastHint = "craneweight-depth-zero"
            reasonCode = 0
            state = CraneWeightResult(
                pressDepth = 0,
                paperThickness = e.paperThickness,
                bulgeHeight = e.paperThickness,
                punctured = false,
                advisedDepth = 0,
            )
            configured = true
            stage = CraneWeightStage.Empty
            return state
        }
        val depthLimit = e.paperThickness * PUNCTURE_NUM / PUNCTURE_DEN
        val punctured = e.pressDepth > depthLimit
        val bulgeHeight = e.paperThickness - e.pressDepth
        val advisedDepth = if (punctured) depthLimit else e.pressDepth
        state = CraneWeightResult(
            pressDepth = e.pressDepth,
            paperThickness = e.paperThickness,
            bulgeHeight = bulgeHeight,
            punctured = punctured,
            advisedDepth = advisedDepth,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            punctureCount = stats.punctureCount + if (punctured) 1 else 0,
            depthTotal = stats.depthTotal + e.pressDepth,
            paperTotal = stats.paperTotal + e.paperThickness,
        )
        lastMark = if (punctured) CraneWeightMark.PUNCTURED else CraneWeightMark.READY
        lastHint = if (punctured) "craneweight-puncture" else ""
        refreshStage(punctured)
        return state
    }

    private fun onReset(): CraneWeightResult {
        state = CraneWeightResult(
            pressDepth = 0,
            paperThickness = 0,
            bulgeHeight = 0,
            punctured = false,
            advisedDepth = 0,
        )
        configured = false
        stage = CraneWeightStage.Empty
        reasonCode = 0
        lastMark = CraneWeightMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(puncture: Boolean) {
        if (stage == CraneWeightStage.Failed) return
        stage = when {
            !configured -> CraneWeightStage.Empty
            puncture -> CraneWeightStage.Degraded
            else -> CraneWeightStage.Ready
        }
    }

    companion object {
        /** 压穿阈值分子：纸厚 × 分子 / 分母。 */
        const val PUNCTURE_NUM = 3

        /** 压穿阈值分母。 */
        const val PUNCTURE_DEN = 5

        const val CODE_INVALID_INPUT = 1
    }
}
