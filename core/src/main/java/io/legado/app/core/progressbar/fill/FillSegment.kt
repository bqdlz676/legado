package io.legado.app.core.progressbar.fill

/**
 * 填充段归属：已读 / 未读。
 *
 * 为什么枚举成件：分段只认两类底色，避免调用处散落字符串字面量；枚举穷尽，`when`
 * 分支可编译期校验。
 */
enum class FillKind {
    /** 已读段：起点到当前阅读落点之间。 */
    Read,

    /** 未读段：当前阅读落点到条尾之间。 */
    Unread,
}

/**
 * 章节长度输入（不可变纯数据）。
 *
 * @param chapterIndex 章节序号（0 起始）
 * @param length 章节字数；<=0 视为空章，计入总长前钳为 0 并留痕
 */
data class ChapterLen(
    val chapterIndex: Int,
    val length: Int,
)

/**
 * 进度条填充段：半开归一化区间 [start, end) 配归属类别。
 *
 * 为什么半开：与刻度、区间归并口径一致，段长 = end - start；相邻段相接（end == next.start）
 * 不重不漏。
 *
 * @param start 起点（含），归一化 [0f, 1f]
 * @param end 终点（不含），归一化 [0f, 1f]
 * @param kind 段归属（已读 / 未读）
 */
data class FillSegment(
    val start: Float,
    val end: Float,
    val kind: FillKind,
) {
    /** 段长（归一化）；end <= start 为非正，属待归一脏段。 */
    val length: Float get() = end - start
}
