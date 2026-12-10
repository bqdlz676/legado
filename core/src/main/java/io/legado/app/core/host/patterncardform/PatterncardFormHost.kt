package io.legado.app.core.host.patterncardform

/**
 * 花板形制计算宿主。
 * 纯函数链路：入参先验边界再算值，全程不抛异常；所有除法先确认分母有效，杜绝除零与 NaN 扩散。
 */
class PatterncardFormHost {

    /**
     * 主入口：越界只返回错误码结果，数值回退安全值。
     * 适用条件：孔数为非负整数，板长与板厚均为有限正数且不超上限。
     */
    fun evaluate(input: PatterncardFormInput): PatterncardFormResult {
        val fault = faultCode(input)
        if (fault != FORM_OK) {
            return fail(fault, faultMessage(fault))
        }

        // 校验通过后再进入计算段，错误输入不会触达任何除法。
        val patterns = countPatterns(input.holes)
        val density = calcHoleDensity(input)
        val weight = calcBoardWeight(input)
        val stiffness = calcStiffness(input)
        val stiffnessGrade = gradeStiffness(stiffness)
        val swap = calcSwapSeconds(input)
        val swapGrade = gradeSwap(swap)
        return PatterncardFormResult(
            patternCount = patterns,
            holeDensity = density,
            boardWeight = weight,
            stiffness = stiffness,
            stiffnessGrade = stiffnessGrade,
            swapSeconds = swap,
            swapGrade = swapGrade,
            errorCode = FORM_OK,
            message = "形制可计算"
        )
    }

    /** 批量入口：逐块计算，保留原顺序；单块非法不影响其余块。 */
    fun evaluateAll(inputs: List<PatterncardFormInput>): List<PatterncardFormResult> {
        return inputs.map { evaluate(it) }
    }

    /** 预检入口：只返回错误码不计算派生值，供表单实时校验与批量筛脏。 */
    fun validateCode(input: PatterncardFormInput): Int {
        return faultCode(input)
    }

    /** 孔位余量：距单板孔数上限还剩多少；越界时余量为负，供扩容提示使用。 */
    fun holeCapacityMargin(input: PatterncardFormInput): Int {
        return PatterncardFormLimits.MAX_HOLES - input.holes
    }

    /**
     * 集中校验：返回首个命中的错误码，全部通过返回 FORM_OK。
     * 为什么抽成私有函数：evaluate 与 validateCode 共用同一套边界，避免两处判断漂移。
     */
    private fun faultCode(input: PatterncardFormInput): Int {
        if (input.holes < 0) return FORM_ERR_HOLES
        if (input.holes > PatterncardFormLimits.MAX_HOLES) return FORM_ERR_OVERSIZE
        if (!input.length.isFinite()) return FORM_ERR_LENGTH
        if (input.length <= 0.0) return FORM_ERR_LENGTH
        if (input.length > PatterncardFormLimits.MAX_LENGTH) return FORM_ERR_OVERSIZE
        if (!input.thickness.isFinite()) return FORM_ERR_THICKNESS
        if (input.thickness <= 0.0) return FORM_ERR_THICKNESS
        if (input.thickness > PatterncardFormLimits.MAX_THICKNESS) return FORM_ERR_OVERSIZE
        return FORM_OK
    }

    /** 错误码转可读说明，与校验分支一一对应，便于结果回查。 */
    private fun faultMessage(code: Int): String {
        return when (code) {
            FORM_ERR_HOLES -> "孔数为负，非法孔位"
            FORM_ERR_LENGTH -> "板长非法或非有限"
            FORM_ERR_THICKNESS -> "板厚非法或非有限"
            FORM_ERR_OVERSIZE -> "参数超过形制上限"
            else -> "形制可计算"
        }
    }

    /**
     * 单板纹样数：每孔对应一枚纹针，单板可表达的纹样段位等于有效孔位总数。
     * 孔数为 0 视为空白板，纹样数记 0，不编造默认纹样。
     */
    private fun countPatterns(holes: Int): Int {
        return if (holes <= 0) 0 else holes
    }

    /**
     * 孔位密度：单位板长上的孔数，反映排针疏密。
     * 为什么这样算：孔位是否拥挤要看相对板长而不是绝对孔数，故用孔数除以板长；
     * 适用条件：板长已确认大于 0，此处除法不会除零。
     */
    private fun calcHoleDensity(input: PatterncardFormInput): Double {
        return input.holes / input.length
    }

