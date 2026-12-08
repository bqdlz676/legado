package io.legado.app.core.host.herbplotform

import kotlin.math.floor

/**
 * 圃畦形制宿主：纯函数测算，不持状态、不读时钟、不打日志。
 * 校验顺序固定为：有限性 → 负号 → 零值 → 上下限 → 几何推算。
 * 先堵污染值再做除法，从根上避免除零与 NaN 扩散到下游统计。
 */
class HerbplotformHost {

    /** 主入口：对一块畦面给出形制测算结果；任何非法入参都返回错误态而不是抛异常。
     * 校验先于几何推算，污染值在进入除法与株数公式前被拦截，避免 NaN 渗进下游统计。 */
    fun evaluate(input: PlotFormInput): PlotFormState = evaluate(input, PlotSpec())

    /** 带规格入口：上下限由 spec 注入，排布规则不变，便于复用到不同畦型。 */
    fun evaluate(input: PlotFormInput, spec: PlotSpec): PlotFormState {
        val issues = validate(input, spec)
        if (issues.isNotEmpty()) {
            val first = issues.first()
            return fail(PlotFormState.empty(input), first.code, first.detail)
        }

        // 几何推算：沿宽边数行数、沿长边数列数；首尾各留一个定植位，故株数 = floor(边距/株距)+1。
        val rows = floor(input.width / input.spacing).toLong() + 1L
        val cols = floor(input.length / input.spacing).toLong() + 1L
        // 株距方格占地：按正方形株行距折算单株理论占地，供利用率分解使用。
        val areaPerPlant = input.spacing * input.spacing
        val bedArea = input.length * input.width
        val plantCount = rows * cols
        // 畦面利用率：植株方格占地合计 / 畦面面积；理论上不超过 1，越界时截断到 [0,1]。
        val rawRatio = if (bedArea > 0.0) (plantCount * areaPerPlant) / bedArea else 0.0
        val utilization = rawRatio.coerceIn(0.0, 1.0)

        return PlotFormState(
            ok = true,
            errorCode = PlotErr.OK,
            message = "测算完成",
            length = input.length,
            width = input.width,
            spacing = input.spacing,
            bedArea = bedArea,
            rows = rows,
            cols = cols,
            plantCount = plantCount,
            areaPerPlant = areaPerPlant,
            utilizationRate = utilization,
        )
    }

    /**
     * 全量校验：逐条收集问题而不是遇错即返，便于上层一次展示全部录入错误。
     * 校验顺序与主入口一致：有限性 → 负值 → 零值 → 上下限；同一字段只记第一条命中的问题。
     */
    fun validate(input: PlotFormInput, spec: PlotSpec = PlotSpec()): List<PlotIssue> {
        val issues = mutableListOf<PlotIssue>()
        recordFinite(issues, PlotField.LENGTH, input.length)
        recordFinite(issues, PlotField.WIDTH, input.width)
        recordFinite(issues, PlotField.SPACING, input.spacing)
        if (issues.isNotEmpty()) return issues

        recordNegative(issues, PlotField.LENGTH, input.length)
        recordNegative(issues, PlotField.WIDTH, input.width)
        recordNegative(issues, PlotField.SPACING, input.spacing)
        if (issues.isNotEmpty()) return issues

        recordZero(issues, PlotField.LENGTH, input.length)
        recordZero(issues, PlotField.WIDTH, input.width)
        recordZero(issues, PlotField.SPACING, input.spacing)
        if (issues.isNotEmpty()) return issues

        recordBounds(issues, PlotField.LENGTH, input.length, spec)
        recordBounds(issues, PlotField.WIDTH, input.width, spec)
        recordBounds(issues, PlotField.SPACING, input.spacing, spec)
        return issues
    }

    /** 由成功态派生排布分解：栽植跨度为 (株数-1)×株距，边缘余量为畦面减去栽植跨度。 */
    fun breakdown(state: PlotFormState): PlotBreakdown {
        if (!state.ok) return PlotBreakdown.Empty
        val plantedX = (state.cols - 1L) * state.spacing
        val plantedY = (state.rows - 1L) * state.spacing
        val marginX = (state.length - plantedX).coerceAtLeast(0.0)
        val marginY = (state.width - plantedY).coerceAtLeast(0.0)
        val fillRatio = if (state.bedArea > 0.0) {
            ((plantedX * plantedY) / state.bedArea).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        return PlotBreakdown(
            rows = state.rows,
            cols = state.cols,
            plantedRowLength = plantedX,
            plantedColWidth = plantedY,
            edgeMarginX = marginX,
            edgeMarginY = marginY,
            fillRatio = fillRatio,
        )
    }

    /** 批量测算：逐块调用主入口，保持入参顺序；单块失败不影响其余块。 */
    fun evaluateAll(inputs: List<PlotFormInput>): List<PlotFormState> =
        inputs.map { evaluate(it) }

    /** 动作入口：消费 sealed 动作并回状态列表；Reset 回空态单元素列表。预留，尚未接线：当前主源与测试均未调用本方法。 */
    fun apply(action: PlotAction): List<PlotFormState> = when (action) {
        is PlotAction.Evaluate -> listOf(evaluate(action.input))
        is PlotAction.EvaluateAll -> evaluateAll(action.inputs)
        PlotAction.Reset -> listOf(PlotFormState.empty(null))
    }

    private fun recordFinite(issues: MutableList<PlotIssue>, field: String, value: Double) {
        if (!value.isFinite()) {
            issues.add(PlotIssue(PlotErr.ERR_NAN, field, "$field 为非有限值（NaN 或无穷大）"))
        }
    }

    private fun recordNegative(issues: MutableList<PlotIssue>, field: String, value: Double) {
        if (value < 0.0) {
            issues.add(PlotIssue(PlotErr.ERR_NEGATIVE, field, "$field 不允许为负"))
        }
    }

    private fun recordZero(issues: MutableList<PlotIssue>, field: String, value: Double) {
        if (value == 0.0) {
            issues.add(PlotIssue(PlotErr.ERR_ZERO, field, "$field 为零，无法排布"))
        }
    }

    private fun recordBounds(issues: MutableList<PlotIssue>, field: String, value: Double, spec: PlotSpec) {
        if (value > spec.maxDim) {
            issues.add(PlotIssue(PlotErr.ERR_OVER_LIMIT, field, "$field 超出上限 ${spec.maxDim} 米"))
        } else if (value < spec.minDim) {
            issues.add(PlotIssue(PlotErr.ERR_UNDER_LIMIT, field, "$field 低于下限 ${spec.minDim} 米"))
        }
    }

    /**
     * 错误态回填：沿用空态的零值结构，只覆盖错误码与说明，保证兜底对象字段确定。
     * 适用条件：所有校验分支统一走这里，禁止在分支内临时 new 一个字段不全的结果。
     */
    private fun fail(base: PlotFormState, code: Int, message: String): PlotFormState =
        base.copy(ok = false, errorCode = code, message = message)
}
