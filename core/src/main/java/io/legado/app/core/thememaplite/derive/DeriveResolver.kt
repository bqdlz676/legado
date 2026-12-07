package io.legado.app.core.thememaplite.derive

/**
 * 派生门面：明度阶成表 + 逐阶对比度拉修，sealed 收口。
 *
 * 分工：成表归 [RampBuilder]，拉修归 [ContrastPull]；本件只编排与非法入参收口。
 * 非法入参（阶数 ≤0、步长非正 / 非有限、阈值越界 [1,21]、步进上限 ≤0）落 [Invalid]，
 * 不就近夹取、不抛异常。纯函数、不可变出参；同输入两次结论逐项相等。
 */
object DeriveResolver {

    /** 对比度比理论下限：1.0 等于同色无对比，低于此值规格外。 */
    private const val MIN_RATIO: Double = 1.0

    /** 对比度比理论上限：黑白 21:1，超出即越界。 */
    private const val MAX_RATIO: Double = 21.0

    /** 派生封闭结果两态：[Derived] 成表（含拉修计数）；[Invalid] 规格外输入带理由。 */
    sealed interface DeriveOutcome {

        /** 成表成功：[steps] 次序与入参阶序一致；[corrected] 走过强制拉修的阶数。 */
        data class Derived(val steps: List<LightStep>, val corrected: Int) : DeriveOutcome

        /** 整表降级：入参规格外；[reason] 说明缺口口径，上层不得假装整表可用。 */
        data class Invalid(val reason: String) : DeriveOutcome
    }

    /**
     * 派生入口。
     *
     * @param baseArgb 基色 0xAARRGGBB
     * @param background 底色，对比度相对它计算
     * @param levels 阶数；≤0 落 Invalid
     * @param step 明度步长；非正 / 非有限落 Invalid
     * @param direction 抬浅 / 压深方向
     * @param threshold 对比下限，合法区间 [1,21]
     * @param maxSteps 单阶拉修步进上限；≤0 落 Invalid
     */
    fun derive(
        baseArgb: Int,
        background: Int,
        levels: Int,
        step: Double,
        direction: StepDirection,
        threshold: Double = ContrastPull.MIN_TEXT_CONTRAST,
        maxSteps: Int = 12,
    ): DeriveOutcome {
        // ① 阶数非正：无条目可排，拒入而不按单枚兜底。
        if (levels <= 0) {
            return DeriveOutcome.Invalid("阶数非正：$levels；须 > 0，不就近夹到 1 阶")
        }
        // ② 步长非法：非正或 NaN / ±Infinity 会污染整条明度轴，入口即拒。
        if (step <= 0.0 || !step.isFinite()) {
            return DeriveOutcome.Invalid("步长非法：$step；须为 0~1 有限值")
        }
        // ③ 阈值越界：低于 1 等于无对比，高于 21 超出 WCAG 理论极值。
        if (!threshold.isFinite() || threshold < MIN_RATIO || threshold > MAX_RATIO) {
            return DeriveOutcome.Invalid("对比度下限越界：$threshold；须在 [$MIN_RATIO, $MAX_RATIO]")
        }
        // ④ 步进上限非正：没有可行步长，拒入而不按 1 兜底。
        if (maxSteps <= 0) {
            return DeriveOutcome.Invalid("步进上限非正：$maxSteps；须 > 0")
        }

        val ramp = RampBuilder.ramp(baseArgb, levels, step, direction)
        val pulled = ramp.map { light ->
            val result = ContrastPull.pull(light.argb, background, threshold, maxSteps)
            // 拉修只改实色；明度字段保留成表目标档，供上层对照偏移量级。
            light.copy(argb = result.argb) to result.corrected
        }
        val steps = pulled.map { it.first }
        val corrected = pulled.count { it.second }
        return DeriveOutcome.Derived(steps = steps, corrected = corrected)
    }
}
