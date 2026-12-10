package io.legado.app.core.a2.chapter2

/**
 * 章画像只读快照：章数、四类问题计数、平均章长。
 *
 * 为什么用不可变快照：计数在翻页链路里持续累加，直接暴露可变字段会让上层
 * 读到半更新状态（比如章数已加、长度和还没加）；取快照时刻冻结一帧，
 * 各项指标基于同一帧数字对账。
 *
 * @param chapterCount 章总数（按契约归并后的章计）
 * @param tooShortCount 低于章长下限的章数
 * @param unnumberedCount 缺章号的章数
 * @param overlapCount 区间重叠或越界被钳回的切片数
 * @param emptyChapterCount 空章数
 * @param avgLength 平均章长；无记录时为 0，不除零
 */
data class ChapterStats(
    val chapterCount: Long,
    val tooShortCount: Long,
    val unnumberedCount: Long,
    val overlapCount: Long,
    val emptyChapterCount: Long,
    val avgLength: Double,
) {

    companion object {
        /** 空基线：六项归零，避免下游对 null 快照拆字段。 */
        val Empty: ChapterStats = ChapterStats(0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：契约章与校验切片两条支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分两个 record 入口：章长与章型来自契约层，区间问题来自校验层，
 * 两路输入在不同时机到达；合在一个入口会强迫上层先凑齐两类数据再上报。
 */
class ChapterStatsRecorder {

    private var chapterCount = 0L
    private var tooShortCount = 0L
    private var unnumberedCount = 0L
    private var overlapCount = 0L
    private var emptyChapterCount = 0L
    private var lengthSum = 0L

    /** 上报一个契约章：计入章数、章型标记与章长口径。 */
    fun record(chapter: ContractChapter) {
        chapterCount++
        if (chapter.tooShort) tooShortCount++
        if (chapter.unnumbered) unnumberedCount++
        lengthSum += if (chapter.length > 0) chapter.length else 0
    }

    /** 上报一个校验切片：只计区间问题，不重复计章数。 */
    fun record(slice: ValidatedSlice) {
        if (slice.overlap) overlapCount++
        if (slice.emptyChapter) emptyChapterCount++
    }

    /** 取当前计数只读快照；平均章长按章数摊，零记录返 0。 */
    fun snapshot(): ChapterStats {
        val avg = if (chapterCount == 0L) 0.0 else lengthSum.toDouble() / chapterCount
        return ChapterStats(
            chapterCount = chapterCount,
            tooShortCount = tooShortCount,
            unnumberedCount = unnumberedCount,
            overlapCount = overlapCount,
            emptyChapterCount = emptyChapterCount,
            avgLength = avg,
        )
    }
}
