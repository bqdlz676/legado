package io.legado.app.core.a2.meta2

/**
 * 元数据合并只读统计快照：合并结束后任何后续操作都不改这份数值；
 * 新并入的条目在下次读快照时才计入。
 *
 * @param mergeCount 完成的合并操作次数（含产出 Empty 的轮次口径由调用方决定，见 Recorder）
 * @param missingCount 合并结果中判 MISSING 的字段总数
 * @param conflictCount 判 conflict 的字段总数
 * @param invalidCount 遇到负字数 INVALID 的条目条数
 * @param completeness 字段完整度分布：「有效字段数 0..5」→ 对应书数；空集为空映射
 * @param avgPresentFields 平均每本书有效字段数 = 有效字段总数 / 合并书数；无书为 0，不做除零
 */
data class MetaStats(
    val mergeCount: Int,
    val missingCount: Int,
    val conflictCount: Int,
    val invalidCount: Int,
    val completeness: Map<Int, Int>,
    val avgPresentFields: Double,
) {

    companion object {

        /** 空集归零快照：全部计数为 0、映射为空、均值 0。
         *  为什么显式造一份而不是留空引用：上层展示统计时不必再判空，空集口径唯一。 */
        val Empty: MetaStats = MetaStats(
            mergeCount = 0,
            missingCount = 0,
            conflictCount = 0,
            invalidCount = 0,
            completeness = emptyMap(),
            avgPresentFields = 0.0,
        )

        /** 由累加器装快照；均值在合并书数为零时交归零口径，堵住除零异常。
         *  为什么均值在这里算而不是累加器里实时维护：计数随时在变，实时均值会在两次快照间
         *  漂移；快照时刻一次性算出，口径可复现。 */
        fun snapshot(
            mergeCount: Int,
            missingCount: Int,
            conflictCount: Int,
            invalidCount: Int,
            completeness: Map<Int, Int>,
            presentTotal: Int,
            bookCount: Int,
        ): MetaStats {
            val avg = if (bookCount > 0) presentTotal.toDouble() / bookCount else 0.0
            return MetaStats(
                mergeCount = mergeCount,
                missingCount = missingCount,
                conflictCount = conflictCount,
                invalidCount = invalidCount,
                completeness = completeness,
                avgPresentFields = avg,
            )
        }
    }
}

/**
 * 合并期统计累加器：只增不改，与纯数据快照分开。
 *
 * 为什么累加器独立成类：快照是只读值对象，不能边合并边写；把可变计数收进 recorder，
 * 上层装配时只持有 recorder，读统计时取一份不可变快照，避免快照被后续合并污染。
 */
class MetaStatsRecorder {

    private var merges = 0
    private var missing = 0
    private var conflicts = 0
    private var invalids = 0
    private val completeness = mutableMapOf<Int, Int>()
    private var presentTotal = 0
    private var books = 0

    /** 记一轮合并产出：Merged 逐字段对账，Empty 只记一次合并操作、不计书。 */
    fun addMerge(outcome: MergeOutcome) {
        merges += 1
        when (outcome) {
            is MergeOutcome.Merged -> {
                invalids += outcome.invalidWordCountCount
                val book = outcome.book
                books += 1
                presentTotal += book.presentFieldCount
                missing += book.missingFieldCount
                conflicts += book.conflictFieldCount
                val key = book.presentFieldCount
                completeness[key] = (completeness[key] ?: 0) + 1
            }

            MergeOutcome.Empty -> Unit
        }
    }

    /** 单独记一条负字数 INVALID 条目；供未走合并轮次的散件直接留痕。 */
    fun addInvalidWordCount() {
        invalids += 1
    }

    /** 复制当前计数为只读快照；completeness 拷贝出不可变映射，防止外部改写累加器内部表。 */
    fun snapshot(): MetaStats = MetaStats.snapshot(
        mergeCount = merges,
        missingCount = missing,
        conflictCount = conflicts,
        invalidCount = invalids,
        completeness = completeness.toMap(),
        presentTotal = presentTotal,
        bookCount = books,
    )
}
