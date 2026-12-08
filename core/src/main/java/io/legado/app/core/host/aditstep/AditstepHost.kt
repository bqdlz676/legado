package io.legado.app.core.host.aditstep

/**
 * 开采分阶宿主：按硐深把矿段判定到五阶之一。
 * 分层理由：枚举管口径与阶序，Host 管判定顺序、边界标注与兜底，Stats 只做分布聚合。
 */
class AditstepHost {

    /**
     * 落阶主入口：传入深度（米），返回确定的 StepResult。
     * 越界口径：非有限值与负值返回错误码，不抛异常；阶别兜底为露天阶。
     */
    fun classify(depth: Double): StepResult {
        // 先排非有限值：NaN 参与大小比较会全部落空，必须在分阶之前拦截
        if (!depth.isFinite()) {
            return StepResult(MineStep.OPEN_PIT, depth, false, 2001, "深度为 NaN 或无穷，无法落阶")
        }
        // 负深度：史志残误常见，记 2002 并兜底，不把负深度算进任何一阶
        if (depth < 0.0) {
            return StepResult(MineStep.OPEN_PIT, depth, false, 2002, "深度为负，按残误兜底")
        }

        // 依次按上界归低阶：先抵到哪个上界就落哪一阶，相等值走本阶分支
        val step = when {
            depth <= MineStep.OPEN_PIT.upperBound -> MineStep.OPEN_PIT
            depth <= MineStep.SHALLOW_SHAFT.upperBound -> MineStep.SHALLOW_SHAFT
            depth <= MineStep.INCLINED_ADIT.upperBound -> MineStep.INCLINED_ADIT
            depth <= MineStep.VERTICAL_SHAFT.upperBound -> MineStep.VERTICAL_SHAFT
            else -> MineStep.DEEP_SHAFT
        }

        // 抵界标志：深度恰等于所选阶上界时为真；深井上界为无穷，永不抵界
        val isBoundary = step.isAtUpperBound(depth)
        val message = if (isBoundary) "深度抵 ${step.label} 阶上界" else "落 ${step.label} 阶"
        return StepResult(step, depth, isBoundary, 0, message)
    }

    /**
     * 批量落阶：逐条判定后原样交回清单，Stats 再做聚合。
     * 为什么不在这里聚合：判定与统计分层，单条落阶结果可独立用于注记条目。
     */
    fun classifyAll(depths: List<Double>): List<StepResult> {
        return depths.map { classify(it) }
    }

    /**
     * 阶码反查：注记表落库后按码找回阶名，查不到返回空串而不抛异常。
     */
    fun labelOf(code: String): String {
        return MineStep.values().firstOrNull { it.code == code }?.label ?: ""
    }

    /**
     * 阶序反查：按码找回阶序编号，查不到返回 -1，供深浅比较前置校验。
     */
    fun orderOf(code: String): Int {
        return MineStep.values().firstOrNull { it.code == code }?.order ?: -1
    }

    /**
     * 阶别区间写法：返回人读深度区间，深井阶无上界写"以上"。
     * 适用条件：只用于注记展示，不参与判定；判定仍以枚举上界为准。
     */
    fun rangeText(step: MineStep): String {
        return when (step) {
            MineStep.OPEN_PIT -> "0–10 米"
            MineStep.SHALLOW_SHAFT -> "10–40 米"
            MineStep.INCLINED_ADIT -> "40–100 米"
            MineStep.VERTICAL_SHAFT -> "100–300 米"
            MineStep.DEEP_SHAFT -> "300 米以上"
        }
    }

    /**
     * 阶别中值深度：有限区间取上下界中点；深井阶无上界，取下界作为代表深度。
     * 用途：注记条目缺实测深度时，可用阶中值作示意参照。
     */
    fun midpoint(step: MineStep): Double {
        if (step.upperBound.isInfinite()) return step.lowerBound
        return (step.lowerBound + step.upperBound) / 2.0
    }

    /**
     * 两条落阶结果对照：比较深浅次序并算深度差。
     * 任一条无效时较深标识为 tie，说明记为无法对照，不抛异常。
     */
    fun compareByDepth(left: StepResult, right: StepResult): StepComparison {
        val gap = left.depth - right.depth
        val deeperId = when {
            !left.isOk || !right.isOk -> "tie"
            left.depth > right.depth -> "left"
            right.depth > left.depth -> "right"
            else -> "tie"
        }
        val note = when (deeperId) {
            "left" -> "左条更深，属 ${left.step.label} 阶"
            "right" -> "右条更深，属 ${right.step.label} 阶"
            "tie" -> if (!left.isOk || !right.isOk) "含无效条目，无法对照深浅" else "两条深度持平"
            else -> "两条深度持平"
        }
        return StepComparison(
            leftStep = left.step,
            rightStep = right.step,
            depthGap = gap,
            deeperId = deeperId,
            note = note
        )
    }

    /**
     * 各阶计数：返回五阶到条数的对照，未出现的阶计零，便于注记表固定列示。
     */
    fun countByStep(results: List<StepResult>): Map<MineStep, Int> {
        val counts = mutableMapOf<MineStep, Int>()
        for (step in MineStep.values()) {
            counts[step] = 0
        }
        for (result in results) {
            if (result.isOk) {
                counts[result.step] = (counts[result.step] ?: 0) + 1
            }
        }
        return counts
    }

    /**
     * 全部有限阶界点：露天到竖井的四个上界，深井无上界不入列。
     * 用途：测试与注记页据此核对边界归属口径。
     */
    fun boundaryPoints(): List<Double> {
        return MineStep.values()
            .filter { !it.upperBound.isInfinite() }
            .map { it.upperBound }
    }

    /**
     * 深度是否可落阶：有限且非负才算有效，供表单前置拦截。
     */
    fun isValidDepth(depth: Double): Boolean {
        return depth.isFinite() && depth >= 0.0
    }

    /**
     * 全部阶名清单：按阶序排列，供注记页固定列示五阶选项。
     */
    fun allStepLabels(): List<String> {
        return MineStep.values().map { it.label }
    }

    /**
     * 区间相交阶别：给定深度上下界，返回与该区间相交的阶别清单，按阶序由浅到深排列。
     * 适用条件：用于注记页划定某一深度跨度覆盖哪几阶；上界小于下界时返回空清单。
     */
    fun stepsInRange(from: Double, to: Double): List<MineStep> {
        if (!from.isFinite() || !to.isFinite() || from > to) return emptyList()
        return MineStep.values().filter { step ->
            // 阶区间与查询区间相交：阶下界小于等于查询上界，且阶上界大于等于查询下界
            step.lowerBound <= to && step.upperBound >= from
        }
    }

    /**
     * 阶别缩写码：取阶码连字符首段，供紧凑表格列示，与完整阶码分开使用。
     */
    fun shortCode(step: MineStep): String {
        return step.code.substringBefore("_")
    }

    /**
     * 人读描述：拼出阶名、深度与抵界状态，无效条目注明问题类别。
     * 为什么描述与判定分开：文案只作展示，是否可用仍以 isOk 为准，拼文案分支不反写状态。
     */
    fun describe(result: StepResult): String {
        if (!result.isOk) {
            return "落阶未通过：${result.message}"
        }
        val boundary = if (result.isBoundary) "（抵界）" else ""
        return "${result.step.label}阶，深 ${result.depth} 米$boundary"
    }
}
