package io.legado.app.core.a2.bookmark2

import kotlin.math.abs

/**
 * 书签画像只读快照：重定位次数、歧义/丢失/合并计数、平均偏移漂移量。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，各项指标基于同一帧数字对账。
 *
 * @param relocateCount 重定位上报总次数
 * @param ambiguousCount 上下文多处命中的次数
 * @param lostCount 上下文零命中的次数
 * @param mergedCount 被并入聚类组的组数
 * @param avgDrift 平均偏移漂移量（新旧偏移之差绝对值的均值）；无记录时为 0，不除零
 */
data class BookmarkStats(
    val relocateCount: Long,
    val ambiguousCount: Long,
    val lostCount: Long,
    val mergedCount: Long,
    val avgDrift: Double,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val Empty: BookmarkStats = BookmarkStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：重定位支路与聚类支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分两个 record 入口：歧义/丢失来自重定位结果，合并来自聚类结果，
 * 两路数据在不同时机到达；合在一个入口会强迫上层先凑齐再上报。
 */
class BookmarkStatsRecorder {

    private var relocateCount = 0L
    private var ambiguousCount = 0L
    private var lostCount = 0L
    private var mergedCount = 0L
    private var driftSum = 0L

    /** 上报一条重定位结果：计入次数、歧义/丢失标记与漂移量。 */
    fun record(mark: RelocatedMark) {
        relocateCount++
        if (mark.ambiguous) ambiguousCount++
        if (mark.lost) lostCount++
        driftSum += abs(mark.newOffset - mark.oldOffset).toLong()
    }

    /** 上报一个聚类组：仅合并组计入 merged。 */
    fun record(group: ClusterGroup) {
        if (group.merged) mergedCount++
    }

    /** 取当前计数只读快照；平均漂移按重定位次数摊，零记录返 0。 */
    fun snapshot(): BookmarkStats {
        val avg = if (relocateCount == 0L) 0.0 else driftSum.toDouble() / relocateCount
        return BookmarkStats(
            relocateCount = relocateCount,
            ambiguousCount = ambiguousCount,
            lostCount = lostCount,
            mergedCount = mergedCount,
            avgDrift = avg,
        )
    }
}
