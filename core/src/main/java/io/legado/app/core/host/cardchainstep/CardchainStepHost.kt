package io.legado.app.core.host.cardchainstep

/**
 * 提花阶段落阶宿主。
 * 先验分量合法性，再加权出组织复杂度，拆分分量贡献，最后按四档边界落入五阶；全程不抛异常。
 */
class CardchainStepHost {

    /**
     * 主入口：分量非法时返回错误码结果，阶段回退平纹；校验与加权口径只此一处，表单预检与批量筛脏共用同一边界，避免两处判断漂移。
     * 适用条件：密度为有限非负数，色数与回环数为非负整数，且均不超工艺上限。
     */
    fun classify(input: CardchainStepInput): CardchainStepResult {
        val fault = faultCode(input)
        if (fault != STEP_OK) {
            return fail(fault, faultMessage(fault))
        }

        val densityPart = densityPart(input)
        val colorPart = colorPart(input)
        val repeatPart = repeatPart(input)
        val complexity = densityPart + colorPart + repeatPart
        val stage = resolveStage(complexity)
        val boundary = isBoundary(complexity)
        val range = stageRange(stage)
        val nextLabel = nextStageLabel(stage)
        return CardchainStepResult(
            stageCode = stage.code,
            stageLabel = stage.label,
            complexity = complexity,
            densityPart = densityPart,
            colorPart = colorPart,
            repeatPart = repeatPart,
            rangeLower = range.first,
            rangeUpper = range.second,
            nextStageLabel = nextLabel,
            boundaryHit = boundary,
            errorCode = STEP_OK,
            message = "落入${stage.label}阶"
        )
    }

    /** 批量入口：逐块落阶，保留原顺序；单块非法不影响其余块。 */
    fun classifyAll(inputs: List<CardchainStepInput>): List<CardchainStepResult> {
        return inputs.map { classify(it) }
    }

    /** 预检入口：只返回错误码不加权，供表单实时校验与批量筛脏。 */
    fun validateCode(input: CardchainStepInput): Int {
        return faultCode(input)
    }

    /**
     * 集中校验：返回首个命中的错误码，全部通过返回 STEP_OK。
     * 有限性先于数值校验：NaN/无穷若进入加权会污染整条复杂度链，必须先拦；
     * 抽出私有函数让 classify 与 validateCode 共用同一套边界，避免判断漂移。
     */
    private fun faultCode(input: CardchainStepInput): Int {
        if (!input.density.isFinite()) return STEP_ERR_NONFINITE
        if (input.density < 0.0) return STEP_ERR_INPUT
        if (input.colors < 0) return STEP_ERR_INPUT
        if (input.repeats < 0) return STEP_ERR_INPUT
        if (input.density > StepLimits.MAX_DENSITY) return STEP_ERR_OVERSIZE
        if (input.colors > StepLimits.MAX_COLORS) return STEP_ERR_OVERSIZE
        if (input.repeats > StepLimits.MAX_REPEATS) return STEP_ERR_OVERSIZE
        return STEP_OK
    }

    /** 错误码转可读说明，与校验分支一一对应，便于结果回查。 */
    private fun faultMessage(code: Int): String {
        return when (code) {
            STEP_ERR_NONFINITE -> "分量为非有限值"
            STEP_ERR_INPUT -> "分量为负"
            STEP_ERR_OVERSIZE -> "分量超过工艺上限"
            else -> "可落阶"
        }
    }

    /** 密度贡献项：交织密度为主项，单独拆出便于审计复杂度来源。 */
    private fun densityPart(input: CardchainStepInput): Double {
        return input.density * WEIGHT_DENSITY
    }

    /** 色数贡献项：独立色数影响换梭配色工序，按固定系数加成。 */
    private fun colorPart(input: CardchainStepInput): Double {
        return input.colors * WEIGHT_COLORS
    }

