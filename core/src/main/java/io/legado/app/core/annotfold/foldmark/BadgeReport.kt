package io.legado.app.core.annotfold.foldmark

/**
 * 徽标聚合留痕条目：被剔除标记的原始快照 + 处置原因。
 *
 * 为什么留痕：脏章序、脏页号、空 id、重复 id 不静默丢弃；原值完整保留，上层可回显
 * 「哪条落位被怎么处置」，符合不空白态、不丢身份的口径。
 *
 * @param chapterIndex 原标记章节序号
 * @param pageIndex 原标记页序号
 * @param markId 原标记 id
 * @param reason 处置原因（中文短句，可直接展示给用户核对）
 */
data class MarkTrace(
    val chapterIndex: Int,
    val pageIndex: Int,
    val markId: String,
    val reason: String,
)

/**
 * 徽标聚合结果统计（不可变纯数据）。
 *
 * @param inputCount 入参标记总数（含脏标记）
 * @param badgeCount 输出徽标数（同章同页合并为一枚）
 * @param collapsedMarks 被收进徽标的标记条数 = 有效标记数 − 徽标数；单标记徽标此值为 0
 * @param invalidDropped 非法 / 重复剔除数
 * @param traces 全部处置留痕，按入参先后排列（确定性顺序，同输入两次调用逐字一致）
 */
data class BadgeReport(
    val inputCount: Int,
    val badgeCount: Int,
    val collapsedMarks: Int,
    val invalidDropped: Int,
    val traces: List<MarkTrace>,
)
