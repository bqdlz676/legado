package io.legado.app.core.notesidebar.slot

/**
 * 槽位处置留痕条目：被剔除 / 被降级候选项的原始快照 + 处置原因。
 *
 * 为什么留痕：脏落位、重复身份、超容量降级不静默丢弃；原值完整保留，上层可回显
 * 「哪条注记被怎么处置」，符合不空白态、不丢身份的口径。
 *
 * @param noteId 原注记 id（空白脏项原样回填，便于接线层核对）
 * @param chapterIndex 原注记章序号
 * @param reason 处置原因（中文短句，可直接展示给用户核对）
 */
data class SlotTrace(
    val noteId: String,
    val chapterIndex: Int,
    val reason: String,
)

/**
 * 槽位分配结果统计（不可变纯数据）：输入 / 输出 / 各类处置计数 + 留痕清单。
 *
 * @param inputCount 入参候选项总数（含脏项）
 * @param allocatedSlots 实际分配槽位数（不含末尾降级计数槽）
 * @param mergedNotes 被同章合并收纳进多注槽位的注记条数（并入者身份已保留在槽位清单内）
 * @param downgradedCount 超出容量降级为计数的注记条数
 * @param invalidDropped 脏落位 / 空身份 / 重复 id 剔除数
 * @param traces 全部处置留痕，按入参先后排列（确定性顺序，同输入两次调用逐字一致）
 */
data class SlotReport(
    val inputCount: Int,
    val allocatedSlots: Int,
    val mergedNotes: Int,
    val downgradedCount: Int,
    val invalidDropped: Int,
    val traces: List<SlotTrace>,
) {
    /** 合计被剔除候选项数（不含被合并与被降级者，后两者身份仍在槽位清单 / 计数槽内）。 */
    val droppedCount: Int get() = invalidDropped
}
