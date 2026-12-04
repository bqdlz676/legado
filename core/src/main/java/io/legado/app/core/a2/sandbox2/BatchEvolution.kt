package io.legado.app.core.a2.sandbox2

/**
 * 批量演化报告。
 *
 * @param steps 每步演化报告序列
 * @param finalState 末步种群状态
 * @param clampLowCount 夹到下限的步数
 * @param clampHighCount 夹到上限的步数
 * @param seedFallbackCount 种子序列缺位、按 0 补位的步数
 * @param verdict 整批三态判定：任一步 invalid 即 invalid，否则有夹取即 clamped
 */
data class BatchReport(
    val steps: List<EvolutionReport>,
    val finalState: PopulationState,
    val clampLowCount: Int,
    val clampHighCount: Int,
    val seedFallbackCount: Int,
    val verdict: Sandbox2Verdict,
)

/**
 * 批量推进器：按注入种子序列连续推进指定步数，汇总夹取与缺位计数。
 *
 * 为什么批量层只编排不成长规则：生长率调制与上下限夹取归 [EvolutionStep]，本件只负责
 * 种子喂入、步数循环与计数汇总；改生长口径不动批量编排，反之亦然。
 */
object BatchEvolution {

    /**
     * 连续推进 [stepCount] 步。
     *
     * @param initial 初始种群状态
     * @param stepCount 推进步数（必须为正）
     * @param seeds 注入种子序列，缺位按 0 补
     * @param minPop 种群下限
     * @param maxPop 种群上限
     * @param growthRate 基础生长率
     * @param bias 外部偏置
     */
    fun run(
        initial: PopulationState,
        stepCount: Int,
        seeds: List<Int>,
        minPop: Double,
        maxPop: Double,
        growthRate: Double,
        bias: Double,
    ): BatchReport {
        val invalid = stepCount <= 0 || minPop.isNaN() || maxPop.isNaN() || maxPop < minPop

        if (invalid) {
            return BatchReport(
                steps = emptyList(),
                finalState = initial,
                clampLowCount = 0,
                clampHighCount = 0,
                seedFallbackCount = 0,
                verdict = Sandbox2Verdict.Invalid,
            )
        }

        var current = initial
        val reports = mutableListOf<EvolutionReport>()
        var lowCount = 0
        var highCount = 0
        var fallbackCount = 0

        for (index in 0 until stepCount) {
            val hasSeed = index < seeds.size
            val seed = seeds.getOrElse(index) { 0 }
            if (!hasSeed) {
                fallbackCount++
            }
            val report = EvolutionStep.step(current, minPop, maxPop, seed, growthRate, bias)
            reports += report
            current = report.state
            if (report.clampedLow) {
                lowCount++
            }
            if (report.clampedHigh) {
                highCount++
            }
        }

        val verdict = when {
            reports.any { it.verdict == Sandbox2Verdict.Invalid } -> Sandbox2Verdict.Invalid
            lowCount + highCount > 0 -> Sandbox2Verdict.Clamped
            else -> Sandbox2Verdict.Assumed
        }
        return BatchReport(
            steps = reports,
            finalState = current,
            clampLowCount = lowCount,
            clampHighCount = highCount,
            seedFallbackCount = fallbackCount,
            verdict = verdict,
        )
    }
}
