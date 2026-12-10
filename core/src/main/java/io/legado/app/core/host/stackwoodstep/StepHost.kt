package io.legado.app.core.host.stackwoodstep

/**
 * 焖烧分阶判定宿主：按窑温落五阶。
 * 边界归属写死为「归高阶」：温度达到边界值即划入更高一阶。
 * 理由：窑工见温即转，临界态按已经升温处理；边界值只归一阶，避免同一读数在相邻两档重复占档。
 */
class StepHost {

    /**
     * 主入口：单温度落阶。
     * 适用条件：温度为窑膛内实测摄氏度读数；读数异常（NaN、低于绝对零度）返回兜底阶并带错误码。
     */
    fun classify(temperatureC: Double): StepResult {
        // NaN 先拦：NaN 与任何数比较都为 false，不拦会误落到最低阶。
        if (isNotANumber(temperatureC)) {
            return StepResult(
                status = StepCode.ERR_NAN,
                stage = StepStage.PREP,
                tierLabel = "温度读数缺失",
                temperatureC = temperatureC,
                nextThresholdC = StepBoundary.B1,
                message = "温度为 NaN，无法落阶",
            )
        }

        // 无穷大无法比较温区，按非有限读数拒回，不落末档。
        if (temperatureC.isInfinite()) {
            return StepResult(
                status = StepCode.ERR_INFINITE,
                stage = StepStage.PREP,
                tierLabel = "读数越物理上限",
                temperatureC = temperatureC,
                nextThresholdC = StepBoundary.B1,
                message = "窑温为无穷大，无法落阶",
            )
        }

        // 低于绝对零度属于仪表故障，单独给码，不按低温备柴处理。
        if (temperatureC < StepBoundary.ABS_ZERO) {
            return StepResult(
                status = StepCode.ERR_ABS_ZERO,
                stage = StepStage.PREP,
                tierLabel = "读数越物理下限",
                temperatureC = temperatureC,
                nextThresholdC = StepBoundary.B1,
                message = "温度低于绝对零度 ${StepBoundary.ABS_ZERO}℃",
            )
        }

        val stage = stageOf(temperatureC)
        return StepResult(
            status = StepCode.OK,
            stage = stage,
            tierLabel = tierLabel(stage),
            temperatureC = temperatureC,
            nextThresholdC = thresholdOf(stage),
            message = "落阶：${stage.label}",
        )
    }

    /**
     * 阶序判定：四档边界自上而下或自下而上比较均可，这里沿升温方向逐段落档。
     * 每段均为「含下界、不含上界」，边界值由此归入高阶段。
     */
    private fun stageOf(temperatureC: Double): StepStage {
        return when {
            temperatureC < StepBoundary.B1 -> StepStage.PREP
            temperatureC < StepBoundary.B2 -> StepStage.LOAD
            temperatureC < StepBoundary.B3 -> StepStage.IGNITE
            temperatureC < StepBoundary.B4 -> StepStage.SMOTHER
            else -> StepStage.EXTRACT
        }
    }

    /** 各阶对应的温度档文字，便于注记直读，不参与判定。 */
    private fun tierLabel(stage: StepStage): String {
        return when (stage) {
            StepStage.PREP -> "常温段（低于 40℃）"
            StepStage.LOAD -> "烘膛段（40℃ 至 150℃）"
            StepStage.IGNITE -> "起火段（150℃ 至 350℃）"
            StepStage.SMOTHER -> "焖烧段（350℃ 至 550℃）"
            StepStage.EXTRACT -> "成炭段（550℃ 及以上）"
        }
    }

    /** 各阶距下一阶的边界温度；末阶无下一阶，返回 0 并在 message 中说明。 */
    private fun thresholdOf(stage: StepStage): Double {
        return when (stage) {
            StepStage.PREP -> StepBoundary.B1
            StepStage.LOAD -> StepBoundary.B2
            StepStage.IGNITE -> StepBoundary.B3
            StepStage.SMOTHER -> StepBoundary.B4
            StepStage.EXTRACT -> 0.0
        }
    }

    /** 批量落阶：逐条调用单条判定，保证批量与单条口径一致（幂等：同温度同结果）。 */
    fun classifyAll(temperatures: List<Double>): List<StepResult> {
        return temperatures.map { classify(it) }
    }

    /** 推断当前阶与下一阶之间的升温差；末阶返回 0。 */
    fun gapToNext(result: StepResult): Double {
        if (result.stage == StepStage.EXTRACT) {
            return 0.0
        }
        val threshold = thresholdOf(result.stage)
        val gap = threshold - result.temperatureC
        // 差值为负说明读数已越过边界，理论上由落阶逻辑规避；这里钳到 0 兜底。
        return if (gap > 0.0) gap else 0.0
    }

    /** 阶序编号：供比较推进程度，末阶序为 4。 */
    fun stageOrder(result: StepResult): Int {
        return result.stage.order
    }

    /** 是否已推进到指定阶或更后：按阶序比较，温度异常的结果视为未推进。 */
    fun isAtLeast(result: StepResult, target: StepStage): Boolean {
        if (result.status != StepCode.OK) return false
        return result.stage.order >= target.order
    }

    /** 下一阶：末阶返回备柴之外的空态由调用方判；这里返回阶序紧邻的下一阶。 */
    fun nextStage(result: StepResult): StepStage? {
        val next = StepStage.values().getOrNull(result.stage.order + 1)
        return next
    }

    /** 同一温度重复落阶结果一致：幂等校验入口，两次 classify 应得到同阶。 */
    fun classifyTwice(temperatureC: Double): Boolean {
        return classify(temperatureC).stage == classify(temperatureC).stage
    }

    /** 注记直读串：阶名、温度档与距下一阶温差合并成一行说明。 */
    fun describe(result: StepResult): String {
        val gap = gapToNext(result)
        return if (result.stage == StepStage.EXTRACT) {
            "${result.stage.label}（${result.tierLabel}），已到末阶"
        } else {
            "${result.stage.label}（${result.tierLabel}），距下一阶 ${gap}℃"
        }
    }

    /** 温度是否落在两阶边界上：用于复核等值归属是否按归高阶执行。 */
    fun isOnBoundary(temperatureC: Double): Boolean {
        return temperatureC == StepBoundary.B1 ||
            temperatureC == StepBoundary.B2 ||
            temperatureC == StepBoundary.B3 ||
            temperatureC == StepBoundary.B4
    }

    /** NaN 识别：利用 NaN 不等于自身的性质，不引入平台数学依赖。 */
    private fun isNotANumber(value: Double): Boolean {
        return value != value
    }
}
