package io.legado.app.core.host.grainblank

/**
 * 空态排查迁移器（纯 JVM，可单测；全程整数）。
 *
 * 判定口径：
 * - 先判时刻合法性，负时刻落 Failed，不抛异常；
 * - 纸厚非正优先判为纸厚非法空态；其次压力为零；再次波长为零；
 * - 负波长、负压力属非法入参落 Failed；三种空态各给稳定文案键与处置建议；
 * - 四态 Ready / Degraded(预留) / Empty / Failed。
 */
class GrainblankHost {

    /** 初始占位面孔：未排查。 */
    var state: GrainblankFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GrainblankStage = GrainblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GrainblankMark = GrainblankMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GrainblankStats = GrainblankStats.Empty
        private set

    /** 是否完成过至少一次排查。 */
    private var inspectedOnce: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；空态口径只在本宿主管，壳层不直改面孔。 */
    fun dispatch(event: GrainblankEvent): GrainblankFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GrainblankEvent.Inspect -> onInspect(event.wavelength, event.pressure, event.thickness, event.nowMs)
            GrainblankEvent.Reset -> onReset()
        }
    }

    /** 一次空态排查，装配对应面孔；参数校验与空态分区只此一处落笔，保证文案键与处置建议口径一致。 */
    fun inspect(wavelength: Int, pressure: Int, thickness: Int, nowMs: Long): GrainblankFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "inspect time is negative")
        }
        if (pressure < 0) {
            return markInvalid("negative-pressure", "pressure is negative")
        }
        if (wavelength < 0) {
            return markInvalid("negative-wavelength", "wavelength is negative")
        }
        inspectedOnce = true

        when {
            thickness <= 0 -> {
                state = face(
                    case = BlankCase.THICKNESS_ILLEGAL,
                    copyKey = "grainblank.thickness_illegal",
                    suggestion = "填写合法纸厚（微米，须为正整数）后重试",
                    actionable = false,
                )
                stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
                lastMark = GrainblankMark.EMPTY
                lastHint = "thickness-illegal"
                stage = GrainblankStage.Empty
            }
            pressure == 0 -> {
                state = face(
                    case = BlankCase.PRESSURE_ZERO,
                    copyKey = "grainblank.pressure_zero",
                    suggestion = "提高压纹压力至正值后重试",
                    actionable = true,
                )
                stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
                lastMark = GrainblankMark.EMPTY
                lastHint = "pressure-zero"
                stage = GrainblankStage.Empty
            }
            wavelength == 0 -> {
                state = face(
                    case = BlankCase.WAVELENGTH_ZERO,
                    copyKey = "grainblank.wavelength_zero",
                    suggestion = "增大纹理波长至正值后重试",
                    actionable = true,
                )
                stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
                lastMark = GrainblankMark.EMPTY
                lastHint = "wavelength-zero"
                stage = GrainblankStage.Empty
            }
            else -> {
                state = face(
                    case = BlankCase.NONE,
                    copyKey = "grainblank.ready",
                    suggestion = "参数齐备，可执行压纹装配",
                    actionable = true,
                )
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = GrainblankMark.READY
                lastHint = ""
                stage = GrainblankStage.Ready
            }
        }
        reason = ""
        return state
    }

    private fun onInspect(wavelength: Int, pressure: Int, thickness: Int, nowMs: Long): GrainblankFace =
        inspect(wavelength, pressure, thickness, nowMs)

    private fun face(case: BlankCase, copyKey: String, suggestion: String, actionable: Boolean): GrainblankFace =
        GrainblankFace(case = case, copyKey = copyKey, suggestion = suggestion, actionable = actionable)

    private fun markInvalid(hint: String, cause: String): GrainblankFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = GrainblankMark.INVALID
        lastHint = hint
        stage = GrainblankStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): GrainblankFace {
        state = emptyFace()
        inspectedOnce = false
        stage = GrainblankStage.Empty
        reason = ""
        lastMark = GrainblankMark.PLAIN
        lastHint = ""
        return state
    }

    private fun emptyFace(): GrainblankFace = GrainblankFace(
        case = BlankCase.NONE,
        copyKey = "",
        suggestion = "",
        actionable = false,
    )
}
