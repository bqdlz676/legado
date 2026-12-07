package io.legado.app.core.host.millroundstep

/**
 * 凿齿分阶 Host：齿深 → 工序阶次。
 *
 * 校验顺序：先有限值（NaN/无穷大拦截在前），再负值；合法齿深按五阶顺序落段。
 * 落段规则由 StepStage.contains 承担：下界含、上界不含，边界值归高阶。
 * 本类不抛异常，非法输入翻译成错误码与 null 阶次。
 */
class MillRoundStepHost {

    /**
     * 对一条齿深判定阶次。
     *
     * @return 恒为 StepResult；code=0 时 stage 非空。
     */
    fun classify(input: StepInput): StepResult {
        val issues = validate(input.toothDepthMm)
        if (issues.isNotEmpty()) {
            val code = when {
                input.toothDepthMm.isNaN() || input.toothDepthMm.isInfinite() ->
                    StepError.ERR_NON_FINITE
                else -> StepError.ERR_NEGATIVE
            }
            return fail(code, issues.joinToString("；"), input.toothDepthMm)
        }

        val depth = input.toothDepthMm
        val stage = StepStage.stageAt(depth)
        if (stage == null) {
            // 理论上最后一阶无上界，合法齿深必命中；此分支仅作防御，保证不返回 null 结果。
            return fail(StepError.ERR_NEGATIVE, "齿深未能落入任何工序阶", depth)
        }

        val boundaryHit = matchBoundary(depth)
        return StepResult(
            code = StepError.OK,
            stage = stage,
            depthMm = depth,
            message = "落入${stage.label}阶：${stage.craftNote}",
            boundaryHit = boundaryHit
        )
    }

    /**
     * 批量落阶：逐条判定，保留原始顺序；单条非法不影响其余条目。
     */
    fun classifyBatch(inputs: List<StepInput>): StepBatchSummary {
        val stages = inputs.map { classify(it) }
        val success = stages.count { it.code == StepError.OK }
        return StepBatchSummary(
            total = stages.size,
            success = success,
            errorCount = stages.size - success,
            stages = stages
        )
    }

    /**
     * 校验齿深，返回全部问题说明；空列表表示合法。
     * 先判有限值再判负值，问题逐条列出，便于上层一次性修正入参。
     */
    fun validate(depthMm: Double): List<String> {
        val issues = mutableListOf<String>()
        if (!depthMm.isFinite()) {
            issues.add("齿深非有限值")
        }
        if (depthMm.isFinite() && depthMm < StepConstants.DEPTH_MIN_MM) {
            issues.add("齿深不能为负")
        }
        return issues
    }

    /**
     * 检查齿深是否恰等于某档边界。
     * 命中时返回该边界值；用容差近似相等比较，避免浮点表示导致 1.0 写成 0.9999999 漏判。
     */
    private fun matchBoundary(depthMm: Double): Double? {
        val tolerance = StepConstants.BOUNDARY_TOLERANCE
        return StepStage.boundaries().firstOrNull { boundary ->
            kotlin.math.abs(depthMm - boundary) <= tolerance
        }
    }

    /** 统一组装失败结果：stage=null，message 写明原因。 */
    private fun fail(code: Int, message: String, depthMm: Double): StepResult {
        return StepResult(
            code = code,
            stage = null,
            depthMm = depthMm,
            message = message,
            boundaryHit = null
        )
    }

    /** 四档边界透出，供测试做等值归属核对。 */
    fun boundaries(): List<Double> = StepStage.boundaries()

    /** 结构化边界透出：每档边界带上下相邻阶。 */
    fun boundaryList(): List<StepBoundary> = StepStage.boundaryList()

    /** 阶次标签透出：按序号取中文名；越界返回“未知阶”。 */
    fun labelOf(index: Int): String =
        StepStage.byIndex(index)?.label ?: "未知阶"

    /**
     * 结果可读说明：成功条目带区间与工艺要点，失败条目带原因。
     * 用于注记展示，不参与排序或判定。
     */
    fun explain(result: StepResult): String {
        val stage = result.stage ?: return "未入阶：${result.message}"
        return "${stage.label} ${stage.rangeText()}（齿深 ${result.depthMm} mm）：${stage.craftNote}"
    }

    /** 取一阶的齿深区间；区间下界含、上界不含。 */
    fun bandOf(stage: StepStage): DepthBand = DepthBand(stage.low, stage.high)

    /** 取某阶的前一阶；一阶之前为 null。 */
    fun previousStage(stage: StepStage): StepStage? =
        StepStage.byIndex(stage.index - 1)

    /** 取某阶的后一阶；末阶之后为 null。 */
    fun nextStage(stage: StepStage): StepStage? =
        StepStage.byIndex(stage.index + 1)

    /**
     * 查两阶之间的边界值；不相邻或顺序颠倒返回 null。
     * 边界即高阶的下界，与“归高阶”规则一致。
     */
    fun boundaryBetween(lower: StepStage, upper: StepStage): Double? {
        if (upper.index != lower.index + 1) return null
        return StepStage.boundaries().getOrNull(lower.index - 1)
    }

    /** 取某阶配套工具注记；未登记返回 null。 */
    fun toolOf(stage: StepStage): StageTool? = StepTooling.toolOf(stage)
}
