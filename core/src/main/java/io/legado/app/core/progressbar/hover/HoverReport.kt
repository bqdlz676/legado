package io.legado.app.core.progressbar.hover

/**
 * 反查处置留痕条目：落点快照 + 处置原因。
 *
 * 为什么留痕：越界回退、章间空隙回退、空参照都不静默吞掉；原值完整保留，上层可
 * 回显「这个悬停落点是怎么落到章名上的」，符合不空白态、不丢身份的口径。
 *
 * @param position 原始悬停位置（归一化）
 * @param chapterIndex 命中 / 回退到的章节序号；未命中为 -1
 * @param title 命中 / 回退到的章名；未命中为空串
 * @param reason 处置原因（中文短句，可直接展示给用户核对）
 * @param nowMs 处置时刻（毫秒，入参化；本层不读系统钟）
 */
data class HoverTrace(
    val position: Float,
    val chapterIndex: Int,
    val title: String,
    val reason: String,
    val nowMs: Long,
)

/**
 * 悬停反查结果统计（不可变纯数据）。
 *
 * @param queryCount 反查请求次数（单入口单次计数 1）
 * @param hitCount 直接命中章节区间的次数
 * @param fallbackCount 经最近章回退给出身份的次数（含越界与空隙）
 * @param outOfRangeCount 落点越出全书首尾边界的次数
 * @param traces 全部处置留痕，按处理先后排列（确定性顺序，同输入两次调用逐字一致）
 * @param nowMs 反查时刻（毫秒，入参化；本层不读系统钟）
 */
data class HoverReport(
    val queryCount: Int,
    val hitCount: Int,
    val fallbackCount: Int,
    val outOfRangeCount: Int,
    val traces: List<HoverTrace>,
    val nowMs: Long,
)
