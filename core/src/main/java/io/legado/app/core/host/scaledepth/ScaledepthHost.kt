package io.legado.app.core.host.scaledepth

/**
 * 鳞纹压深评估迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径（整数几何）：
 * - 先判负值落 Failed，再判压深或鳞厚为零落 Empty；
 * - 压深 > 鳞厚判压穿，落 Failed；百分比与余量除法前先判鳞厚非零；
 * - 压深 > 鳞厚 3/4 判过深，建议压深回收到鳞厚 3/4，落 Degraded；
 * - 四态 Ready / Degraded / Empty / Failed，Failed 一旦落定不被常规事件覆盖。
 */
class ScaledepthHost {

    /** 当前评估结果（不可变，外部只读）。 */
    var state: DepthResult = DepthResult(
        pressDepth = 0,
        scaleThickness = 0,
        reliefHeight = 0,
        margin = 0,
        percent = 0,
        tooDeep = false,
        suggestedDepth = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: DepthStage = DepthStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DepthMark = DepthMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ScaledepthStats = ScaledepthStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: DepthEvent): DepthResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DepthEvent.Measure -> onMeasure(event)
            DepthEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(e: DepthEvent.Measure): DepthResult {
        if (e.pressDepth < 0 || e.scaleThickness < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = DepthMark.INVALID
            lastHint = "invalid-depth-input"
            reasonCode = CODE_INVALID_INPUT
            stage = DepthStage.Failed
            return state
        }
        if (e.pressDepth == 0) {
            return markEmpty(
                mark = DepthMark.DEPTH_ZERO,
                hint = "depth-zero",
                depth = e.pressDepth,
                thickness = e.scaleThickness,
            )
        }
        if (e.scaleThickness == 0) {
            return markEmpty(
                mark = DepthMark.THICK_ZERO,
                hint = "thick-zero",
                depth = e.pressDepth,
                thickness = e.scaleThickness,
            )
        }
        if (e.pressDepth > e.scaleThickness) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = DepthMark.THROUGH
            lastHint = "depth-press-through"
            reasonCode = CODE_PRESS_THROUGH
            stage = DepthStage.Failed
            return state
        }
        val reliefHeight = e.pressDepth
        val margin = e.scaleThickness - e.pressDepth
        val percent = (e.pressDepth.toLong() * 100 / e.scaleThickness).toInt()
        val threshold = (e.scaleThickness.toLong() * TOO_DEEP_NUM / TOO_DEEP_DEN).toInt()
        val tooDeep = e.pressDepth > threshold
        val suggestedDepth = if (tooDeep) threshold else e.pressDepth
        state = DepthResult(
            pressDepth = e.pressDepth,
            scaleThickness = e.scaleThickness,
            reliefHeight = reliefHeight,
            margin = margin,
            percent = percent,
            tooDeep = tooDeep,
            suggestedDepth = suggestedDepth,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            deepCount = stats.deepCount + if (tooDeep) 1 else 0,
            depthTotal = stats.depthTotal + e.pressDepth,
            thicknessTotal = stats.thicknessTotal + e.scaleThickness,
        )
        lastMark = if (tooDeep) DepthMark.TOO_DEEP else DepthMark.READY
        lastHint = if (tooDeep) "depth-too-deep" else ""
        refreshStage(tooDeep)
        return state
    }

    private fun markEmpty(mark: DepthMark, hint: String, depth: Int, thickness: Int): DepthResult {
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
        lastMark = mark
        lastHint = hint
        reasonCode = 0
        state = DepthResult(
            pressDepth = depth,
            scaleThickness = thickness,
            reliefHeight = 0,
            margin = 0,
            percent = 0,
            tooDeep = false,
            suggestedDepth = 0,
        )
        configured = true
        stage = DepthStage.Empty
        return state
    }

    private fun onReset(): DepthResult {
        state = DepthResult(
            pressDepth = 0,
            scaleThickness = 0,
            reliefHeight = 0,
            margin = 0,
            percent = 0,
            tooDeep = false,
            suggestedDepth = 0,
        )
        configured = false
        stage = DepthStage.Empty
        reasonCode = 0
        lastMark = DepthMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(tooDeep: Boolean) {
        if (stage == DepthStage.Failed) return
        stage = when {
            !configured -> DepthStage.Empty
            tooDeep -> DepthStage.Degraded
            else -> DepthStage.Ready
        }
    }

    companion object {
        /** 非法入参原因码。 */
        const val CODE_INVALID_INPUT = 1

        /** 压穿鳞厚原因码。 */
        const val CODE_PRESS_THROUGH = 2

        /** 过深比例分子：压深 > 鳞厚 × 3/4 判过深。 */
        const val TOO_DEEP_NUM = 3

        /** 过深比例分母。 */
        const val TOO_DEEP_DEN = 4
    }
}
