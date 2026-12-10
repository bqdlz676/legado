package io.legado.app.core.host.bracingpoststep


/**
 * 髹弦分阶主机：按漆灰累计厚度判定五阶之一，边界归属写死为闭区间归低阶。
 * 分层理由：枚举管口径与阶序，Host 管判定顺序、抵界标注与兜底，Stats 只做分布聚合。
 * 纯 JVM：无平台依赖与协程，时间由 nowMs 入参携带，不读系统时钟。
 */
class BracingpostStepHost {

    /**
     * 落阶主入口：传入漆灰厚度（毫米），返回四态之一。
     * 越界口径：非有限值与负值返回错误码，不抛异常；阶别兜底为择材阶。
     */
    fun classify(thicknessMm: Double): BracingpostStepState {
        // 先排非有限值：NaN 参与大小比较会全部落空，必须在分阶之前拦截。
        if (!thicknessMm.isFinite()) {
            return BracingpostStepState.Failed(BracingpostStepResult.CODE_NONFINITE, "厚度为 NaN 或无穷，无法落阶")
        }
        // 负厚度：漆灰不可为负，记 2002 并兜底，不把负厚算进任何一阶。
        if (thicknessMm < 0.0) {
            return BracingpostStepState.Failed(BracingpostStepResult.CODE_NEGATIVE, "厚度为负，按残误兜底")
        }

        val result = classifyResult(thicknessMm)

        // 抵界降级：恰等于某阶上界时结果保留，提示复核是否已跨档；上弦阶永不抵界。
        if (result.isBoundary) {
            return BracingpostStepState.Degraded(result, "厚度抵 ${result.step.label} 阶上界，建议复核跨档")
        }
        return BracingpostStepState.Ready(result)
    }

    /** 纯落阶：依次按上界归低阶，先抵到哪个上界就落哪一阶，相等值走本阶分支。 */
    private fun classifyResult(thickness: Double): BracingpostStepResult {
        val step = when {
            thickness <= BracingStep.SELECT_MATERIAL.upperBound -> BracingStep.SELECT_MATERIAL
            thickness <= BracingStep.HOLLOW.upperBound -> BracingStep.HOLLOW
            thickness <= BracingStep.JOIN.upperBound -> BracingStep.JOIN
            thickness <= BracingStep.LACQUER.upperBound -> BracingStep.LACQUER
            else -> BracingStep.STRING
        }
        val isBoundary = step.isAtUpperBound(thickness)
        val message = if (isBoundary) "厚度抵 ${step.label} 阶上界" else "落 ${step.label} 阶"
        return BracingpostStepResult(step, thickness, isBoundary, 0, message)
    }

    /** 批量落阶：逐条判定后原样交回清单，Stats 再做聚合；单条异常不影响其余条目。 */
    fun classifyAll(thicknessList: List<Double>): List<BracingpostStepResult> {
        return thicknessList.map { classifyGuarded(it) }
    }

    /** 批量单条守卫：与 [classify] 同一套有限性/非负闸，避免批处理路径裸跑落阶公式。 */
    private fun classifyGuarded(thickness: Double): BracingpostStepResult {
        if (!thickness.isFinite()) {
            return BracingpostStepResult(
                BracingStep.SELECT_MATERIAL, thickness, false,
                BracingpostStepResult.CODE_NONFINITE, "厚度为 NaN 或无穷，无法落阶"
            )
        }
        if (thickness < 0.0) {
            return BracingpostStepResult(
                BracingStep.SELECT_MATERIAL, thickness, false,
                BracingpostStepResult.CODE_NEGATIVE, "厚度为负，按残误兜底"
            )
        }
        return classifyResult(thickness)
    }

    /** 阶码反查：注记表落库后按码找回阶名，查不到返回空串而不抛异常。 */
    fun labelOf(code: String): String {
        return BracingStep.values().firstOrNull { it.code == code }?.label ?: ""
    }

    /** 阶序反查：按码找回阶序编号，查不到返回 -1，供工序先后比较前置校验。 */
    fun orderOf(code: String): Int {
        return BracingStep.values().firstOrNull { it.code == code }?.order ?: -1
    }

    /** 阶别区间写法：返回人读厚度区间，上弦阶无上界写「以上」。为什么：文案直接给界面渲染，不在视图层再拼区间字符串，口径与枚举界点保持一致。 */
    fun rangeText(step: BracingStep): String {
        return when (step) {
            BracingStep.SELECT_MATERIAL -> "0–0.2 mm"
            BracingStep.HOLLOW -> "0.2–0.6 mm"
            BracingStep.JOIN -> "0.6–1.2 mm"
            BracingStep.LACQUER -> "1.2–2.0 mm"
            BracingStep.STRING -> "2.0 mm 以上"
        }
    }

