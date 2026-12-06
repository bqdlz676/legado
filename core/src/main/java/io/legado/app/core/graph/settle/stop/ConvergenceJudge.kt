package io.legado.app.core.graph.settle.stop

/**
 * 收敛结论密封态（不可变回执）。
 */
sealed interface ConvergenceOutcome {
    /** 已执行步数。 */
    val stepsUsed: Int

    /** 本帧总位移。 */
    val totalDisplacement: Float

    /** 是否因步数上限截断返回；位移达标为 false，超预算为 true。 */
    val capped: Boolean

    /** 位移达标，正常收敛。 */
    data class Converged(
        override val stepsUsed: Int,
        override val totalDisplacement: Float,
        override val capped: Boolean,
        val nowMs: Long,
    ) : ConvergenceOutcome

    /** 尚未收敛，继续迭代。 */
    data class StillRunning(
        override val stepsUsed: Int,
        override val totalDisplacement: Float,
        val remainingSteps: Int,
    ) : ConvergenceOutcome {
        override val capped: Boolean = false
    }
}

/**
 * 收敛留痕（DUP：与 force / collide 包内同名 `Trace` 按 FQN 隔离，互不 import）。
 * @param stepsUsed 已执行步数。
 * @param totalDisplacement 本帧总位移。
 * @param capped 是否步数上限截断。
 * @param nowMs 调用方带入的时刻（毫秒）；本包不读系统钟。
 */
data class Trace(
    val stepsUsed: Int,
    val totalDisplacement: Float,
    val capped: Boolean,
    val nowMs: Long,
)

/**
 * 收敛判定主件（纯函数内核）。
 *
 * 判定顺序：先查步数预算（超限即按已收敛返回并打 capped 标记，避免死循环），
 * 再查总位移阈值；两条闸任一满足即停，都不满足继续跑。
 */
object ConvergenceJudge {

    /**
     * 对当前帧样本与步数做收敛判定。
     *
     * 边界口径：
     * - 步数用尽 → [ConvergenceOutcome.Converged] 且 capped=true（超限按已收敛返回）；
     * - 总位移低于阈值 → [ConvergenceOutcome.Converged] 且 capped=false；
     * - 其余 → [ConvergenceOutcome.StillRunning]，带回剩余步数；
     * - 空样本表总位移记 0；阈值/步数上限的兜底口径见 [DisplacementBudget] 与 [StepBudget]；
     * - [nowMs] 由调用方带入，本件内部禁止取系统钟。
     */
    fun judge(
        samples: List<MotionSample>,
        step: Int,
        maxSteps: Int,
        threshold: Float,
        nowMs: Long,
    ): ConvergenceOutcome {
        val budget = DisplacementBudget.total(samples)
        val ledger = StepBudget.evaluate(step, maxSteps)

        if (ledger.exhausted) {
            return ConvergenceOutcome.Converged(
                stepsUsed = ledger.step,
                totalDisplacement = budget.totalDisplacement,
                capped = true,
                nowMs = nowMs,
            )
        }
        if (DisplacementBudget.isUnderThreshold(budget.totalDisplacement, threshold)) {
            return ConvergenceOutcome.Converged(
                stepsUsed = ledger.step,
                totalDisplacement = budget.totalDisplacement,
                capped = false,
                nowMs = nowMs,
            )
        }
        return ConvergenceOutcome.StillRunning(
            stepsUsed = ledger.step,
            totalDisplacement = budget.totalDisplacement,
            remainingSteps = ledger.remaining,
        )
    }

    /**
     * 生成判定留痕：结论字段回写进 [Trace]，供上层画像与验收对照。
     */
    fun trace(outcome: ConvergenceOutcome, nowMs: Long): Trace = when (outcome) {
        is ConvergenceOutcome.Converged -> Trace(outcome.stepsUsed, outcome.totalDisplacement, outcome.capped, nowMs)
        is ConvergenceOutcome.StillRunning -> Trace(outcome.stepsUsed, outcome.totalDisplacement, false, nowMs)
    }
}
