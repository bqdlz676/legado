package io.legado.app.core.annotfold.rangespan

/**
 * 折叠区间：半开 [start, end) 字位段（不可变纯数据）。
 *
 * 为什么半开：与正文下标口径一致，长度 = end - start，单点字位合法；相邻段相接
 * （end == next.start）不重不漏，相接是否并入由 [SpanPolicy.joinAdjacent] 决定。
 * 为什么独立成件：折叠归并只认区间与批注身份，不挂视图状态，供 rangespan 内核归一、
 * 合并、剔内层；本件不引平台类型，可在纯 JVM 侧单测。
 *
 * @param chapterIndex 章节序号（0 起始）；跨章段互不相交，合并只在同章内发生
 * @param start 起点下标（含）
 * @param end 终点下标（不含）
 * @param noteId 原注 id；多段归一后保留首个非空 id，供上层回显批注身份
 */
data class FoldSpan(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val noteId: String = "",
) {
    /** 区间长度（字）；end <= start 时为非正，属零长 / 逆序待归一。 */
    val length: Int get() = end - start

    /** 是否零长：end <= start；零长段不覆盖任何字，归并前剔除并留痕。 */
    val isZeroLength: Boolean get() = end <= start
}
