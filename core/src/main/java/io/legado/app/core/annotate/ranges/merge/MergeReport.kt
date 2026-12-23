package io.legado.app.core.annotate.ranges.merge

/**
 * 合并留痕条目：被剔除 / 钳制段的原始快照 + 处置原因。
 *
 * 为什么留痕：零长、逆序、越界、脏章序的段不静默丢弃；原值完整保留，上层可回显
 * 「哪条批注被怎么处置」，符合不空白态、不丢身份的口径。
 *
 * @param chapterIndex 原段章节序号
 * @param start 原段起点（归一 / 钳制前的原始下标）
 * @param end 原段终点（不含）
 * @param noteId 原注 id
 * @param reason 处置原因（中文短句，可直接展示给用户核对）
 */
data class RangeMergeTrace(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val noteId: String,
    val reason: String,
)

/**
 * 合并结果统计（不可变纯数据）：输入 / 输出 / 各类处置计数 + 留痕清单。
 *
 * @param inputCount 入参段总数（含脏段）
 * @param outputCount 合并后输出段数
 * @param zeroLengthDropped 零长剔除数
 * @param clampedCount 越界钳制数（钳后仍非零长才计入；钳后变零长归到零长剔除）
 * @param reversedNormalized 逆序（start > end）归一数
 * @param invalidChapterDropped 章序越界剔除数
 * @param traces 全部处置留痕，按入参先后排列（确定性顺序）
 */
data class MergeReport(
    val inputCount: Int,
    val outputCount: Int,
    val zeroLengthDropped: Int,
    val clampedCount: Int,
    val reversedNormalized: Int,
    val invalidChapterDropped: Int,
    val traces: List<RangeMergeTrace>,
) {
    /** 合计被剔除段数：零长 + 脏章序；钳制段仍留在输出内，不计入剔除。 */
    val droppedCount: Int get() = zeroLengthDropped + invalidChapterDropped
}
