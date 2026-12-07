package io.legado.app.core.host.sealengravestep

/**
 * 刻印分阶宿主：纯函数式编排合规校验与刻深落阶。
 * 为什么不持有可变计算状态：同一规格重复判定必须落到同一工序，保证幂等可回放。
 * 留痕字段仅记录最近一次输入输出，供统计读取，不参与下一次判定。
 */
class SealengraveStepHost {

    /** 最近一次送入的规格；无记录时为 null。 */
    private var lastSpec: StepSpec? = null

    /** 最近一次密封结果；与 lastSpec 成对出现或同时缺省。 */
    private var lastResult: StepResult? = null

    /** 事件留痕序列：按发生顺序追加。 */
    private val events = mutableListOf<StepEvent>()

    /**
     * 主入口：校验 → 落阶 → 密封返回。
     * 任何越界都返回 Rejected，不抛异常；分阶分支覆盖全部合规刻深，无遗漏出口。
     */
    fun assign(spec: StepSpec): StepResult {
        lastSpec = spec
        events.add(StepEvent.SpecSet(spec))
        events.add(StepEvent.AssignRequested)

        val issue = validate(spec)
        val result = if (issue != null) {
            StepResult.Rejected(issue.code, issue.message)
        } else {
            StepResult.Assigned(assignmentOf(spec.depthMm))
        }

        lastResult = result
        events.add(StepEvent.ResultEmitted(result))
        return result
    }

    /** 读取最近一次结果；空态由调用方按密封态判断。 */
    fun lastResult(): StepResult? = lastResult

    /** 读取事件序列的快照副本，避免外部改写内部留痕。 */
    fun eventHistory(): List<StepEvent> = events.toList()

    /** 便捷判真：落阶态才算分阶落地。 */
    fun isAssigned(result: StepResult): Boolean = result is StepResult.Assigned

    /**
     * 校验顺序：先查 NaN，再查负深，再查超深，最后查硬度档。
     * 为什么 NaN 最先：Double 与 NaN 比较恒为 false，放到区间判断后会漏网。
     */
    private fun validate(spec: StepSpec): ValidationIssue? {
        if (spec.depthMm.isNaN()) {
            return ValidationIssue(StepErrorCode.DEPTH_NAN, "刻深为 NaN，无法归入工序区间")
        }
        if (spec.depthMm < STEP_DEPTH_MIN_MM) {
            return ValidationIssue(StepErrorCode.DEPTH_NEGATIVE, "刻深为负，落刀深度不可为负")
        }
        if (spec.depthMm > STEP_DEPTH_MAX_MM) {
            return ValidationIssue(StepErrorCode.DEPTH_OVERSIZE, "刻深穿石背，归报废口径")
        }
        if (spec.hardness < STEP_HARDNESS_MIN || spec.hardness > STEP_HARDNESS_MAX) {
            return ValidationIssue(StepErrorCode.HARDNESS_INVALID, "硬度档须在 1 至 5 之间")
        }
        return null
    }

    /** 校验问题内部载体：code 与 message 成对，解包后直接进 Rejected。 */
    private data class ValidationIssue(val code: StepErrorCode, val message: String)

    /**
     * 落阶规则（写死，不可配置）：区间左闭右开，边界值归入高阶（更深一阶）。
     * 为什么归高阶：刻深压到边界即视为上一道工序已完成，低阶不应把已完成工序吞回；
     * 例如 0.30mm 已是墨线落石之后，归上稿阶而非磨石阶。
     */
    private fun stageOf(depthMm: Double): CarveStage {
        return when {
            depthMm < STEP_BOUND_1 -> CarveStage.GRIND
            depthMm < STEP_BOUND_2 -> CarveStage.DRAFT
            depthMm < STEP_BOUND_3 -> CarveStage.PUNCH
            depthMm < STEP_BOUND_4 -> CarveStage.TRIM
            else -> CarveStage.IMPRESS
        }
    }

    /** 落阶结论组装：工序、序次、压界标记、区间注记与刻深原值。 */
    private fun assignmentOf(depthMm: Double): StepAssignment {
        val stage = stageOf(depthMm)
        return StepAssignment(
            stage = stage,
            stageIndex = stage.index,
            boundaryHit = hitsBoundary(depthMm),
            depthMm = depthMm,
            band = bandOf(stage)
        )
    }

    /**
     * 压界判定：刻深与四条边界任一条在容差内相等即记压界。
     * 适用条件：深度已通过合规校验；容差用于吸收浮点尾数，不改变边界归属。
     */
    private fun hitsBoundary(depthMm: Double): Boolean {
        return Math.abs(depthMm - STEP_BOUND_1) <= STEP_EPSILON ||
            Math.abs(depthMm - STEP_BOUND_2) <= STEP_EPSILON ||
            Math.abs(depthMm - STEP_BOUND_3) <= STEP_EPSILON ||
            Math.abs(depthMm - STEP_BOUND_4) <= STEP_EPSILON
    }

    /** 工序区间：左闭右开；末阶钤印闭上限，因为穿深已在校验层拦截。 */
    private fun bandOf(stage: CarveStage): StepBand {
        return when (stage) {
            CarveStage.GRIND -> StepBand(stage, STEP_DEPTH_MIN_MM, STEP_BOUND_1, stage.label)
            CarveStage.DRAFT -> StepBand(stage, STEP_BOUND_1, STEP_BOUND_2, stage.label)
            CarveStage.PUNCH -> StepBand(stage, STEP_BOUND_2, STEP_BOUND_3, stage.label)
            CarveStage.TRIM -> StepBand(stage, STEP_BOUND_3, STEP_BOUND_4, stage.label)
            CarveStage.IMPRESS -> StepBand(stage, STEP_BOUND_4, STEP_DEPTH_MAX_MM, stage.label)
        }
    }

    /** 工序进度：刻深占上限的比例，供流程条显示；上限为 4.0，已在校验层保证为正。 */
    fun progress(depthMm: Double): Double {
        if (STEP_DEPTH_MAX_MM <= 0.0) return 0.0
        return depthMm / STEP_DEPTH_MAX_MM
    }

    /** 结论人话描述：工序、刻深与区间，数值沿用结论对象，不另起口径。 */
    fun describe(assignment: StepAssignment): String {
        return "${assignment.stage.label}｜深${trim(assignment.depthMm)}mm｜" +
            "区间${trim(assignment.band.lowerMm)}–${trim(assignment.band.upperMm)}mm｜" +
            "序次${assignment.stageIndex}｜压界${assignment.boundaryHit}"
    }

    /** 小数修剪：保留两位显示，避免描述串挂着一长串浮点尾数。 */
    private fun trim(value: Double): String {
        val scaled = Math.round(value * 100.0) / 100.0
        return scaled.toString()
    }
}
