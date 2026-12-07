package io.legado.app.core.tocindex.flat

/**
 * 展平留痕条目：一次处置的口径快照 + 原因。
 *
 * 为什么留痕：折叠隐藏、空标题补位不静默发生；原值口径完整保留，上层可回显
 * 「这行背后藏了几章、区间落在哪些锚点」，符合不空白态、不丢身份的口径。
 *
 * @param reason 处置原因（中文短句，可直接展示给用户核对）
 * @param detail 补充细节（如隐藏章数、区间起止），空串表示无补充
 */
data class FlatTrace(
    val reason: String,
    val detail: String,
)

/**
 * 展平结果统计（不可变纯数据）。
 *
 * @param visibleRowCount 可见行序列条数
 * @param hiddenDescendantCount 被折叠隐藏章总数
 * @param foldedRangeCount 带折叠区间的卷行数（未展开且有章的卷）
 * @param blankTitleCount 空标题补位条数
 * @param traces 全部处置留痕，按处置先后排列（确定性顺序，同输入两次调用逐字一致）
 * @param generatedAtMs 展平时刻（毫秒，入参化；本层禁读系统钟）
 */
data class FlatReport(
    val visibleRowCount: Int,
    val hiddenDescendantCount: Int,
    val foldedRangeCount: Int,
    val blankTitleCount: Int,
    val traces: List<FlatTrace>,
    val generatedAtMs: Long,
)
