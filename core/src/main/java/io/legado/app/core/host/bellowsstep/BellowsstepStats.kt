package io.legado.app.core.host.bellowsstep

/**
 * 锻打阶位统计画像：跨多轮累计，出参只读快照。
 * 为什么统计与判定分开：单次回执回答“这一锤落哪阶”，画像回答“这批锤次分布在哪几阶”，
 * 判定器保持纯函数，累计器独立可单测。
 */
data class BellowsstepStats(
    /** 累计判定轮次：含合法与非法。 */
    val rounds: Int,

    /** 合法轮次：错误码为 OK 的条数。 */
    val validRounds: Int,

    /** 非法轮次：错误码非 OK 的条数。 */
    val invalidRounds: Int,

    /** 各阶命中轮次：按五阶归类，看工序力度分布。 */
    val tierBreakdown: Map<StepTier, Int>,

    /** 恰好压界轮次：贴边界的锤次单列，提示力度档位贴着临界。 */
    val boundaryHits: Int,

    /** 非法原因分档计数：按坏参类型归类。 */
    val invalidBreakdown: Map<StepErrorCode, Int>,

    /** 合法轮力度累计：供平均力度折算。 */
    val forceSum: Double,

    /** 命中最多的阶位：无合法轮时回退 TAP 占位，永不为 null。 */
    val topTier: StepTier,

    /** 命中最多阶位的轮次：与 [topTier] 成对出。 */
    val maxTierHits: Int
) {
    companion object {
        /** 空画像：尚未记录时的确定初值，字段永不为 null。 */
        val Empty: BellowsstepStats = BellowsstepStats(
            rounds = 0,
            validRounds = 0,
            invalidRounds = 0,
            tierBreakdown = emptyMap(),
            boundaryHits = 0,
            invalidBreakdown = emptyMap(),
            forceSum = 0.0,
            topTier = StepTier.TAP,
            maxTierHits = 0
        )

        /** 拼装快照：Map 拷贝为不可变，外部改动不影响累计器内部状态。 */
        fun snapshot(
            rounds: Int,
            validRounds: Int,
            invalidRounds: Int,
            tierBreakdown: Map<StepTier, Int>,
            boundaryHits: Int,
            invalidBreakdown: Map<StepErrorCode, Int>,
            forceSum: Double,
            topTier: StepTier,
            maxTierHits: Int
        ): BellowsstepStats = BellowsstepStats(
            rounds = rounds,
            validRounds = validRounds,
            invalidRounds = invalidRounds,
            tierBreakdown = tierBreakdown.toMap(),
            boundaryHits = boundaryHits,
            invalidBreakdown = invalidBreakdown.toMap(),
            forceSum = forceSum,
            topTier = topTier,
            maxTierHits = maxTierHits
        )
    }

    /** 平均力度：合法轮为分母；无合法轮回退 0.0，不做除零。 */
    val avgForce: Double
        get() = if (validRounds == 0) 0.0 else forceSum / validRounds

    /** 合法占比：非法轮不计入力度分布，上层据此判断批次输入可靠性。 */
    val validRatio: Double
        get() = if (rounds == 0) 0.0 else validRounds.toDouble() / rounds

    /** 指定阶位的命中轮次：无记录时回退 0。 */
    fun countOf(tier: StepTier): Int = tierBreakdown[tier] ?: 0
}

/**
 * 累计器：逐轮回执喂入，内部可变状态，对外只出只读快照。
 * 内部用可变 Map：每轮只改一个计数；快照时再拷贝成不可变画像。
 */
class BellowsstepStatsRecorder {

    private var rounds: Int = 0
    private var validRounds: Int = 0
    private var invalidRounds: Int = 0
    private var boundaryHits: Int = 0
    private var forceSum: Double = 0.0
    private val tierBreakdown: MutableMap<StepTier, Int> = mutableMapOf()
    private val invalidBreakdown: MutableMap<StepErrorCode, Int> = mutableMapOf()

    /**
     * 记录一轮判定回执。
     * 贴界轮次在合法轮内单列：压界不是错误，但说明力度正好卡在工序临界，需要在画像里可见。
     */
    fun record(result: StepResult) {
        rounds += 1
        if (result.errorCode == StepErrorCode.OK) {
            validRounds += 1
            forceSum += result.force
            tierBreakdown[result.tier] = (tierBreakdown[result.tier] ?: 0) + 1
            if (result.boundaryHit) boundaryHits += 1
        } else {
            invalidRounds += 1
            invalidBreakdown[result.errorCode] = (invalidBreakdown[result.errorCode] ?: 0) + 1
        }
    }

    /**
     * 当前命中最多的阶位：同分时按阶位次序取轻的一阶，保证结果确定可重放。
     * 为什么同分取轻阶：排序口径固定下来，避免同分时画像随遍历次序漂移。
     */
    private fun currentTop(): Pair<StepTier, Int> {
        if (tierBreakdown.isEmpty()) return StepTier.TAP to 0
        var bestTier = StepTier.TAP
        var bestCount = -1
        for (tier in StepTier.values()) {
            val count = tierBreakdown[tier] ?: 0
            if (count > bestCount) {
                bestCount = count
                bestTier = tier
            }
        }
        return bestTier to bestCount
    }

    /** 出快照：内部可变状态拷成 [BellowsstepStats]，之后再记录不影响旧快照。 */
    fun snapshot(): BellowsstepStats = BellowsstepStats.snapshot(
        rounds = rounds,
        validRounds = validRounds,
        invalidRounds = invalidRounds,
        tierBreakdown = tierBreakdown,
        boundaryHits = boundaryHits,
        invalidBreakdown = invalidBreakdown,
        forceSum = forceSum,
        topTier = currentTop().first,
        maxTierHits = currentTop().second
    )
}
