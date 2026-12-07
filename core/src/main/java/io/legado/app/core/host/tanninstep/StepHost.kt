package io.legado.app.core.host.tanninstep

// Host 层：校验入参 → 落阶 → 算进度 → 打包结果。
// 约定：浓度比较一律先过有限性与非负校验；阶目目录只读复用 StepStage。

/** 鞣制分阶主机；无外部状态，同入参重复调用结果一致（幂等）。 */
class StepHost {

    /**
     * 校验入参。
     * 先查 NaN：NaN 比较恒为假，会让落阶静默走错阶；再查负值；
     * 浓度上限在落阶函数内按末阶收纳，不单列越界码。
     */
    fun validate(input: StepInput): StepCode {
        if (!input.concentrationGL.isFinite()) return StepCode.CONCENTRATION_NAN
        if (!input.elapsedHours.isFinite()) return StepCode.HOURS_NAN
        if (input.concentrationGL < 0.0) return StepCode.CONCENTRATION_NEGATIVE
        if (input.elapsedHours < 0.0) return StepCode.HOURS_NEGATIVE
        return StepCode.OK
    }

    /** 错误码固定注记，便于留档比对。 */
    fun noteFor(code: StepCode): String = when (code) {
        StepCode.OK -> "浓度与工时齐备，按高阶归属规则落阶。"
        StepCode.CONCENTRATION_NAN -> "浓度非有限数，落阶中止。"
        StepCode.HOURS_NAN -> "工时非有限数，进度中止。"
        StepCode.CONCENTRATION_NEGATIVE -> "浓度为负，化学上不成立，按残缺样本留档。"
        StepCode.HOURS_NEGATIVE -> "工时为负，时序上不成立，按残缺样本留档。"
    }

    /** 对外暴露阶目目录：返回五阶的码、名称、工时与浓度区间，供目录页与校验复用。 */
    fun catalog(): List<Triple<StepStage, Double, Double>> = StepStage.values().map { stage ->
        val idx = StepStage.values().indexOf(stage)
        Triple(stage, StepMath.lowerBoundOf(idx), StepMath.upperBoundOf(idx))
    }

    /**
     * 单样本落阶并估算进度。
     * 非法样本走 invalid 工厂；合法样本按浓度取阶，进度与余量从阶目时长折算。
     */
    fun evaluate(input: StepInput): StepModel {
        val code = validate(input)
        if (code != StepCode.OK) {
            return StepModel.invalid(input, code, noteFor(code))
        }
        val index = StepMath.stageIndex(input.concentrationGL)
        val stage = StepMath.stageOf(index)
        val lower = StepMath.lowerBoundOf(index)
        val upper = StepMath.upperBoundOf(index)
        val progress = StepMath.progress(input.elapsedHours, stage.durationHours)
        val remaining = StepMath.remaining(input.elapsedHours, stage.durationHours)
        return StepModel.valid(
            input,
            stage,
            lower,
            upper,
            progress,
            remaining,
            noteFor(StepCode.OK)
        )
    }

    /** 批量落阶：保持入参顺序，残缺样本带码保留。 */
    fun batchEvaluate(inputs: List<StepInput>): List<StepModel> =
        inputs.map { evaluate(it) }

    /** 只取落阶有效的样本。 */
    fun validOnly(models: List<StepModel>): List<StepModel> =
        models.filter { it.usable }

    /** 只取残缺样本，供复盘。 */
    fun invalidOnly(models: List<StepModel>): List<StepModel> =
        models.filter { !it.usable }

    /** 是否临界样本：浓度压在四条边界之一；归属仍按高阶规则，此处只做标记。 */
    fun isOnBoundary(model: StepModel): Boolean =
        model.usable && StepMath.onBoundary(model.input.concentrationGL)

    /** 同阶判定：两样本落到同一阶目即视为同阶，用于工序分组核对。 */
    fun sameStage(a: StepModel, b: StepModel): Boolean =
        a.usable && b.usable && a.stage == b.stage

    /** 进度分档：未开工 / 进行中 / 将成 / 已足；阈值取作坊巡检经验分界。 */
    fun progressBand(model: StepModel): String = when {
        !model.usable -> "存疑"
        model.progress <= 0.0 -> "未开工"
        model.progress < 0.5 -> "进行中"
        model.progress < 1.0 -> "将成"
        else -> "已足"
    }

    /** 阶内是否超时：进度夹到 1 但剩余为 0；仅对有效样本判定。 */
    fun isOvertime(model: StepModel): Boolean =
        model.usable && model.input.elapsedHours > model.stage.durationHours

    /** 临界边界清单：返回四条边界值及其归属高阶名，文案与规则注释一致。 */
    fun boundaryLegend(): List<Pair<Double, String>> = listOf(
        StepConstants.BOUNDARY_1 to StepStage.DEHAIRING.title,
        StepConstants.BOUNDARY_2 to StepStage.LIMING.title,
        StepConstants.BOUNDARY_3 to StepStage.TANNING.title,
        StepConstants.BOUNDARY_4 to StepStage.FINISHING.title
    )
}
