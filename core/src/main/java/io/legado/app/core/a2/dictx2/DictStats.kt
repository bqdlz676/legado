package io.legado.app.core.a2.dictx2

/**
 * 词典合并只读统计快照：装载与合并结束后任何操作都不改这份数值；
 * 后续新并入的词条，在下次读快照时才计入。
 *
 * @param entryCount 有效词条数（词头非空白）
 * @param sourceCount 跨词条去重后的 distinct 来源数；同一来源在多条释义里只算一次
 * @param mergedCount 发生过重复释义去重的词条数（标 merged 的词条条数）
 * @param invalidCount 空词头被判 invalid 跳过的条数
 * @param senseCount 保留下来的释义总条数
 * @param avgSensesPerEntry 平均释义条数 = 释义总数 / 有效词条数；空集为 0，不做除零
 */
data class DictStats(
    val entryCount: Int,
    val sourceCount: Int,
    val mergedCount: Int,
    val invalidCount: Int,
    val senseCount: Int,
    val avgSensesPerEntry: Double,
) {

    companion object {

        /** 空词典归零快照：所有计数为 0，均值为 0。
         *  为什么显式造一份而不是留空引用：上层展示统计时不必再判空，空集口径唯一。 */
        val Empty: DictStats = DictStats(
            entryCount = 0,
            sourceCount = 0,
            mergedCount = 0,
            invalidCount = 0,
            senseCount = 0,
            avgSensesPerEntry = 0.0,
        )

        /**
         * 由累加器装快照；均值在有效词条数为零时交归零口径，堵住除零异常。
         * 为什么均值在这里算而不是在累加器里实时维护：计数随时在变，实时均值会在
         * 两次快照之间漂移；快照时刻一次性算出，口径可复现。
         */
        fun snapshot(
            entryCount: Int,
            sourceCount: Int,
            mergedCount: Int,
            invalidCount: Int,
            senseCount: Int,
        ): DictStats {
            val avg = if (entryCount > 0) senseCount.toDouble() / entryCount else 0.0
            return DictStats(
                entryCount = entryCount,
                sourceCount = sourceCount,
                mergedCount = mergedCount,
                invalidCount = invalidCount,
                senseCount = senseCount,
                avgSensesPerEntry = avg,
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
class DictStatsRecorder {

    private val sources: MutableSet<String> = mutableSetOf()
    private var entries = 0
    private var merged = 0
    private var invalid = 0
    private var senses = 0

    /** 记一条有效合并结果；来源集合并入 distinct 来源口径。 */
    fun addValid(result: MergeOutcome.Merged) {
        entries += 1
        if (result.merged) merged += 1
        senses += result.senses.size
        result.senses.forEach { sources.add(it.source) }
    }

    /** 记一条空词头 invalid；不并入来源与释义计数。 */
    fun addInvalid() {
        invalid += 1
    }

    /** 复制当前计数为只读快照。 */
    fun snapshot(): DictStats = DictStats.snapshot(
        entryCount = entries,
        sourceCount = sources.size,
        mergedCount = merged,
        invalidCount = invalid,
        senseCount = senses,
    )
}
