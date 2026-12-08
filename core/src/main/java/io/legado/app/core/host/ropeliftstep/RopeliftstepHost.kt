package io.legado.app.core.host.ropeliftstep

/**
 * 提水分阶宿主：按吊重把提水动作判定到五阶之一。
 * 分层理由：枚举管口径与阶序，Host 管判定顺序、边界标注与兜底，Stats 只做分布聚合。
 *
 * 收口取舍：上界归本阶闭区间、相等值走本阶分支，是为了同一提水动作不在两阶重复计数；非有限值与负值先拦截兜底成下桶阶并记错误码，不让 NaN 参与大小比较落空；判定与统计分层，单条落阶结果可独立注记；无效条目对照记 tie，不抛异常。
 */
class RopeliftstepHost {

    /**
     * 落阶主入口：传入吊重（千克），返回确定的 StepResult。
     * 越界口径：非有限值与负值返回错误码，不抛异常；阶别兜底为下桶阶。
     */
    fun classify(loadKg: Double): StepResult {
        // 先排非有限值：NaN 参与大小比较会全部落空，必须在分阶之前拦截
        if (!loadKg.isFinite()) {
            return StepResult(LiftStep.LOWER_BUCKET, loadKg, false, 2001, "吊重为 NaN 或无穷，无法落阶")
        }
        // 负吊重：史志残误常见，记 2002 并兜底，不把负吊重算进任何一阶
        if (loadKg < 0.0) {
            return StepResult(LiftStep.LOWER_BUCKET, loadKg, false, 2002, "吊重为负，按残误兜底")
        }

        // 依次按上界归低阶：先抵到哪个上界就落哪一阶，相等值走本阶分支
        val step = when {
            loadKg <= LiftStep.LOWER_BUCKET.upperBound -> LiftStep.LOWER_BUCKET
            loadKg <= LiftStep.IMMERSE.upperBound -> LiftStep.IMMERSE
            loadKg <= LiftStep.HOIST_START.upperBound -> LiftStep.HOIST_START
            loadKg <= LiftStep.CRANK_UP.upperBound -> LiftStep.CRANK_UP
            else -> LiftStep.DISCHARGE
        }

        // 抵界标志：吊重恰等于所选阶上界时为真；卸水上界为无穷，永不抵界
        val isBoundary = step.isAtUpperBound(loadKg)
        val message = if (isBoundary) "吊重抵 ${step.label} 阶上界" else "落 ${step.label} 阶"
        return StepResult(step, loadKg, isBoundary, 0, message)
    }

    /**
     * 批量落阶：逐条判定后原样交回清单，Stats 再做聚合。
     * 为什么不在这里聚合：判定与统计分层，单条落阶结果可独立用于注记条目。
     */
    fun classifyAll(loads: List<Double>): List<StepResult> {
        return loads.map { classify(it) }
    }

    /**
     * 阶码反查：注记表落库后按码找回阶名，查不到返回空串而不抛异常。
     */
    fun labelOf(code: String): String {
        return LiftStep.values().firstOrNull { it.code == code }?.label ?: ""
    }

    /**
     * 阶序反查：按码找回阶序编号，查不到返回 -1，供先后比较前置校验。
     */
    fun orderOf(code: String): Int {
        return LiftStep.values().firstOrNull { it.code == code }?.order ?: -1
    }

    /**
     * 阶别区间写法：返回人读吊重区间，卸水阶无上界写"以上"。
     * 适用条件：只用于注记展示，不参与判定；判定仍以枚举上界为准。
     */
    fun rangeText(step: LiftStep): String {
        return when (step) {
            LiftStep.LOWER_BUCKET -> "0–5 千克"
            LiftStep.IMMERSE -> "5–15 千克"
            LiftStep.HOIST_START -> "15–30 千克"
            LiftStep.CRANK_UP -> "30–50 千克"
            LiftStep.DISCHARGE -> "50 千克以上"
        }
    }

    /**
     * 阶别中值吊重：有限区间取上下界中点；卸水阶无上界，取下界作为代表吊重。
     * 用途：注记条目缺实测吊重时，可用阶中值作示意参照。
     */
    fun midpoint(step: LiftStep): Double {
        if (step.upperBound.isInfinite()) return step.lowerBound
        return (step.lowerBound + step.upperBound) / 2.0
    }

    /**
     * 两条落阶结果对照：比较作业先后次序并算吊重差。
     * 任一条无效时较后标识为 tie，说明记为无法对照，不抛异常。
     */
    fun compareByLoad(left: StepResult, right: StepResult): StepComparison {
        val gap = left.loadKg - right.loadKg
        val laterId = when {
            !left.isOk || !right.isOk -> "tie"
            left.step.order > right.step.order -> "left"
            right.step.order > left.step.order -> "right"
            else -> "tie"
        }
        val note = when (laterId) {
            "left" -> "左条属 ${left.step.label} 阶，作业在后"
            "right" -> "右条属 ${right.step.label} 阶，作业在后"
            "tie" -> if (!left.isOk || !right.isOk) "含无效条目，无法对照先后" else "两条同阶持平"
            else -> "两条同阶持平"
        }
        return StepComparison(
            leftStep = left.step,
            rightStep = right.step,
            loadGap = gap,
            laterId = laterId,
            note = note
        )
    }

    /**
     * 各阶计数：返回五阶到条数的对照，未出现的阶计零，便于注记表固定列示。
     */
    fun countByStep(results: List<StepResult>): Map<LiftStep, Int> {
        val counts = mutableMapOf<LiftStep, Int>()
        for (step in LiftStep.values()) {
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
     * 全部有限阶界点：下桶到摇升的四个上界，卸水无上界不入列。
     * 用途：测试与注记页据此核对边界归属口径。
     */
    fun boundaryPoints(): List<Double> {
        return LiftStep.values()
            .filter { !it.upperBound.isInfinite() }
            .map { it.upperBound }
    }

    /**
     * 吊重是否可落阶：有限且非负才算有效，供表单前置拦截。
     */
    fun isValidLoad(loadKg: Double): Boolean {
        return loadKg.isFinite() && loadKg >= 0.0
    }

    /**
     * 全部阶名清单：按阶序排列，供注记页固定列示五阶选项。
     */
    fun allStepLabels(): List<String> {
        return LiftStep.values().map { it.label }
    }

    /**
     * 区间相交阶别：给定吊重上下界，返回与该区间相交的阶别清单，按阶序由先到后排列。
     * 适用条件：用于注记页划定某一吊重跨度覆盖哪几阶；上界小于下界时返回空清单。
     */
    fun stepsInRange(from: Double, to: Double): List<LiftStep> {
        if (!from.isFinite() || !to.isFinite() || from > to) return emptyList()
        return LiftStep.values().filter { step ->
            // 阶区间与查询区间相交：阶下界小于等于查询上界，且阶上界大于等于查询下界
            step.lowerBound <= to && step.upperBound >= from
        }
    }

    /**
     * 阶别缩写码：取阶码连字符首段，供紧凑表格列示，与完整阶码分开使用。
     */
    fun shortCode(step: LiftStep): String {
        return step.code.substringBefore("_")
    }

    /**
     * 人读描述：拼出阶名、吊重与抵界状态，无效条目注明问题类别。
     */
    fun describe(result: StepResult): String {
        if (!result.isOk) {
            return "落阶未通过：${result.message}"
        }
        val boundary = if (result.isBoundary) "（抵界）" else ""
        return "${result.step.label}阶，吊重 ${result.loadKg} 千克$boundary"
    }
}
