package io.legado.app.core.annotate.ranges.merge

/**
 * 同章内半开区间 [start, end) 高亮段（不可变纯数据）。
 *
 * 为什么半开：与正文下标口径一致，长度 = end - start，单点字位合法；相邻段相接
 * （end == next.start）不重不漏，相接是否并入由 [MergePolicy.joinAdjacent] 决定。
 *
 * @param chapterIndex 章节序号（0 起始）；跨章段互不相交，合并只在同章内发生
 * @param start 起点下标（含）
 * @param end 终点下标（不含）
 * @param noteId 原注 id；合并多段时保留首个非空 id，供上层回显批注身份
 */
data class RangeSegment(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val noteId: String = "",
) {
    /** 区间长度（字）；end <= start 时为非正，属零长 / 逆序待归一。 */
    val length: Int get() = end - start

    /** 是否零长：end <= start；零长段不覆盖任何字，合并前剔除并留痕。 */
    val isZeroLength: Boolean get() = end <= start
}
