package io.legado.app.core.a2.sorter2

/**
 * 排序画像只读快照：排序轮次 + 记录 / 键 / 空键 / 并列计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：排序在书目 / 章节链路持续运算，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 排序轮次
 * @param recordCount 累计参与排序的记录条数
 * @param keyCount 累计参与比较的键规格数
 * @param missingCount 累计含空键的记录数
 * @param tieCount 累计全键并列对数
 * @param assumedCount 推定态回执数
 * @param clampedCount 钳制态回执数
 * @param invalidCount 非法态回执数
 */
data class SorterStats2(
    val rounds: Int,
    val recordCount: Int,
    val keyCount: Int,
    val missingCount: Int,
    val tieCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: SorterStats2 = SorterStats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：排序回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；取值比较与稳定归并归 [StableSorter2]。
 */
class SorterStats2Recorder {

    private var rounds = 0
    private var records = 0
    private var keys = 0
    private var missing = 0
    private var ties = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次排序回执。 */
    fun record(outcome: SortOutcome2<*>) {
        rounds += 1
        records += outcome.ordered.size
        keys += outcome.keyCount
        missing += outcome.missingCount
        ties += outcome.tieCount
        when (outcome.mark) {
            SortMark2.PLAIN -> Unit
            SortMark2.ASSUMED -> assumed += 1
            SortMark2.CLAMPED -> clamped += 1
            SortMark2.INVALID -> invalid += 1
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SorterStats2 = SorterStats2(
        rounds = rounds,
        recordCount = records,
        keyCount = keys,
        missingCount = missing,
        tieCount = ties,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
