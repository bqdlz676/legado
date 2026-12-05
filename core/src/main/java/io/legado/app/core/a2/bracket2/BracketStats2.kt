package io.legado.app.core.a2.bracket2

/**
 * 括号配对画像只读快照。
 *
 * 为什么配对数 / 未闭合数 / 错配数分列：上层对账时要分清「配平了几对」「还悬着几个开形」
 * 「被钳掉了几个游离闭形」，三类信号指向不同的修复动作，混在一起无法归因。
 *
 * @param rounds 累计配对回执条数
 * @param pairedPairs 成功配对对数
 * @param unclosedOpeners 未闭合开形个数
 * @param mismatchedClosers 异类 / 游离闭形个数
 * @param assumedCount 推定条目数（直引号交替定向）
 * @param clampedCount 钳制条目数（游离 / 异类闭形被跳过）
 * @param invalidCount 非法条目数（空串 / 纯空白）
 */
data class BracketStats2(
    val rounds: Int,
    val pairedPairs: Int,
    val unclosedOpeners: Int,
    val mismatchedClosers: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: BracketStats2 = BracketStats2(0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            pairedPairs: Int,
            unclosedOpeners: Int,
            mismatchedClosers: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): BracketStats2 = BracketStats2(
            rounds = rounds,
            pairedPairs = pairedPairs,
            unclosedOpeners = unclosedOpeners,
            mismatchedClosers = mismatchedClosers,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：逐份配对回执就地递增，取 [snapshot] 冻结一帧上报。
 * 实例内部可变，不挂全局单例，跨回执互不串账。
 */
class BracketStats2Recorder {

    private var rounds = 0
    private var pairedPairs = 0
    private var unclosedOpeners = 0
    private var mismatchedClosers = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一份配对回执，按项分列累计。 */
    fun record(report: BracketReport2) {
        rounds++
        pairedPairs += report.pairs.size
        unclosedOpeners += report.unclosed.size
        mismatchedClosers += report.mismatches.size
        when (report.mark) {
            BracketMark2.ASSUMED -> assumedCount++
            BracketMark2.CLAMPED -> clampedCount++
            BracketMark2.INVALID -> invalidCount++
            else -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): BracketStats2 = BracketStats2.snapshot(
        rounds = rounds,
        pairedPairs = pairedPairs,
        unclosedOpeners = unclosedOpeners,
        mismatchedClosers = mismatchedClosers,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
