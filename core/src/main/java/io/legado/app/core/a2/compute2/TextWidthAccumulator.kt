package io.legado.app.core.a2.compute2

/**
 * 文本度量三态结果契约。
 *
 * 为什么把失败路径压成三态而不是抛异常：core 是可被纯 JVM 复用的功能内核，度量处于排版
 * 热路径，一次非法输入不应打断整段排版；调用方按状态分支兜底，而不是靠 try/catch 兜底。
 */
sealed class MeasureState {

    /** 输入可解析，但缺失项按内置假设补齐（如宽度表缺省走默认字宽）。 */
    object Assumed : MeasureState()

    /** 数值越过合法区间，已夹取到边界后继续计算。 */
    object Clamped : MeasureState()

    /** 输入非法（非数值、空预算、宽度表返回负值等），value 为兜底值，结果不可信。 */
    object Invalid : MeasureState()
}

/**
 * 带三态标记的度量结果。
 *
 * @param value 兜底后的可用值；即使 Invalid 也保证是非空、可继续参与计算的默认值
 * @param state 本次判定落到的三态之一
 * @param note 判定原因的简短说明，供上层日志与画像归类
 */
data class MeasureOutcome<T>(val value: T, val state: MeasureState, val note: String)

/**
 * 单字符度量记录：字符本体、核定宽度与状态。
 *
 * @param char 被度量的字符
 * @param width 核定后的字宽（兜底后的值）
 * @param state 该字符宽度的判定状态
 */
data class CharMeasure(
    val char: Char,
    val width: Double,
    val state: MeasureState,
)

/**
 * 一行切分片段。
 *
 * @param start 片段在原文本中的起始下标（含）
 * @param end 片段结束下标（不含）
 * @param width 片段核定总宽度
 * @param state 片段状态：超宽单字回退记 Clamped，非法输入记 Invalid
 */
data class LineSegment(
    val start: Int,
    val end: Int,
    val width: Double,
    val state: MeasureState,
)

/**
 * 文本宽度累加器：字符宽度累计、行宽预算切分、超宽回退的纯算术实现。
 *
 * 为什么不持有字号、字体等平台上下文：字宽由调用方通过 [widthOf] 注入，本件只做累计与
 * 切分算术，保证同一套逻辑在纯 JVM 单测与 Android 排版两路复用，不碰平台字体度量 API。
 */
object TextWidthAccumulator {

    /** 未知 / 兜底字符的默认字宽，单位与注入的宽度表保持一致。 */
    const val FALLBACK_CHAR_WIDTH: Double = 1.0

    /** 全角字符的参考宽度，宽度表缺省时按此与半角字符区分量级。 */
    const val FULL_WIDTH: Double = 2.0

    /** 行宽预算硬上限：超过此值按夹取处理，避免浮点发散把预算撑到无穷大。 */
    const val MAX_BUDGET: Double = 10_000.0

    /** 单字宽度低于该值视为宽度表缺省，记 Assumed 并按兜底宽度计。 */
    private const val ZERO_WIDTH_EPSILON: Double = 1e-12

    /**
     * 核定单个字符宽度。
     *
     * 宽度表返回负值或非数值判 Invalid 并回退默认宽度；返回零宽视为缺省，记 Assumed；
     * 其余情况按宽度表直出，记 Assumed。
     */
    fun measureChar(ch: Char, widthOf: (Char) -> Double): MeasureOutcome<Double> {
        val raw = widthOf(ch)
        if (raw.isNaN()) {
            return MeasureOutcome(FALLBACK_CHAR_WIDTH, MeasureState.Invalid, "宽度表返回非数值")
        }
        if (raw < 0.0) {
            return MeasureOutcome(FALLBACK_CHAR_WIDTH, MeasureState.Invalid, "宽度表返回负值")
        }
        if (raw <= ZERO_WIDTH_EPSILON) {
            return MeasureOutcome(FALLBACK_CHAR_WIDTH, MeasureState.Assumed, "宽度表返回零宽，按兜底假设")
        }
        return MeasureOutcome(raw, MeasureState.Assumed, "宽度表直接给出")
    }

    /**
     * 累计整段文本宽度。
     *
     * 空文本判 Invalid 兜底 0，不产出空白态；逐字累计中只要出现一条 Invalid，整段结果
     * 即记 Invalid，但已累计出的宽度仍作为兜底值返回，供上层降级展示。
     */
    fun accumulate(text: CharSequence, widthOf: (Char) -> Double): MeasureOutcome<Double> {
        if (text.isEmpty()) {
            return MeasureOutcome(0.0, MeasureState.Invalid, "空文本无宽度可累计")
        }
        var total = 0.0
        var sawInvalid = false
        for (i in text.indices) {
            val m = measureChar(text[i], widthOf)
            if (m.state == MeasureState.Invalid) {
                sawInvalid = true
            }
            total += m.value
        }
        val state = if (sawInvalid) MeasureState.Invalid else MeasureState.Assumed
        return MeasureOutcome(total, state, "逐字累计完成")
    }