    /**
     * 估算板重：板长乘板厚得相对体积，再乘单位体积系数。
     * 为什么这样算：换板搬运成本与板重相关，板厚板长越大越沉；本层只给相对重量，
     * 不引入绝对材质密度，避免依赖外部材料表。
     */
    private fun calcBoardWeight(input: PatterncardFormInput): Double {
        val volume = input.length * input.thickness
        return volume * PatterncardFormLimits.UNIT_WEIGHT
    }

    /**
     * 板链刚度：以厚长比为骨架，孔位咬合越多链节联动越紧，刚度随之加成。
     * 为什么这样算：板越厚抗弯越强、板越长越软，故刚度与厚长比同向；
     * 孔位通过链节咬合参与整体刚性，按 1% 每孔的轻系数叠加，避免孔数主导刚度。
     * 适用条件：板长已确认大于 0，此处除法不会除零。
     */
    private fun calcStiffness(input: PatterncardFormInput): Double {
        val ratio = input.thickness / input.length
        val interlock = 1.0 + input.holes * STIFFNESS_PER_HOLE
        val raw = ratio * interlock
        return raw.coerceIn(MIN_STIFFNESS, MAX_STIFFNESS)
    }

    /**
     * 刚度档位：按阈值四段映射，边界值归入较高一档。
     * 理由：达到阈值即视为具备该档刚性，避免临界板被低估抗弯表现。
     */
    private fun gradeStiffness(value: Double): String {
        return when {
            value >= StiffnessGrade.BOUND_VERY -> StiffnessGrade.VERY_RIGID
            value >= StiffnessGrade.BOUND_RIGID -> StiffnessGrade.RIGID
            value >= StiffnessGrade.BOUND_MEDIUM -> StiffnessGrade.MEDIUM
            else -> StiffnessGrade.SOFT
        }
    }

    /**
     * 换板耗时：基础翻板动作 + 逐孔对位成本 + 厚板搬运成本。
     * 为什么这样算：换板先要掀开链板（基础耗时），孔越多对位越久，板越厚搬抬越慢；
     * 三项叠加后再钳制上限，避免单块板耗时被放大到不合理区间。
     */
    private fun calcSwapSeconds(input: PatterncardFormInput): Double {
        val base = SWAP_BASE_SECONDS
        val holeCost = input.holes * SWAP_PER_HOLE_SECONDS
        val thicknessCost = input.thickness * SWAP_PER_THICKNESS_SECONDS
        val raw = base + holeCost + thicknessCost
        return raw.coerceIn(MIN_SWAP_SECONDS, MAX_SWAP_SECONDS)
    }

    /** 耗时档位：按秒数四段映射，边界值归入较快一档，偏保守估时。 */
    private fun gradeSwap(value: Double): String {
        return when {
            value >= SwapGrade.BOUND_VERY -> SwapGrade.VERY_SLOW
            value >= SwapGrade.BOUND_SLOW -> SwapGrade.SLOW
            value >= SwapGrade.BOUND_NORMAL -> SwapGrade.NORMAL
            else -> SwapGrade.FAST
        }
    }

    /** 构造失败结果：数值回退 0，档位回退空串，错误码与原因落字段，保证确定对象。 */
    private fun fail(code: Int, reason: String): PatterncardFormResult {
        return PatterncardFormResult(0, 0.0, 0.0, 0.0, "", 0.0, "", code, reason)
    }

    companion object {
        /** 每孔咬合刚度系数：轻叠加，不抢厚长比的主权重。 */
        private const val STIFFNESS_PER_HOLE = 0.01
        /** 刚度量纲下限。 */
        private const val MIN_STIFFNESS = 0.0
        /** 刚度量纲上限。 */
        private const val MAX_STIFFNESS = 100.0
        /** 翻板基础耗时（秒）。 */
        private const val SWAP_BASE_SECONDS = 0.4
        /** 逐孔对位耗时（秒/孔）。 */
        private const val SWAP_PER_HOLE_SECONDS = 0.02
        /** 板厚搬运耗时（秒/分）。 */
        private const val SWAP_PER_THICKNESS_SECONDS = 0.15
        /** 单板耗时下限（秒）。 */
        private const val MIN_SWAP_SECONDS = 0.0
        /** 单板耗时上限（秒）：超过按此值钳制。 */
        private const val MAX_SWAP_SECONDS = 60.0
    }
}
