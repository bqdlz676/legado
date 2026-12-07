package io.legado.app.core.host.hammerheadblank

/**
 * 兜底统计画像：跨多轮累计，出参只读快照。
 * 画像回答“这些边界场景各触发了多少次、兜到哪一级”，便于回归时观察兜底路径是否被走到。
 */
data class HammerheadblankStats(
    /** 累计兜底轮次：每 resolve 一轮记一次。 */
    val rounds: Int,

    /** 各场景触发计数：六类病态输入分别归类。 */
    val scenarioBreakdown: Map<BlankScenario, Int>,

    /** 发生过回退的轮次：回退级别 ≥1，含托零、封顶、托底。 */
    val fallbackRounds: Int,

    /** 全参兜底轮次：回退级别为 2，多为 NaN 群。 */
    val fullFallbackRounds: Int,

    /** 错误码分档计数：按净化原因归类。 */
    val errorBreakdown: Map<BlankErrorCode, Int>,

    /** 派生量全有限的轮次：兜底口径要求每条回执都有限，此计数应等于总轮次。 */
    val finiteOutcomes: Int,

    /** 触发最多的场景：无记录时回退空坩埚占位，永不为 null。 */
    val mostFrequent: BlankScenario
) {
    companion object {
        /** 空画像：尚未记录时的确定初值，字段永不为 null。 */
        val Empty: HammerheadblankStats = HammerheadblankStats(
            rounds = 0,
            scenarioBreakdown = emptyMap(),
            fallbackRounds = 0,
            fullFallbackRounds = 0,
            errorBreakdown = emptyMap(),
            finiteOutcomes = 0,
            mostFrequent = BlankScenario.EMPTY_CRUCIBLE
        )

        /** 拼装快照：Map 拷贝为不可变，外部改动不影响累计器内部状态。 */
        fun snapshot(
            rounds: Int,
            scenarioBreakdown: Map<BlankScenario, Int>,
            fallbackRounds: Int,
            fullFallbackRounds: Int,
            errorBreakdown: Map<BlankErrorCode, Int>,
            finiteOutcomes: Int,
            mostFrequent: BlankScenario
        ): HammerheadblankStats = HammerheadblankStats(
            rounds = rounds,
            scenarioBreakdown = scenarioBreakdown.toMap(),
            fallbackRounds = fallbackRounds,
            fullFallbackRounds = fullFallbackRounds,
            errorBreakdown = errorBreakdown.toMap(),
            finiteOutcomes = finiteOutcomes,
            mostFrequent = mostFrequent
        )
    }

    /** 回退占比：无轮次时回退 0.0，不做除零。 */
    val fallbackRatio: Double
        get() = if (rounds == 0) 0.0 else fallbackRounds.toDouble() / rounds

    /** 指定场景触发次数：无记录回退 0。 */
    fun countOf(scenario: BlankScenario): Int = scenarioBreakdown[scenario] ?: 0
}

/**
 * 累计器：逐轮回执喂入，内部可变状态，对外只出只读快照。
 */
class HammerheadblankStatsRecorder {

    private var rounds: Int = 0
    private var fallbackRounds: Int = 0
    private var fullFallbackRounds: Int = 0
    private var finiteOutcomes: Int = 0
    private val scenarioBreakdown: MutableMap<BlankScenario, Int> = mutableMapOf()
    private val errorBreakdown: MutableMap<BlankErrorCode, Int> = mutableMapOf()

    /**
     * 记录一轮兜底回执。
     * 有限性单独计数：兜底口径的硬要求是任何路径不出现 NaN / 无穷，这一项留作回归核对。
     */
    fun record(outcome: BlankOutcome) {
        rounds += 1
        scenarioBreakdown[outcome.scenario] = (scenarioBreakdown[outcome.scenario] ?: 0) + 1
        errorBreakdown[outcome.errorCode] = (errorBreakdown[outcome.errorCode] ?: 0) + 1
        if (outcome.fallbackLevel >= 1) fallbackRounds += 1
        if (outcome.fallbackLevel == 2) fullFallbackRounds += 1
        if (isFinite(outcome)) finiteOutcomes += 1
    }

    /** 三项派生量与三项净化值都有限，才算一条合格兜底回执。 */
    private fun isFinite(outcome: BlankOutcome): Boolean = listOf(
        outcome.copperMassKg,
        outcome.peakTempC,
        outcome.deformationPerBlow,
        outcome.sanitizedVolume,
        outcome.sanitizedAirflow,
        outcome.sanitizedAnvil
    ).all { it.isFinite() }

    /**
     * 当前触发最多的场景：同分按枚举次序取先出现者，结果确定可重放。
     * 为什么固定同分口径：避免画像随遍历次序漂移，回归比对时名次稳定。
     */
    private fun currentTop(): BlankScenario {
        if (scenarioBreakdown.isEmpty()) return BlankScenario.EMPTY_CRUCIBLE
        var best = BlankScenario.EMPTY_CRUCIBLE
        var bestCount = -1
        for (scenario in BlankScenario.values()) {
            val count = scenarioBreakdown[scenario] ?: 0
            if (count > bestCount) {
                bestCount = count
                best = scenario
            }
        }
        return best
    }

    /** 出快照：内部可变状态拷成 [HammerheadblankStats]，之后再记录不影响旧快照。 */
    fun snapshot(): HammerheadblankStats = HammerheadblankStats.snapshot(
        rounds = rounds,
        scenarioBreakdown = scenarioBreakdown,
        fallbackRounds = fallbackRounds,
        fullFallbackRounds = fullFallbackRounds,
        errorBreakdown = errorBreakdown,
        finiteOutcomes = finiteOutcomes,
        mostFrequent = currentTop()
    )
}
