package io.legado.app.core.notesidebar.stack

/**
 * 堆叠处置留痕条目：被剔除 / 被截断条目的身份 + 处置原因。
 *
 * 为什么留痕：脏落位、重复身份、超上限截断不静默丢弃；原值完整保留，上层可回显
 * 「哪条注记被怎么处置」，符合不空白态、不丢身份的口径。
 *
 * @param entryId 原条目 id（空白脏项原样回填）
 * @param kind 原条目类别键
 * @param reason 处置原因（中文短句，可直接展示给用户核对）
 */
data class StackTrace(
    val entryId: String,
    val kind: String,
    val reason: String,
)

/**
 * 堆叠分组结果统计（不可变纯数据）：输入 / 输出 / 各类处置计数 + 留痕清单。
 *
 * @param inputCount 入参候选条目总数（含脏项）
 * @param groupCount 输出堆叠数
 * @param entryCount 各堆叠保留条目总数
 * @param truncatedDropped 超出堆叠上限被截断的条目数
 * @param invalidDropped 脏落位 / 空身份剔除数
 * @param traces 全部处置留痕，按入参先后排列（确定性顺序，同输入两次调用逐字一致）
 */
data class StackReport(
    val inputCount: Int,
    val groupCount: Int,
    val entryCount: Int,
    val truncatedDropped: Int,
    val invalidDropped: Int,
    val traces: List<StackTrace>,
)