    /** 阶别中值厚度：有限区间取上下界中点；上弦阶无上界，取下界作为代表厚度。为什么：中值供排期与对照取代表点，无上界阶不能参与中点除法，避免除零与外推。 */
    fun midpoint(step: BracingStep): Double {
        if (step.upperBound.isInfinite()) return step.lowerBound
        return (step.lowerBound + step.upperBound) / 2.0
    }

    /**
     * 两条落阶结果对照：比较工序先后并算厚度差。
     * 任一条无效时较早标识为 tie，说明记为无法对照，不抛异常。
     */
    fun compareByStep(left: BracingpostStepResult, right: BracingpostStepResult): BracingpostStepComparison {
        val gap = left.thicknessMm - right.thicknessMm
        val earlierId = when {
            !left.isOk || !right.isOk -> "tie"
            left.step.order < right.step.order -> "left"
            right.step.order < left.step.order -> "right"
            else -> "tie"
        }
        val note = when (earlierId) {
            "left" -> "左条工序在前，属 ${left.step.label} 阶"
            "right" -> "右条工序在前，属 ${right.step.label} 阶"
            "tie" -> if (!left.isOk || !right.isOk) "含无效条目，无法对照先后" else "两条同阶"
            else -> "两条同阶"
        }
        return BracingpostStepComparison(
            leftStep = left.step,
            rightStep = right.step,
            thicknessGap = gap,
            earlierId = earlierId,
            note = note
        )
    }

    /** 各阶计数：返回五阶到条数的对照，未出现的阶计零，便于注记表固定列示。 */
    fun countByStep(results: List<BracingpostStepResult>): Map<BracingStep, Int> {
        val counts = mutableMapOf<BracingStep, Int>()
        for (step in BracingStep.values()) {
            counts[step] = 0
        }
        for (result in results) {
            if (result.isOk) {
                counts[result.step] = (counts[result.step] ?: 0) + 1
            }
        }
        return counts
    }

    /** 全部有限阶界点：择材到髹漆的四个上界，上弦阶无上界不入列。为什么：界点清单供刻度绘制与抵界判定统一取用，避免各处手写阈值。 */
    fun boundaryPoints(): List<Double> {
        return BracingStep.values()
            .filter { !it.upperBound.isInfinite() }
            .map { it.upperBound }
    }

    /** 厚度是否可落阶：有限且非负才算有效，供表单前置拦截。 */
    fun isValid(thicknessMm: Double): Boolean {
        return thicknessMm.isFinite() && thicknessMm >= 0.0
    }

    /** 阶别工时：该阶标准工时（小时），供排期注记；枚举值固定，不做外推。 */
    fun hoursOf(step: BracingStep): Double = step.manHours

    /** 下一阶：上弦阶之后无后继，回退自身，避免空值上报。 */
    fun nextStep(step: BracingStep): BracingStep {
        val next = BracingStep.values().firstOrNull { it.order == step.order + 1 }
        return next ?: step
    }

    /** 上一阶：择材阶之前无前阶，回退自身。为什么：边界阶别不给空值，调用方取到的始终是合法阶别，避免空指针与越序对照。 */
    fun previousStep(step: BracingStep): BracingStep {
        val prev = BracingStep.values().firstOrNull { it.order == step.order - 1 }
        return prev ?: step
    }

    /** 区间相交阶别：给定厚度上下界，返回与该区间相交的阶别清单，按阶序由前到后排列。为什么：供注记表按厚度跨度批量圈定涉及工序，顺序固定便于逐阶排期。 */
    fun stepsInRange(from: Double, to: Double): List<BracingStep> {
        if (!from.isFinite() || !to.isFinite() || from > to) return emptyList()
        return BracingStep.values().filter { step ->
            // 阶区间与查询区间相交：阶下界小于等于查询上界，且阶上界大于等于查询下界。
            step.lowerBound <= to && step.upperBound >= from
        }
    }

    /** 阶别缩写码：取阶码连字符首段，供紧凑表格列示，与完整阶码分开使用。 */
    fun shortCode(step: BracingStep): String = step.code.substringBefore("_")

    /** 人读描述：拼出阶名、厚度与抵界状态，无效条目注明问题类别。为什么：日志与卡片直接取用现成文案，不在视图层重拼判定状态，口径与落阶结果一致。 */
    fun describe(result: BracingpostStepResult): String {
        if (!result.isOk) return "落阶未通过：${result.message}"
        val boundary = if (result.isBoundary) "（抵界）" else ""
        return "${result.step.label}阶，厚 ${result.thicknessMm} mm$boundary"
    }
}
