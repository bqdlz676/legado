package io.legado.app.core.a2.expr2

/**
 * 表达式求值画像只读快照。
 *
 * 为什么按故障分项计数：上层要对账「求值几次、除零 / 溢出 / 括号错配各几处」，
 * 混在一个错误总数里无法定位是哪一类兜底路径。
 *
 * @param evaluatedCount 求值调用次数
 * @param plainCount 正常态回执个数
 * @param assumedCount 推定态回执个数
 * @param clampedCount 钳制态回执个数
 * @param invalidCount 非法态回执个数
 * @param divZeroCount 除零失败次数
 * @param overflowCount 越界钳制次数
 * @param parenMismatchCount 括号未闭合推定收口次数
 */
data class ExprStats2(
    val evaluatedCount: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val divZeroCount: Int,
    val overflowCount: Int,
    val parenMismatchCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: ExprStats2 = ExprStats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            evaluatedCount: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
            divZeroCount: Int,
            overflowCount: Int,
            parenMismatchCount: Int,
        ): ExprStats2 = ExprStats2(
            evaluatedCount = evaluatedCount,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            divZeroCount = divZeroCount,
            overflowCount = overflowCount,
            parenMismatchCount = parenMismatchCount,
        )
    }
}

/**
 * 可变累加器：求值回执就地递增，取 [snapshot] 冻结一帧上报。
 * 由上层按需持有，不构成模块级可变全局。
 */
class ExprStats2Recorder {

    private var evaluatedCount = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0
    private var divZeroCount = 0
    private var overflowCount = 0
    private var parenMismatchCount = 0

    /** 上报一次求值回执。 */
    fun recordResult(mark: ExprMark2, divZero: Boolean, overflow: Boolean, parenMismatch: Boolean) {
        evaluatedCount++
        when (mark) {
            ExprMark2.PLAIN -> plainCount++
            ExprMark2.ASSUMED -> assumedCount++
            ExprMark2.CLAMPED -> clampedCount++
            ExprMark2.INVALID -> invalidCount++
        }
        if (divZero) divZeroCount++
        if (overflow) overflowCount++
        if (parenMismatch) parenMismatchCount++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ExprStats2 = ExprStats2.snapshot(
        evaluatedCount = evaluatedCount,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
        divZeroCount = divZeroCount,
        overflowCount = overflowCount,
        parenMismatchCount = parenMismatchCount,
    )
}
