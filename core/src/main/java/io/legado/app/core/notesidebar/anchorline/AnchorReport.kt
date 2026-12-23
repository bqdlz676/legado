package io.legado.app.core.notesidebar.anchorline

/**
 * 锚点处置留痕条目：被剔除请求或避让受限锚点的身份 + 处置原因。
 *
 * 为什么留痕：脏请求不静默丢弃；避让空间不足时也留一条痕，便于接线层对账
 * 「哪枚锚点没能按目标行落位」。
 *
 * @param noteId 原注记 id（空白脏项原样回填）
 * @param reason 处置原因（中文短句，可直接展示给用户核对）
 */
data class AnchorTrace(
    val noteId: String,
    val reason: String,
)

/**
 * 锚点解析结果统计（不可变纯数据）：输入 / 输出 / 各类处置计数 + 留痕清单。
 *
 * @param inputCount 入参锚定请求总数（含脏请求）
 * @param resolvedCount 成功解析落位的锚点数
 * @param clampedTopCount 被上边界钳制的锚点数
 * @param clampedBottomCount 被下边界钳制的锚点数
 * @param gapPushedCount 被间距避让推让的锚点数
 * @param traces 全部处置留痕，按入参先后排列（确定性顺序，同输入两次调用逐字一致）
 */
data class AnchorReport(
    val inputCount: Int,
    val resolvedCount: Int,
    val clampedTopCount: Int,
    val clampedBottomCount: Int,
    val gapPushedCount: Int,
    val traces: List<AnchorTrace>,
)
