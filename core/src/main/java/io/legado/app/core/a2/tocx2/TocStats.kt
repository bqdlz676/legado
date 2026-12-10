package io.legado.app.core.a2.tocx2

/**
 * 目录画像只读快照：卷数章数、四类问题计数、平均卷内章数。
 *
 * 为什么用不可变快照：计数在目录加载链路里持续累加，直接暴露可变字段会让
 * 上层读到半更新状态；取快照时刻冻结一帧，各项指标基于同一帧数字对账。
 *
 * @param volumeCount 卷总数（含空卷）
 * @param chapterCount 章总数
 * @param emptyVolumeCount 缺章空卷数
 * @param clampedCount 深度超限被拍平的章数
 * @param unresolvedCount 标题重定位失败的条目数
 * @param invalidCount 偏移为负值的脏数据条目数
 * @param avgChaptersPerVolume 平均卷内章数；无卷时为 0，不除零
 */
data class TocStats(
    val volumeCount: Long,
    val chapterCount: Long,
    val emptyVolumeCount: Long,
    val clampedCount: Long,
    val unresolvedCount: Long,
    val invalidCount: Long,
    val avgChaptersPerVolume: Double,
) {

    companion object {
        /** 空基线：七项归零，避免下游对 null 快照拆字段。 */
        val Empty: TocStats = TocStats(0, 0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：目录树支路与漂移重定位支路就地递增，取 [snapshot] 冻结一帧。
 *
 * 为什么分两个 record 入口：卷章结构来自目录树构建，漂移标记来自重定位，
 * 两路数据在不同时机到达；合在一个入口会强迫上层先凑齐再上报。
 */
class TocStatsRecorder {

    private var volumeCount = 0L
    private var chapterCount = 0L
    private var emptyVolumeCount = 0L
    private var clampedCount = 0L
    private var unresolvedCount = 0L
    private var invalidCount = 0L

    /** 上报一卷：计入卷数、章数、空卷与拍平标记。 */
    fun record(volume: TocVolume) {
        volumeCount++
        chapterCount += volume.chapters.size.toLong()
        if (volume.emptyVolume) emptyVolumeCount++
        clampedCount += volume.chapters.count { it.clamped }.toLong()
    }

    /** 上报一条漂移重定位结果：只计 unresolved / invalid。 */
    fun record(item: RelocatedItem) {
        if (item.unresolved) unresolvedCount++
        if (item.invalid) invalidCount++
    }

    /** 取当前计数只读快照；平均卷内章数按卷数摊，零卷返 0。 */
    fun snapshot(): TocStats {
        val avg = if (volumeCount == 0L) 0.0 else chapterCount.toDouble() / volumeCount
        return TocStats(
            volumeCount = volumeCount,
            chapterCount = chapterCount,
            emptyVolumeCount = emptyVolumeCount,
            clampedCount = clampedCount,
            unresolvedCount = unresolvedCount,
            invalidCount = invalidCount,
            avgChaptersPerVolume = avg,
        )
    }
}
