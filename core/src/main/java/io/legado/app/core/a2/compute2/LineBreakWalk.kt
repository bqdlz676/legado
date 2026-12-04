package io.legado.app.core.a2.compute2

/**
 * 一次行走的汇总报告：片段序列、累计宽度、最长行宽与超宽行数。
 *
 * @param segments 切分出的行片段序列
 * @param totalWidth 全部片段宽度之和
 * @param longestWidth 片段中的最大单行宽度；无记录为 0
 * @param overflowCount 记 Clamped 的超宽片段条数
 * @param state 整次行走落到的三态
 */
data class WalkReport(
    val segments: List<LineSegment>,
    val totalWidth: Double,
    val longestWidth: Double,
    val overflowCount: Int,
    val state: MeasureState,
)

/**
 * 行断行行走器：宽度累加器之上的第二支路门面，按行走视角汇总切分结果。
 *
 * 为什么再包一层：累加器回答「每个字多宽、每段落到哪」，排版调度需要的是「这一整段
 * 走下来最长行多宽、有几处超宽」的汇总口径；两个口径分开，避免核心件被报表逻辑撑大。
 */
object LineBreakWalk {

    /**
     * 行走整段文本并出报告。
     *
     * 委托 [TextWidthAccumulator.splitByBudget] 完成切分，报告状态沿用切分结果；
     * 切分结果为空表时（理论上兜底片段不为空），最长行宽记 0、超宽计数记 0，不除零、
     * 不出空白态。
     */
    fun walk(text: CharSequence, budget: Double, widthOf: (Char) -> Double): WalkReport {
        val outcome = TextWidthAccumulator.splitByBudget(text, budget, widthOf)
        val segments = outcome.value
        val total = segments.sumOf { it.width }
        val longest = segments.maxByOrNull { it.width }?.width ?: 0.0
        val overflow = segments.count { it.state == MeasureState.Clamped }
        return WalkReport(
            segments = segments,
            totalWidth = total,
            longestWidth = longest,
            overflowCount = overflow,
            state = outcome.state,
        )
    }

    /**
     * 第二支路：在光标 [cursor] 附近找不超预算的断点下标。
     *
     * 从起点累计宽度，找到累计宽度首次逼近但不超过预算的位置；光标越界、文本为空或
     * 预算非法时返回兜底下标 0，状态记 Invalid，不抛异常。累计不出任何可用字符时
     * 记 Clamped，断点停在起点。
     */
    fun breakAtCursor(
        text: CharSequence,
        cursor: Int,
        budget: Double,
        widthOf: (Char) -> Double,
    ): MeasureOutcome<Int> {
        if (text.isEmpty() || cursor < 0 || cursor > text.length || budget.isNaN()) {
            return MeasureOutcome(0, MeasureState.Invalid, "光标或文本非法")
        }
        val budgetOutcome = TextWidthAccumulator.clampBudget(budget)
        if (budgetOutcome.state == MeasureState.Invalid) {
            return MeasureOutcome(0, MeasureState.Invalid, "预算非法")
        }
        val limit = budgetOutcome.value
        var width = 0.0
        var cut = 0
        val upper = minOf(cursor, text.length)
        for (i in 0 until upper) {
            val m = TextWidthAccumulator.measureChar(text[i], widthOf)
            if (width + m.value <= limit) {
                width += m.value
                cut = i + 1
            } else {
                break
            }
        }
        val state = if (cut == 0) MeasureState.Clamped else MeasureState.Assumed
        return MeasureOutcome(cut, state, "光标附近断点核定完成")
    }

    /**
     * 统计一段文本里超出预算的字符宽度总量，供降级排版判断是否需要缩字号。
     *
     * 预算非法时兜底超额量 0 并记 Invalid；否则把所有超过预算的片段宽度并入超额量。
     */
    fun overflowVolume(text: CharSequence, budget: Double, widthOf: (Char) -> Double): MeasureOutcome<Double> {
        val report = walk(text, budget, widthOf)
        if (report.state == MeasureState.Invalid) {
            return MeasureOutcome(0.0, MeasureState.Invalid, "行走结果非法，超额量兜底 0")
        }
        val excess = report.segments
            .filter { it.state == MeasureState.Clamped }
            .sumOf { it.width - budget.coerceAtLeast(0.0) }
        val state = if (excess > 0.0) MeasureState.Clamped else MeasureState.Assumed
        return MeasureOutcome(excess, state, "超额宽度汇总完成")
    }
}
