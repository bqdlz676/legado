package io.legado.app.core.host.butterflyblank

/**
 * 空态汇总统计宿主：统计各类别帧数与异常占比，供批次质检与样本剔除决策。
 * 为什么七类计数全部初始化：展示层按固定类别顺序出图，缺档补 0 比缺 key 更稳。
 * 适用条件：帧结果来自同一 ButterflyBlankHost；空列表返回零值对象，不抛异常。
 */
class ButterflyBlankStats {

    /** 主入口：逐帧累计类别，再算正常帧数与异常占比。 */
    fun tally(frames: List<BlankFrame>): BlankTally {
        // 空列表回零值对象；适用条件：批次尚未研判任何帧。
        if (frames.isEmpty()) {
            return BlankTally(emptyCounts(), 0.0, 0, BlankCode.EMPTY)
        }
        val counts = emptyCounts().toMutableMap()
        for (frame in frames) {
            counts[frame.status] = (counts[frame.status] ?: 0) + 1
        }
        val normalCount = counts[BlankStatus.NORMAL] ?: 0
        val anomalyRatio = anomalyRatioOf(counts, frames.size)
        return BlankTally(counts, anomalyRatio, normalCount, BlankCode.OK)
    }

    /** 七类全量计数表：初始值 0，保证任何类别查得到，不会出现缺 key。 */
    private fun emptyCounts(): Map<BlankStatus, Int> =
        BlankStatus.values().associateWith { 0 }

    /** 异常占比：非正常帧数除以总帧数；总帧数为 0 时回 0，避免除零。 */
    private fun anomalyRatioOf(counts: Map<BlankStatus, Int>, total: Int): Double {
        if (total == 0) {
            return 0.0
        }
        val anomaly = total - (counts[BlankStatus.NORMAL] ?: 0)
        return anomaly.toDouble() / total
    }

    /** 某类别帧数只读封装：查不到时回 0，调用方无需再判空 map。 */
    fun countOf(tally: BlankTally, status: BlankStatus): Int =
        tally.counts[status] ?: 0

    /** 批次是否健康：异常占比低于阈值视为可放行；阈值默认 0.2，可按业务调整。 */
    fun isHealthy(tally: BlankTally, threshold: Double = 0.2): Boolean =
        tally.anomalyRatio <= threshold

    /** 正常帧占比：1 减异常占比，供概览面板直接渲染。 */
    fun normalRatio(tally: BlankTally): Double = 1.0 - tally.anomalyRatio

    /** 异常帧是否过多：占比超过上限即需要回查采集链路；与 isHealthy 互为正反口径。 */
    fun needsInspection(tally: BlankTally, upperBound: Double = 0.5): Boolean =
        tally.anomalyRatio > upperBound

    /** 各类别占比表：每个类别占总帧数比例，总和为 1（空表除外）。 */
    fun ratioTable(tally: BlankTally): Map<BlankStatus, Double> {
        val total = tally.counts.values.sum()
        if (total == 0) {
            return BlankStatus.values().associateWith { 0.0 }
        }
        return tally.counts.mapValues { (_, value) -> value.toDouble() / total }
    }

    /** 退化帧计数：空/单只/静止/全 NaN 合计，供样本可用性评估。 */
    fun degenerateCount(tally: BlankTally): Int {
        val degenerate = listOf(
            BlankStatus.EMPTY,
            BlankStatus.SINGLE,
            BlankStatus.STILL,
            BlankStatus.ALL_NAN
        )
        return degenerate.sumOf { tally.counts[it] ?: 0 }
    }

    /** 疏密帧计数：极密与极疏合计，反映空间分布异常的规模。 */
    fun crowdedCount(tally: BlankTally): Int =
        (tally.counts[BlankStatus.DENSE] ?: 0) + (tally.counts[BlankStatus.SPARSE] ?: 0)

    /** 出现过的异常类别清单：供质检逐条回查原始采集帧，正常类不出现在清单里。 */
    fun anomalyStatuses(tally: BlankTally): List<BlankStatus> =
        BlankStatus.values().filter { it != BlankStatus.NORMAL && (tally.counts[it] ?: 0) > 0 }

    /** 批次是否需要重采：异常占比超上限即建议回查采集链路，口径与 needsInspection 一致。 */
    fun needsRecollect(tally: BlankTally): Boolean = needsInspection(tally)

    /** 汇总一句话描述：正常帧数与异常占比，供质检报告直接落文字。 */
    fun describe(tally: BlankTally): String =
        "正常${tally.normalCount}帧 异常占比${String.format("%.2f", tally.anomalyRatio)}"

    /** 出现过的类别清单：计数大于 0 的类别，按枚举顺序返回，便于逐项排查。 */
    fun presentStatuses(tally: BlankTally): List<BlankStatus> =
        BlankStatus.values().filter { (tally.counts[it] ?: 0) > 0 }

    /** 异常帧计数：总帧数减正常帧数；与 anomalyRatio 互为数量口径。 */
    fun anomalyCount(tally: BlankTally): Int {
        val total = tally.counts.values.sum()
        return total - tally.normalCount
    }

    /** 最严重类别：按严重度顺序取下标最大者；空批次兜底 NORMAL。 */
    fun worstStatus(tally: BlankTally): BlankStatus {
        val present = presentStatuses(tally)
        if (present.isEmpty()) {
            return BlankStatus.NORMAL
        }
        return present.maxByOrNull { BlankSeverity.level(it) } ?: BlankStatus.NORMAL
    }

    /** 批次总帧数只读封装：各类别计数之和，供面板显示研判规模。 */
    fun totalFrames(tally: BlankTally): Int = tally.counts.values.sum()
}
