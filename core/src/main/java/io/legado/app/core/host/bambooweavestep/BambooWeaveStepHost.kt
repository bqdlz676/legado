package io.legado.app.core.host.bambooweavestep

/**
 * 编帮分阶宿主。
 * 纯函数口径：非法帮高返回 UNKNOWN 兜底对象，绝不抛异常；边界归属写死为左闭右开。
 */
object BambooWeaveStepHost {

    // 有限值排查：NaN/Infinity 进比较会全部落空，先单列 201，避免误判成越界。
    private fun isFinite(v: Double): Boolean = v.isFinite()

    // 帮高校验：先有限性，再卡 (0, 30]；返回错误码，0 表示通过。
    private fun checkHeight(v: Double): Int = when {
        !isFinite(v) -> STEP_ERR_NONFINITE
        v <= StepBoundary.HEIGHT_MIN || v > StepBoundary.HEIGHT_MAX -> STEP_ERR_RANGE
        else -> STEP_OK
    }

    /**
     * 落阶判定。
     * 边界归属：左闭右开 [Bn, Bn+1)，恰在边界值上归高阶。
     * 理由：工艺上帮高达到该道线即转入下一工序，若边界归低阶，会在临界高度少编一道帮、
     * 帮壁留缝；故等于 B1/B2/B3/B4 时分别计入编底/起帮/收口/上提手。
     */
    internal fun stageOf(height: Double): WeaveStage = when {
        height < StepBoundary.B1 -> WeaveStage.SPLIT_STRIP
        height < StepBoundary.B2 -> WeaveStage.WEAVE_BASE
        height < StepBoundary.B3 -> WeaveStage.RAISE_SIDE
        height < StepBoundary.B4 -> WeaveStage.CLOSE_RIM
        else -> WeaveStage.ADD_HANDLE
    }

    // 档位文字：标明该阶对应的帮高区间，左闭右开与落阶口径一致。
    private fun bandOf(stage: WeaveStage): String = when (stage) {
        WeaveStage.SPLIT_STRIP -> "[0, ${StepBoundary.B1})"
        WeaveStage.WEAVE_BASE -> "[${StepBoundary.B1}, ${StepBoundary.B2})"
        WeaveStage.RAISE_SIDE -> "[${StepBoundary.B2}, ${StepBoundary.B3})"
        WeaveStage.CLOSE_RIM -> "[${StepBoundary.B3}, ${StepBoundary.B4})"
        WeaveStage.ADD_HANDLE -> "[${StepBoundary.B4}, +∞)"
        WeaveStage.UNKNOWN -> "—"
    }

    // 错误码备注：供结果落字段，不依赖上层翻码表。
    private fun noteFor(code: Int): String = when (code) {
        STEP_ERR_NONFINITE -> "帮高含 NaN 或无穷大"
        STEP_ERR_RANGE -> "帮高越界（0–${StepBoundary.HEIGHT_MAX} cm）"
        else -> "落阶完成"
    }

    /** 主入口：按帮高判定工序；非法入参返回 UNKNOWN 与错误码。 */
    fun classify(input: BambooWeaveStepInput): BambooWeaveStepResult {
        val code = checkHeight(input.sideHeight)
        if (code != STEP_OK) {
            // 非法入参不做落阶：stage 置 UNKNOWN、阶号 0，档位留空，调用方按 code 分流。
            return BambooWeaveStepResult(WeaveStage.UNKNOWN, 0, bandOf(WeaveStage.UNKNOWN), code, noteFor(code))
        }
        val stage = stageOf(input.sideHeight)
        return BambooWeaveStepResult(stage, stage.index, bandOf(stage), STEP_OK, noteFor(STEP_OK))
    }

    // 便捷重载：数值直接入参。
    fun classify(sideHeight: Double): BambooWeaveStepResult =
        classify(BambooWeaveStepInput(sideHeight))

    /**
     * 下一工序：按阶号顺推一道；已到上提手则保持上提手，UNKNOWN 不动。
     * 适用：流程推进提示，不回改已编工序。
     */
    fun nextStage(stage: WeaveStage): WeaveStage = when (stage) {
        WeaveStage.SPLIT_STRIP -> WeaveStage.WEAVE_BASE
        WeaveStage.WEAVE_BASE -> WeaveStage.RAISE_SIDE
        WeaveStage.RAISE_SIDE -> WeaveStage.CLOSE_RIM
        WeaveStage.CLOSE_RIM -> WeaveStage.ADD_HANDLE
        WeaveStage.ADD_HANDLE -> WeaveStage.ADD_HANDLE
        WeaveStage.UNKNOWN -> WeaveStage.UNKNOWN
    }

    /** 上一工序：逆推一道；破篾及之前保持破篾，UNKNOWN 不动。 */
    fun previousStage(stage: WeaveStage): WeaveStage = when (stage) {
        WeaveStage.WEAVE_BASE -> WeaveStage.SPLIT_STRIP
        WeaveStage.RAISE_SIDE -> WeaveStage.WEAVE_BASE
        WeaveStage.CLOSE_RIM -> WeaveStage.RAISE_SIDE
        WeaveStage.ADD_HANDLE -> WeaveStage.CLOSE_RIM
        WeaveStage.SPLIT_STRIP -> WeaveStage.SPLIT_STRIP
        WeaveStage.UNKNOWN -> WeaveStage.UNKNOWN
    }

