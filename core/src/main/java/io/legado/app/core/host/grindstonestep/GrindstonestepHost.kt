package io.legado.app.core.host.grindstonestep

// 落阶主机：纯函数集合，不持有状态；同名浓度两次落阶结果逐字一致（幂等）。
object GrindstonestepHost {

    // 有效区间校验：NaN 与无穷大先于区间判定拦截。
    private fun validate(concentration: Double): StepErrorCode {
        if (!concentration.isFinite()) return StepErrorCode.NON_FINITE
        if (concentration < StepConstants.MIN_CONCENTRATION || concentration > StepConstants.MAX_CONCENTRATION) {
            return StepErrorCode.OUT_OF_RANGE
        }
        return StepErrorCode.OK
    }

    // 由深到浅逐阶匹配：命中即返回；区间外调用方已拦截，理论上不会落空。
    private fun stepOf(concentration: Double): InkStep? {
        return InkStep.ordered().firstOrNull { it.contains(concentration) }
    }

    // 校验入口：只判合法与否，供前置拦截与测试断言。
    fun isValid(concentration: Double): Boolean = validate(concentration) == StepErrorCode.OK

    // 主入口：先判有限性与区间，通过后落阶；非法条目 step 记 null，不抛异常。
    fun resolve(concentration: Double): StepOutcome {
        val error = validate(concentration)
        if (error != StepErrorCode.OK) {
            return StepOutcome(false, error.code, error.reason, concentration, null)
        }
        val step = stepOf(concentration)
        return StepOutcome(true, StepErrorCode.OK.code, StepErrorCode.OK.reason, concentration, step)
    }

    // 阶别注记：step 为空时返空注记占位，字段全零空串，不返 null。
    fun noteOf(outcome: StepOutcome): StepNote {
        val step = outcome.step ?: return StepNote(-1, "未定阶", "空")
        return StepNote(step.order, step.label, step.intervalText())
    }

    // 边界归属说明：写死五阶边界与归属方向，供口径核对；文案与枚举区间一致。
    fun boundaryAttributionText(): String {
        return "0.85 归焦，0.65 归浓，0.45 归重，0.25 归淡；除焦阶上闭外各阶左闭右开"
    }

    // 两阶深浅对比：order 越小越深；返回 1 表示 left 更深，-1 更浅，0 同级或皆未定。
    fun contrast(left: InkStep?, right: InkStep?): Int {
        if (left == null || right == null) return 0
        return when {
            left.order < right.order -> 1
            left.order > right.order -> -1
            else -> 0
        }
    }

    // 阶差：两阶序号之差；任一未定阶记 0。用于统计相邻过渡次数。
    fun orderGap(left: InkStep?, right: InkStep?): Int {
        if (left == null || right == null) return 0
        return right.order - left.order
    }

    // 单点落阶标签：便于清单直接取字；非法条目返“未定阶”。
    fun labelOf(concentration: Double): String {
        return noteOf(resolve(concentration)).label
    }

    // 边界值自检表：返回每个边界值与其归属阶，供测试与文档核对口径。
    fun boundaryTable(): List<Pair<Double, String>> {
        return listOf(
            StepConstants.BOUNDARY_JIAO to InkStep.JIAO.label,
            StepConstants.BOUNDARY_NONG to InkStep.NONG.label,
            StepConstants.BOUNDARY_ZHONG to InkStep.ZHONG.label,
            StepConstants.BOUNDARY_DAN to InkStep.DAN.label
        )
    }

    // 批量落阶：逐条 resolve，保留原顺序；空表返空表，不抛异常。
    fun resolveAll(concentrations: List<Double>): List<StepOutcome> {
        return concentrations.map { resolve(it) }
    }

    // 批次最深阶：合法条目中 order 最小者；空表返 null，由调用方兜底。
    fun deepestOf(outcomes: List<StepOutcome>): InkStep? {
        return outcomes.filter { it.ok }.minByOrNull { it.step?.order ?: Int.MAX_VALUE }?.step
    }

    // 批次最浅阶：合法条目中 order 最大者；空表返 null。
    fun lightestOf(outcomes: List<StepOutcome>): InkStep? {
        return outcomes.filter { it.ok }.maxByOrNull { it.step?.order ?: Int.MIN_VALUE }?.step
    }

    // 阶距：两阶序号绝对差；任一未定阶记 0，供统计墨色跨度。
    fun stepDistance(left: InkStep?, right: InkStep?): Int {
        if (left == null || right == null) return 0
        return kotlin.math.abs(left.order - right.order)
    }

    // 同阶判定：两阶皆非空且序号相同；供清单合并同阶注记。
    fun sameStep(left: InkStep?, right: InkStep?): Boolean {
        return left != null && right != null && left.order == right.order
    }

    // 五阶中文名表：由深到浅固定顺序，供报表表头与遍历。
    fun stepLabels(): List<String> = InkStep.labelsInOrder()

    // 中点样例表：每阶一个区间中点浓度，供样例图与测试取代表值。
    fun midpointTable(): List<Pair<InkStep, Double>> {
        return listOf(
            InkStep.JIAO to StepConstants.MID_JIAO,
            InkStep.NONG to StepConstants.MID_NONG,
            InkStep.ZHONG to StepConstants.MID_ZHONG,
            InkStep.DAN to StepConstants.MID_DAN,
            InkStep.QING to StepConstants.MID_QING
        )
    }

    // 批次最深阶标签：空表返“未定阶”占位。
    fun deepestLabel(outcomes: List<StepOutcome>): String {
        return deepestOf(outcomes)?.label ?: "未定阶"
    }

    // 批次最浅阶标签：空表返“未定阶”占位。
    fun lightestLabel(outcomes: List<StepOutcome>): String {
        return lightestOf(outcomes)?.label ?: "未定阶"
    }

    // 批次是否含指定阶：供清单按阶别筛选。
    fun containsStep(outcomes: List<StepOutcome>, step: InkStep): Boolean {
        return outcomes.any { it.step == step }
    }
}