    /**
     * 核定行宽预算。
     *
     * 非数值或非正预算判 Invalid 兜底 0；预算超过 [MAX_BUDGET] 夹取到上限并记 Clamped；
     * 合法区间内原值返回，记 Assumed。
     */
    fun clampBudget(budget: Double): MeasureOutcome<Double> {
        if (budget.isNaN()) {
            return MeasureOutcome(0.0, MeasureState.Invalid, "预算为非数值")
        }
        if (budget <= 0.0) {
            return MeasureOutcome(0.0, MeasureState.Invalid, "预算非正")
        }
        if (budget > MAX_BUDGET) {
            return MeasureOutcome(MAX_BUDGET, MeasureState.Clamped, "预算超上限已夹取")
        }
        return MeasureOutcome(budget, MeasureState.Assumed, "预算在合法区间")
    }

    /**
     * 按预算贪心切分文本为多行片段。
     *
     * 单个字符就超过预算时走超宽回退：该字独占一行并记 Clamped，后续字符照常入列；
     * 预算非法或文本为空时返回单条兜底片段（start=0,end=0,width=0），不抛异常、不返回空表。
     */
    fun splitByBudget(
        text: CharSequence,
        budget: Double,
        widthOf: (Char) -> Double,
    ): MeasureOutcome<List<LineSegment>> {
        val budgetOutcome = clampBudget(budget)
        if (budgetOutcome.state == MeasureState.Invalid || text.isEmpty()) {
            val fallback = listOf(LineSegment(0, 0, 0.0, MeasureState.Invalid))
            val reason = if (budgetOutcome.state == MeasureState.Invalid) "预算非法" else "空文本"
            return MeasureOutcome(fallback, MeasureState.Invalid, "$reason，返回兜底片段")
        }
        val limit = budgetOutcome.value
        val segments = mutableListOf<LineSegment>()
        var lineStart = 0
        var lineWidth = 0.0
        var sawClamped = false
        var sawInvalid = false
        var i = 0
        while (i < text.length) {
            val m = measureChar(text[i], widthOf)
            val w = m.value
            if (m.state == MeasureState.Invalid) {
                sawInvalid = true
            }
            when {
                w > limit -> {
                    // 超宽回退：先把已攒的行落盘，再把超宽字独占一行。
                    if (lineWidth > 0.0) {
                        segments.add(LineSegment(lineStart, i, lineWidth, MeasureState.Assumed))
                        lineStart = i
                        lineWidth = 0.0
                    }
                    segments.add(LineSegment(i, i + 1, w, MeasureState.Clamped))
                    sawClamped = true
                    i++
                    lineStart = i
                }
                lineWidth + w <= limit -> {
                    lineWidth += w
                    i++
                }
                else -> {
                    segments.add(LineSegment(lineStart, i, lineWidth, MeasureState.Assumed))
                    lineStart = i
                    lineWidth = w
                    i++
                }
            }
        }
        if (lineStart < text.length) {
            segments.add(LineSegment(lineStart, text.length, lineWidth, MeasureState.Assumed))
        }
        val state = when {
            sawInvalid -> MeasureState.Invalid
            sawClamped -> MeasureState.Clamped
            else -> MeasureState.Assumed
        }
        return MeasureOutcome(segments, state, "贪心切分完成")
    }

    /**
     * 超宽回退宽度：单字超预算时，回退后的可用绘制宽度取预算与字宽的较小值，避免越界绘制。
     *
     * 输入含非数值或非正判 Invalid 兜底 0；字宽未超预算时原值返回；超预算取较小值记 Clamped。
     */
    fun overWideFallback(overWideWidth: Double, budget: Double): MeasureOutcome<Double> {
        if (overWideWidth.isNaN() || budget.isNaN()) {
            return MeasureOutcome(0.0, MeasureState.Invalid, "回退输入含非数值")
        }
        if (overWideWidth <= 0.0 || budget <= 0.0) {
            return MeasureOutcome(0.0, MeasureState.Invalid, "回退输入非正")
        }
        if (overWideWidth > budget) {
            return MeasureOutcome(budget, MeasureState.Clamped, "超宽回退取预算上限")
        }
        return MeasureOutcome(overWideWidth, MeasureState.Assumed, "字宽未超预算，原值返回")
    }
}