    // 工序注记按枚举直取；查不到回 Unknown 注记，保证永远返回确定对象。
    fun hintOf(stage: WeaveStage): StepHint = when (stage) {
        WeaveStage.SPLIT_STRIP -> StepHint.HINT_SPLIT
        WeaveStage.WEAVE_BASE -> StepHint.HINT_BASE
        WeaveStage.RAISE_SIDE -> StepHint.HINT_RAISE
        WeaveStage.CLOSE_RIM -> StepHint.HINT_RIM
        WeaveStage.ADD_HANDLE -> StepHint.HINT_HANDLE
        WeaveStage.UNKNOWN -> StepHint.HINT_UNKNOWN
    }

    // 各阶下边界：与落阶表一一对应，改边界须两处同改，避免明细与判定脱节。
    private fun lowerOf(stage: WeaveStage): Double = when (stage) {
        WeaveStage.SPLIT_STRIP -> StepBoundary.HEIGHT_MIN
        WeaveStage.WEAVE_BASE -> StepBoundary.B1
        WeaveStage.RAISE_SIDE -> StepBoundary.B2
        WeaveStage.CLOSE_RIM -> StepBoundary.B3
        WeaveStage.ADD_HANDLE -> StepBoundary.B4
        WeaveStage.UNKNOWN -> 0.0
    }

    // 各阶上边界：上提手阶无上界，用 HEIGHT_MAX 作报表口径的截尾。
    private fun upperOf(stage: WeaveStage): Double = when (stage) {
        WeaveStage.SPLIT_STRIP -> StepBoundary.B1
        WeaveStage.WEAVE_BASE -> StepBoundary.B2
        WeaveStage.RAISE_SIDE -> StepBoundary.B3
        WeaveStage.CLOSE_RIM -> StepBoundary.B4
        WeaveStage.ADD_HANDLE -> StepBoundary.HEIGHT_MAX
        WeaveStage.UNKNOWN -> 0.0
    }

    /**
     * 分阶明细：档位上下界、档宽、距下一阶余量。
     * 非法高度返回零值明细；档宽=上界-下界，下界为常量不存在除零。
     */
    fun detailOf(height: Double): StepDetail {
        if (checkHeight(height) != STEP_OK) {
            return StepDetail(height, 0.0, 0.0, 0.0, 0.0, false)
        }
        val stage = stageOf(height)
        val lower = lowerOf(stage)
        val upper = upperOf(stage)
        val atBoundary = arrayOf(StepBoundary.B1, StepBoundary.B2, StepBoundary.B3, StepBoundary.B4)
            .any { kotlin.math.abs(height - it) <= StepBoundary.EPS }
        return StepDetail(
            height = height,
            lowerBoundary = lower,
            upperBoundary = upper,
            bandWidth = upper - lower,
            distanceToNext = upper - height,
            atBoundary = atBoundary
        )
    }

    /** 相邻工序流转记录：阶号增大为顺次，减小为回跳，同阶视为原地。 */
    fun transitionOf(from: WeaveStage, to: WeaveStage): StepTransition {
        val forward = to.index > from.index
        val backward = to.index < from.index
        return StepTransition(from = from, to = to, forward = forward, backward = backward)
    }

    /**
     * 工序顺序体检：扫描相邻结果，回跳记为 backward。
     * UNKNOWN 不参与顺次判断，避免非法样本拉低顺次率；空表返回空流转表。
     */
    fun sequenceCheck(results: List<BambooWeaveStepResult>): List<StepTransition> {
        val valid = results.filter { it.stage != WeaveStage.UNKNOWN }
        val out = mutableListOf<StepTransition>()
        for (i in 1 until valid.size) {
            out.add(transitionOf(valid[i - 1].stage, valid[i].stage))
        }
        return out
    }

    // 四道边界原值直取：供明细与报表核对，不散落到调用方写字面量。
    fun boundaryList(): List<Double> =
        listOf(StepBoundary.B1, StepBoundary.B2, StepBoundary.B3, StepBoundary.B4)

    // 工序中文名直取：枚举 label 已维护，此处只做透传，避免上层 when 一遍。
    fun labelOf(stage: WeaveStage): String = stage.label

    // 是否允许顺次推进：仅相邻一阶可直接跨档，跳两阶视为漏工序，排产需补做。
    fun canAdvance(from: WeaveStage, to: WeaveStage): Boolean =
        to.index - from.index == 1

    // 工序整注记：中文名加工时与用料要点，一行落报表，不再由上层拼三段文字。
    fun describe(stage: WeaveStage): String {
        val hint = hintOf(stage)
        return "${stage.label}｜参考工时 ${hint.laborMin} 分钟｜${hint.materialNote}"
    }

    // 边界总数：四道边界常量直出，供表单元数据与文档核对。
    fun boundaryCount(): Int = boundaryList().size

    // 工序总数：五道真实工序（不含 UNKNOWN），供流程进度分母使用。
    fun stageCount(): Int = WeaveStage.values().count { it != WeaveStage.UNKNOWN }

    // 工序阶号直取：UNKNOWN 回 0，与结果对象 stageIndex 口径一致。
    fun indexOf(stage: WeaveStage): Int = stage.index
}
