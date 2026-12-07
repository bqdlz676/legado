package io.legado.app.core.progressbar.tick

/**
 * 刻度处置留痕条目：被剔除 / 归一处理刻度的原始快照 + 处置原因。
 *
 * 为什么留痕：重合去重、密度裁剪、脏章序、越界钳制都不静默丢弃；原值完整保留，
 * 上层可回显「哪条刻度被怎么处置」，符合不空白态、不丢身份的口径。
 *
 * @param position 原始归一化位置（处置前快照）
 * @param chapterIndex 原始章节序号
 * @param label 原始文案
 * @param reason 处置原因（中文短句，可直接展示给用户核对）
 * @param nowMs 处置时刻（毫秒，入参化；本层不读系统钟）
 */
data class TickTrace(
    val position: Float,
    val chapterIndex: Int,
    val label: String,
    val reason: String,
    val nowMs: Long,
)

/**
 * 刻度规划结果统计（不可变纯数据）：输入 / 输出 / 各类处置计数 + 留痕清单。
 *
 * @param inputCount 入参刻度总数（含脏刻度）
 * @param outputCount 规划后输出刻度数
 * @param dedupDropped 间距小于最小阈值被判重合剔除的条数
 * @param densityTrimmed 密度自适应稀疏化裁掉的非强制刻度条数
 * @param forcedKept 章界强制保留的刻度条数
 * @param invalidDropped 脏章序（chapterIndex < 0）剔除数
 * @param traces 全部处置留痕，按规划先后排列（确定性顺序，同输入两次调用逐字一致）
 * @param nowMs 规划时刻（毫秒，入参化；本层不读系统钟）
 */
data class TickReport(
    val inputCount: Int,
    val outputCount: Int,
    val dedupDropped: Int,
    val densityTrimmed: Int,
    val forcedKept: Int,
    val invalidDropped: Int,
    val traces: List<TickTrace>,
    val nowMs: Long,
)
