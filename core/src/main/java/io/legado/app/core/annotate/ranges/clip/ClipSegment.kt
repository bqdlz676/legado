package io.legado.app.core.annotate.ranges.clip

/**
 * 待裁切高亮段（不可变纯数据）：章序 + 半开区间 [start,end) + 原注 id。
 *
 * 为什么保留 noteId：裁切是旧高亮被新高亮叠压后的减法，剩余段必须仍挂原批注身份，
 * 回显 / 删除时不能丢 id；新段作为遮罩不带身份，其 noteId 不向下游传递。
 *
 * @param chapterIndex 章节序号（0 起始）；跨章段互不相交，绝不跨章求差
 * @param start 起点下标（含）
 * @param end 终点下标（不含）
 * @param noteId 原注 id（旧段身份线索）
 */
data class ClipSegment(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val noteId: String = "",
) {
    /** 区间长度（字）；end <= start 为非正，属零长待忽略。 */
    val length: Int get() = end - start

    /** 是否零长：end <= start；零长段不覆盖任何字，不参与裁切。 */
    val isZeroLength: Boolean get() = end <= start
}
