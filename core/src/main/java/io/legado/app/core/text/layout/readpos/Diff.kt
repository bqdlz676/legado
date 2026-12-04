package io.legado.app.core.text.layout.readpos

import kotlin.math.abs

/** 两处位置关系四态。 */
enum class DiffRelation {
    /** 跨书（或槽非法/缺失）：对比无意义，[Diff.diff] 返 null。 */
    OTHER_BOOK,

    /** 同书同章同页。 */
    SAME_SPOT,

    /** 同书同章不同页；[DiffResult.pageDiff] 为页距。 */
    SAME_CHAPTER,

    /** 同书不同章；[DiffResult.chapterDiff] 为章距。 */
    OTHER_CHAPTER,
}

/**
 * 两处位置对比回执。
 *
 * @property relation 关系四态。
 * @property pageDiff 同章页距（绝对值）；其余态为 0。
 * @property chapterDiff 跨章章距（绝对值）；其余态为 0。
 */
data class DiffResult(
    val relation: DiffRelation,
    val pageDiff: Int,
    val chapterDiff: Int,
)

/**
 * 对比两处阅读位置。
 *
 * 为什么跨书返 null：书号不同时章页序号互不相干，给出章距页距会误导「上次读到别处」提示；
 * 跨书直接判 [DiffRelation.OTHER_BOOK] 并不给距离。
 */
object Diff {

    /**
     * @return 对比回执；跨书 / 非法 / 缺失返 null。
     */
    fun diff(a: Slot?, b: Slot?, stats: ReadPosStats? = null): DiffResult? {
        if (a == null || b == null || a.invalid || b.invalid || a.bookKey != b.bookKey) {
            stats?.recordOtherBook()
            return null
        }

        return when {
            a.chapterIndex == b.chapterIndex && a.pageIndex == b.pageIndex -> {
                stats?.recordSameSpot()
                DiffResult(DiffRelation.SAME_SPOT, pageDiff = 0, chapterDiff = 0)
            }
            a.chapterIndex == b.chapterIndex -> {
                val pageDiff = abs(b.pageIndex - a.pageIndex)
                stats?.recordSameChapter()
                DiffResult(DiffRelation.SAME_CHAPTER, pageDiff = pageDiff, chapterDiff = 0)
            }
            else -> {
                val chapterDiff = abs(b.chapterIndex - a.chapterIndex)
                stats?.recordOtherChapter()
                DiffResult(DiffRelation.OTHER_CHAPTER, pageDiff = 0, chapterDiff = chapterDiff)
            }
        }
    }
}
