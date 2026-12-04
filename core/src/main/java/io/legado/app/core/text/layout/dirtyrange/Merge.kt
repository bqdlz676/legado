package io.legado.app.core.text.layout.dirtyrange

/**
 * 合并后的一段受影响页：连续页索引区间；[nearMerge] 标记本段曾由就近（间隔 ≤2 页）
 * 的两段并成。
 */
data class MergedRange(
    val startPage: Int,
    val endPage: Int,
    val nearMerge: Boolean = false,
) {

    /** 受影响页数；起终点不成序为 0。 */
    val span: Int
        get() = if (endPage < startPage) 0 else endPage - startPage + 1
}

/**
 * 合并结果：去段后的区间表，以及并入 / 就近并入 / 丢弃三类条数。
 */
data class MergeResult(
    val ranges: List<MergedRange>,
    val merged: Int,
    val nearMerge: Int,
    val contained: Int,
)

/**
 * 多段编辑的区间合并：相邻相接、互相交叠的区间并成一段；间隔 ≤2 页的也并——重排
 * 一页和重排三页调度成本接近，并段可减少调度次数；完全被罩住的短段直接丢弃。
 *
 * 〔合并口径〕按起点升序后逐条右扫：与末段重叠（次首 ≤ 末尾）或相邻（次首 == 末尾 +1）
 * 并入，记 [DirtyStats.merged]；间隔恰为 2 页（中间隔一页）就近并入，记
 * [DirtyStats.nearMerge]。
 * 〔包含口径〕短段起点不早于末段起点、终点不晚于末段终点，即被完全罩住，丢弃记
 * [DirtyStats.contained]。
 */
object Merge {

    /** 就近并段的页间隔上限：间隔 ≤2 页视为可并。 */
    const val NEAR_GAP = 2

    /**
     * @param ranges 各编辑算出的受影响区间；空段（span 0）不进合并。
     * @param stats 可选计数句柄；并入 / 就近 / 丢弃各口径在此记账。
     */
    fun merge(
        ranges: List<AffectedRange>,
        stats: DirtyStats? = null,
    ): MergeResult {
        val sorted = ranges.filter { it.span > 0 }.sortedBy { it.startPage }
        val out = mutableListOf<MergedRange>()
        var merged = 0
        var near = 0
        var contained = 0

        for (r in sorted) {
            val last = out.lastOrNull()
            when {
                last == null -> out += MergedRange(r.startPage, r.endPage)

                // 完全包含：短段被末段罩住，丢弃，不抬终点。
                r.startPage >= last.startPage && r.endPage <= last.endPage -> {
                    contained += 1
                    stats?.recordContained()
                }

                // 相邻相接或重叠：并入，终点抬到较晚端。
                r.startPage <= last.endPage + 1 -> {
                    out[out.lastIndex] = MergedRange(
                        startPage = last.startPage,
                        endPage = maxOf(last.endPage, r.endPage),
                        nearMerge = last.nearMerge,
                    )
                    merged += 1
                    stats?.recordMerged()
                }

                // 就近：间隔 ≤ NEAR_GAP 页并成一段。
                r.startPage - last.endPage <= NEAR_GAP -> {
                    out[out.lastIndex] = MergedRange(
                        startPage = last.startPage,
                        endPage = maxOf(last.endPage, r.endPage),
                        nearMerge = true,
                    )
                    near += 1
                    stats?.recordNearMerge()
                }

                else -> out += MergedRange(r.startPage, r.endPage)
            }
        }

        return MergeResult(ranges = out, merged = merged, nearMerge = near, contained = contained)
    }
}
