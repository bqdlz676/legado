package io.legado.app.core.a2.encl2

/**
 * 括号配对画像只读快照。
 *
 * 为什么配对数 / 悬空开形 / 错配闭形 / 超深开形分列：上层对账时要分清
 * 「配平了几对」「还悬着几个开形」「被钳掉了几个游离闭形」「被截留了几个超深开形」，
 * 四类信号指向不同修复动作，混在一起无法归因。
 *
 * @param rounds 累计配对回执条数
 * @param pairedPairs 成功配对对数
 * @param unclosedOpeners 未闭合开形个数
 * @param mismatchedClosers 异类 / 游离闭形个数
 * @param overflowOpeners 超深度上限被截留的开形个数
 * @param assumedCount 推定条目数（预留，本内核不落此态）
 * @param clampedCount 钳制条目数（错配 / 游离 / 超深被跳过）
 * @param invalidCount 非法条目数（空串 / 纯空白）
 */
data class EnclStats2(
    val rounds: Int,
    val pairedPairs: Int,
    val unclosedOpeners: Int,
    val mismatchedClosers: Int,
    val overflowOpeners: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: EnclStats2 = EnclStats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            pairedPairs: Int,
            unclosedOpeners: Int,
            mismatchedClosers: Int,
            overflowOpeners: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): EnclStats2 = EnclStats2(
            rounds = rounds,
            pairedPairs = pairedPairs,
            unclosedOpeners = unclosedOpeners,
            mismatchedClosers = mismatchedClosers,
            overflowOpeners = overflowOpeners,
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
class EnclStats2Recorder {

    private var rounds = 0
    private var pairedPairs = 0
    private var unclosedOpeners = 0
    private var mismatchedClosers = 0
    private var overflowOpeners = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一份配对回执，按项分列累计。 */
    fun record(report: EnclReport2) {
        rounds++
        pairedPairs += report.pairs.size
        unclosedOpeners += report.unclosed.size
        mismatchedClosers += report.mismatches.size
        overflowOpeners += report.overflows.size
        when (report.mark) {
            EnclMark2.ASSUMED -> assumedCount++
            EnclMark2.CLAMPED -> clampedCount++
            EnclMark2.INVALID -> invalidCount++
            else -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): EnclStats2 = EnclStats2.snapshot(
        rounds = rounds,
        pairedPairs = pairedPairs,
        unclosedOpeners = unclosedOpeners,
        mismatchedClosers = mismatchedClosers,
        overflowOpeners = overflowOpeners,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
