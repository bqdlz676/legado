package io.legado.app.core.progressbar.fill

/**
 * 填充处置留痕条目：被钳制 / 回退落点的原始快照 + 处置原因。
 *
 * 为什么留痕：跨卷溢出、空章、空书回空态都不静默吞掉；原值完整保留，上层可回显
 * 「进度落点被怎么处置」，符合不空白态、不丢身份的口径。
 *
 * @param chapterIndex 原始落点章节序号
 * @param offset 原始章内偏移（字）
 * @param reason 处置原因（中文短句，可直接展示给用户核对）
 * @param nowMs 处置时刻（毫秒，入参化；本层不读系统钟）
 */
data class FillTrace(
    val chapterIndex: Int,
    val offset: Int,
    val reason: String,
    val nowMs: Long,
)

/**
 * 分段填充结果统计（不可变纯数据）。
 *
 * @param chapterCount 参与总长计算的有效章节数（空章不计入）
 * @param segmentCount 输出填充段数（空态为 0）
 * @param clampedOverflow 跨卷溢出钳制次数（章序越界 / 偏移越界 / 比例越界合计）
 * @param emptyBookFallback 是否空书回空态：无章节、总字数 <=0 时置 true
 * @param traces 全部处置留痕，按处理先后排列（确定性顺序，同输入两次调用逐字一致）
 * @param nowMs 组合时刻（毫秒，入参化；本层不读系统钟）
 */
data class FillReport(
    val chapterCount: Int,
    val segmentCount: Int,
    val clampedOverflow: Int,
    val emptyBookFallback: Boolean,
    val traces: List<FillTrace>,
    val nowMs: Long,
)
