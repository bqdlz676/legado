package io.legado.app.core.annotfold.rangespan

/**
 * 归并留痕条目：被剔除 / 归一处理段的原始快照 + 处置原因。
 *
 * 为什么留痕：零长、逆序、脏章序、内层段不静默丢弃；原值完整保留，上层可回显
 * 「哪条折叠批注被怎么处置」，符合不空白态、不丢身份的口径。
 *
 * @param chapterIndex 原段章节序号
 * @param start 原段起点（归一前的原始下标）
 * @param end 原段终点（不含）
 * @param noteId 原注 id
 * @param reason 处置原因（中文短句，可直接展示给用户核对）
 */
data class SpanTrace(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val noteId: String,
    val reason: String,
)

/**
 * 归并结果统计（不可变纯数据）：输入 / 输出 / 各类处置计数 + 留痕清单。
 *
 * @param inputCount 入参段总数（含脏段）
 * @param outputCount 归并后输出段数
 * @param adjacentMerged 由相邻 / 真重叠并入同一段的处置次数
 * @param innerDropped 包含关系中被剔掉的内层段数（含外层吞并旧光标段）
 * @param zeroLengthDropped 零长剔除数
 * @param reversedNormalized 逆序（start > end）归一数
 * @param invalidChapterDropped 章序越界剔除数
 * @param traces 全部处置留痕，按入参先后排列（确定性顺序，同输入两次调用逐字一致）
 */
data class FoldSpanReport(
    val inputCount: Int,
    val outputCount: Int,
    val adjacentMerged: Int,
    val innerDropped: Int,
    val zeroLengthDropped: Int,
    val reversedNormalized: Int,
    val invalidChapterDropped: Int,
    val traces: List<SpanTrace>,
) {
    /** 合计被剔除段数：零长 + 脏章序；并入与剔内层段的身份已并入外层，不计在此处。 */
    val droppedCount: Int get() = zeroLengthDropped + invalidChapterDropped
}
