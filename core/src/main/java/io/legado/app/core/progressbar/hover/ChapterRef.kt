package io.legado.app.core.progressbar.hover

/**
 * 章节位置参照（不可变纯数据，纯 JVM）。
 *
 * 为什么独立成件：悬停反查只认「章节区间 + 章名」，不挂视图状态、不读时钟；
 * 区间沿进度条归一化排列，供 [HoverResolver] 二分定位。
 *
 * @param chapterIndex 章节序号（0 起始）
 * @param start 章节在条上的起点（含），归一化 [0f, 1f]
 * @param end 章节在条上的终点（不含），归一化 [0f, 1f]
 * @param title 章名；反查命中后回显给用户，空串由上层补占位
 */
data class ChapterRef(
    val chapterIndex: Int,
    val start: Float,
    val end: Float,
    val title: String,
) {
    /** 章节跨度（归一化）；end <= start 为非正，属待归一脏参照。 */
    val length: Float get() = end - start
}
