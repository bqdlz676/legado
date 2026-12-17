package io.legado.app.core.a2.sandbox2

/**
 * 沙箱演化域三态判定。
 *
 * 为什么独立成 sealed：每步种群推进都要区分「原值生长」「夹到上下限」「非法兜底」，
 * 批量层按分支汇总，不靠布尔标志拼三态；封成 sealed 后穷举编译期可查。
 */
sealed interface Sandbox2Verdict {

    /** 生长后种群落在上下限之内，原值采用。 */
    object Assumed : Sandbox2Verdict

    /** 生长结果越过上下限，被夹到边界。 */
    object Clamped : Sandbox2Verdict

    /** 输入非法（负种群、上下限倒置、NaN 等），状态原样回退，口径不可信。 */
    object Invalid : Sandbox2Verdict
}

/**
 * 种群状态快照。
 *
 * @param population 当前种群规模
 * @param step 已推进步数
 * @param seedUsed 本步消耗的种子值（序列由外部注入，本件不持有随机源）
 */
data class PopulationState(
    val population: Double,
    val step: Int,
    val seedUsed: Int,
)

/**
 * 单步演化报告。
 *
 * @param state 推进后的种群状态
 * @param previous 推进前种群规模
 * @param growth 本步实际生长率（种子调制后）
 * @param clampedLow 是否夹到下限
 * @param clampedHigh 是否夹到上限
 * @param verdict 本步三态判定
 */
data class EvolutionReport(
    val state: PopulationState,
    val previous: Double,
    val growth: Double,
    val clampedLow: Boolean,
    val clampedHigh: Boolean,
    val verdict: Sandbox2Verdict,
)

/**
 * 单步演化推进器：按注入种子序列调制生长率，并把种群夹在上下限之间。
 *
 * 为什么随机源外置：本件不调任何 Random，种子由上层按序列逐个喂入；同一种子序列复跑
 * 结果完全一致，沙盘回放与单测才可重放。
 */
object EvolutionStep {

    /** 种子取模跨度：把任意种子压到 [0, span) 再折算调制量。 */
    private const val SEED_SPAN = 7

    /** 种子调制幅度上限：在基础生长率上叠加的最大偏移。 */
    private const val SEED_SWING = 0.1

    /**
     * 推进一步。
     *
     * @param current 当前种群状态
     * @param minPop 种群下限（不得为负）
     * @param maxPop 种群上限（不得低于下限）
     * @param seed 本步注入种子
     * @param growthRate 基础生长率
     * @param bias 外部偏置（如环境压力修正）
     */
    fun step(
        current: PopulationState,
        minPop: Double,
        maxPop: Double,
        seed: Int,
        growthRate: Double,
        bias: Double,
    ): EvolutionReport {
        val invalid = minPop.isNaN() || maxPop.isNaN() || growthRate.isNaN() || bias.isNaN() ||
            minPop < 0.0 || maxPop < minPop ||
            current.population < 0.0 || current.population.isNaN()

        if (invalid) {
            return EvolutionReport(
                state = current,
                previous = current.population,
                growth = 0.0,
                clampedLow = false,
                clampedHigh = false,
                verdict = Sandbox2Verdict.Invalid,
            )
        }

        // 零号种子（含批量缺位补位的 0）为无调制中性值，偏移从 0 起按取模比例叠加。
        val seedDelta = (seed % SEED_SPAN).toDouble() / SEED_SPAN * SEED_SWING
        val growth = growthRate + seedDelta + bias
        val raw = current.population * (1.0 + growth)

        var next = raw
        var low = false
        var high = false
        if (next < minPop) {
            next = minPop
            low = true
        }
        if (next > maxPop) {
            next = maxPop
            high = true
        }

        val verdict = if (low || high) {
            Sandbox2Verdict.Clamped
        } else {
            Sandbox2Verdict.Assumed
        }
        val state = PopulationState(next, current.step + 1, seed)
        return EvolutionReport(
            state = state,
            previous = current.population,
            growth = growth,
            clampedLow = low,
            clampedHigh = high,
            verdict = verdict,
        )
    }
}
