package io.legado.app.core.graph.settle.stop

/**
 * 步数预算回执（不可变）。
 * @param step 当前已执行步数（从 0 起）。
 * @param maxSteps 有效步数上限；入参非正已回落默认值。
 * @param exhausted 是否用尽预算。
 * @param remaining 剩余可走步数；用尽记 0。
 */
data class StepLedger(
    val step: Int,
    val maxSteps: Int,
    val exhausted: Boolean,
    val remaining: Int,
)

/**
 * 步数上限核算（纯函数内核）。
 *
 * 为什么单独成件：步数预算与位移阈值是两条独立收敛闸，分开核算便于单测与复用；
 * 上限兜底集中在此，调用方不必各自判非正。
 */
object StepBudget {

    /** 默认步数上限：防止极端布局在阈值附近长期不收敛。 */
    internal const val DEFAULT_MAX_STEPS = 500

    /**
     * 核算当前步数是否用尽。
     * 边界口径：[maxSteps] <= 0 回落默认值；[step] < 0 按 0 计；用尽后剩余记 0。
     */
    fun evaluate(step: Int, maxSteps: Int = DEFAULT_MAX_STEPS): StepLedger {
        val safeMax = if (maxSteps <= 0) DEFAULT_MAX_STEPS else maxSteps
        val safeStep = if (step < 0) 0 else step
        val exhausted = safeStep >= safeMax
        val remaining = if (exhausted) 0 else safeMax - safeStep
        return StepLedger(safeStep, safeMax, exhausted, remaining)
    }

    /** 步数是否用尽；等价于 [evaluate] 的 exhausted 标记，供快速判断。 */
    fun exhausted(step: Int, maxSteps: Int = DEFAULT_MAX_STEPS): Boolean =
        evaluate(step, maxSteps).exhausted
}
