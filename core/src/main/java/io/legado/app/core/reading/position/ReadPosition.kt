package io.legado.app.core.reading.position

/**
 * 阅读位置四元组：书 → 章 → 段 → 段内字符偏移；不可变纯数据，比较 / 推进 / 钳制只读本类字段。
 *
 * 〔字段口径〕
 * - [bookId] 正文身份键（书 / 版本唯一标识）；跨书比较先比它，避免两书同序位置被当成同位。
 * - [chapterIndex] 章节序号，0 起始；[paragraphIndex] 章内段序号，0 起始。
 * - [charOffset] 段内字符偏移，0 起始半开口径 `[0, 段长]`：等于段长表示站在段末边界
 *   （下段首字之前），与批注区间 `[start, end)` 口径同系，推进 / 回退在边界上统一进位。
 *
 * 〔比较序为何按 书 → 章 → 段 → 偏移〕
 * 阅读推进方向本身就是外层容器先于内层定位：章是外层容器，段是章内中层，偏移是段内最内层；
 * 外层不同时内层数字没有可比性（第 2 章第 1 段恒在第 1 章末段之后）。故字典序依次为
 * [bookId] → [chapterIndex] → [paragraphIndex] → [charOffset]，与正文物理先后一致，
 * 可直接用于进度排序、断点二分查找与去重。
 */
data class ReadPosition(
    val bookId: String,
    val chapterIndex: Int,
    val paragraphIndex: Int,
    val charOffset: Int,
) : Comparable<ReadPosition> {

    override fun compareTo(other: ReadPosition): Int {
        bookId.compareTo(other.bookId).let { if (it != 0) return it }
        chapterIndex.compareTo(other.chapterIndex).let { if (it != 0) return it }
        paragraphIndex.compareTo(other.paragraphIndex).let { if (it != 0) return it }
        return charOffset.compareTo(other.charOffset)
    }
}