    /** 回环贡献项：花型重复排布次数影响织造循环，按固定系数加成。 */
    private fun repeatPart(input: CardchainStepInput): Double {
        return input.repeats * WEIGHT_REPEATS
    }

    /**
     * 落阶判定：边界值归低阶。
     * 理由：临界样本在织造时工序波动大，把恰在边界的值判给低一档，可防止评级膨胀，
     * 也让边界两侧的归属可回查——等于上界即留在本档，不跨到下一档。
     * 具体归属：2.0 归平纹，5.0 归斜纹，8.0 归缎纹，12.0 归提花。
     */
    private fun resolveStage(complexity: Double): CardchainStage {
        return when {
            complexity <= CardchainStage.PLAIN.upperBound -> CardchainStage.PLAIN
            complexity <= CardchainStage.TWILL.upperBound -> CardchainStage.TWILL
            complexity <= CardchainStage.SATIN.upperBound -> CardchainStage.SATIN
            complexity <= CardchainStage.JACQUARD.upperBound -> CardchainStage.JACQUARD
            else -> CardchainStage.MULTI
        }
    }

    /** 取所在阶段的复杂度区间（下界、上界），供结果回查落阶位置。 */
    private fun stageRange(stage: CardchainStage): Pair<Double, Double> {
        return when (stage) {
            CardchainStage.PLAIN -> Pair(0.0, CardchainStage.PLAIN.upperBound)
            CardchainStage.TWILL -> Pair(CardchainStage.PLAIN.upperBound, CardchainStage.TWILL.upperBound)
            CardchainStage.SATIN -> Pair(CardchainStage.TWILL.upperBound, CardchainStage.SATIN.upperBound)
            CardchainStage.JACQUARD -> Pair(CardchainStage.SATIN.upperBound, CardchainStage.JACQUARD.upperBound)
            CardchainStage.MULTI -> Pair(CardchainStage.JACQUARD.upperBound, Double.POSITIVE_INFINITY)
        }
    }

    /** 取下一档阶段名；已是最高档时记破折号，表示无上移空间。 */
    private fun nextStageLabel(stage: CardchainStage): String {
        val next = CardchainStage.values().firstOrNull { it.order == stage.order + 1 }
        return next?.label ?: "—"
    }

    /** 判断复杂度是否恰在四档边界之一；边界命中单独计数，供统计层复核归属。 */
    private fun isBoundary(complexity: Double): Boolean {
        return complexity == BOUNDARY_PLAIN
            || complexity == BOUNDARY_TWILL
            || complexity == BOUNDARY_SATIN
            || complexity == BOUNDARY_JACQUARD
    }

    /** 构造失败结果：阶段回退平纹，复杂度与分量回退 0.0，保证结构确定。 */
    private fun fail(code: Int, reason: String): CardchainStepResult {
        return CardchainStepResult(
            stageCode = CardchainStage.PLAIN.code,
            stageLabel = CardchainStage.PLAIN.label,
            complexity = 0.0,
            densityPart = 0.0,
            colorPart = 0.0,
            repeatPart = 0.0,
            rangeLower = 0.0,
            rangeUpper = CardchainStage.PLAIN.upperBound,
            nextStageLabel = CardchainStage.TWILL.label,
            boundaryHit = false,
            errorCode = code,
            message = reason
        )
    }

    companion object {
        /** 密度权重：主项系数。 */
        private const val WEIGHT_DENSITY = 0.5
        /** 色数权重：每色加成。 */
        private const val WEIGHT_COLORS = 3.0
        /** 回环数权重：每回环加成。 */
        private const val WEIGHT_REPEATS = 2.0
        /** 平纹上界边界值。 */
        private const val BOUNDARY_PLAIN = 2.0
        /** 斜纹上界边界值。 */
        private const val BOUNDARY_TWILL = 5.0
        /** 缎纹上界边界值。 */
        private const val BOUNDARY_SATIN = 8.0
        /** 提花上界边界值。 */
        private const val BOUNDARY_JACQUARD = 12.0
    }
}
