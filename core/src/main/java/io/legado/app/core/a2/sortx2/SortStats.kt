package io.legado.app.core.a2.sortx2

/**
 * 排序画像只读快照：排序轮次与四类回落/作废计数。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，各项指标基于同一帧数字对账。
 *
 * @param sortCount 排序上报总轮次
 * @param nullsLastCount 空键被置末的命中次数（按条目×键位计）
 * @param noPinyinCount 比较时缺拼音、回落码点序的次数
 * @param unstableCount 比较器被判不可传递的轮次
 * @param invalidCount 因列类型混用作废的列数（列级口径，不按条目重复计）
 */
data class SortStats(
    val sortCount: Long,
    val nullsLastCount: Long,
    val noPinyinCount: Long,
    val unstableCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val Empty: SortStats = SortStats(0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：排序支路、比较支路、稳定性支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分三个 record 入口：排序结果来自多键排序器，noPinyin 来自逐字比较回执，
 * unstable 来自样本传递性校验，三路数据在不同时机到达；合在一个入口会强迫上层先
 * 凑齐再上报。
 */
class SortStatsRecorder {

    private var sortCount = 0L
    private var nullsLastCount = 0L
    private var noPinyinCount = 0L
    private var unstableCount = 0L
    private var invalidCount = 0L

    /** 上报一轮多键排序：计轮次、空键命中与作废列。 */
    fun recordSort(result: SortResult) {
        sortCount++
        invalidCount += result.invalidColumns.size.toLong()
        result.entries.forEach { entry -> nullsLastCount += entry.nullsLastSlots.size.toLong() }
    }

    /** 上报一次字符串比较：仅回执标 noPinyin 时计入。 */
    fun recordCompare(outcome: CompareOutcome) {
        if (outcome.noPinyin) noPinyinCount++
    }

    /** 上报一次传递性校验：仅判 unstable 时计入一轮。 */
    fun recordStability(report: StabilityReport) {
        if (report.unstable) unstableCount++
    }

    /** 取当前计数只读快照；本包只计数不摊均值，零记录即归零。 */
    fun snapshot(): SortStats = SortStats(
        sortCount = sortCount,
        nullsLastCount = nullsLastCount,
        noPinyinCount = noPinyinCount,
        unstableCount = unstableCount,
        invalidCount = invalidCount,
    )
}
