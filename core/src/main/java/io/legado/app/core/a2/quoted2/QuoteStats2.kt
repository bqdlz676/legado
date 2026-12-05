package io.legado.app.core.a2.quoted2

/**
 * 引号配对画像只读快照。
 *
 * 为什么配对数 / 悬空开形 / 错序闭形分列：上层对账时要分清「配平了几对」
 * 「还悬着几个开形」「被钳掉了几个游离闭形」，三类信号指向不同修复动作，混在一起无法归因。
 *
 * @param rounds 累计配对回执条数
 * @param pairedPairs 成功配对对数
 * @param unmatchedOpeners 未闭合开形个数
 * @param misorderedClosers 异类 / 游离闭形个数
 * @param convertedPairs 直引号转全角的配对对数
 * @param assumedCount 推定条目数（直引号交替定向）
 * @param clampedCount 钳制条目数（游离 / 异类闭形被跳过）
 * @param invalidCount 非法条目数（空串 / 纯空白）
 */
data class QuoteStats2(
    val rounds: Int,
    val pairedPairs: Int,
    val unmatchedOpeners: Int,
    val misorderedClosers: Int,
    val convertedPairs: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: QuoteStats2 = QuoteStats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            pairedPairs: Int,
            unmatchedOpeners: Int,
            misorderedClosers: Int,
            convertedPairs: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): QuoteStats2 = QuoteStats2(
            rounds = rounds,
            pairedPairs = pairedPairs,
            unmatchedOpeners = unmatchedOpeners,
            misorderedClosers = misorderedClosers,
            convertedPairs = convertedPairs,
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
class QuoteStats2Recorder {

    private var rounds = 0
    private var pairedPairs = 0
    private var unmatchedOpeners = 0
    private var misorderedClosers = 0
    private var convertedPairs = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一份配对回执，按项分列累计。 */
    fun record(report: QuoteReport2) {
        rounds++
        pairedPairs += report.pairs.size
        unmatchedOpeners += report.unmatchedOpens.size
        misorderedClosers += report.misordered.size
        convertedPairs += report.pairs.count { it.converted }
        when (report.mark) {
            QuoteMark2.ASSUMED -> assumedCount++
            QuoteMark2.CLAMPED -> clampedCount++
            QuoteMark2.INVALID -> invalidCount++
            else -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): QuoteStats2 = QuoteStats2.snapshot(
        rounds = rounds,
        pairedPairs = pairedPairs,
        unmatchedOpeners = unmatchedOpeners,
        misorderedClosers = misorderedClosers,
        convertedPairs = convertedPairs,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
