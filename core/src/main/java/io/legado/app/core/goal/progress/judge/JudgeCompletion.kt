package io.legado.app.core.goal.progress.judge

/**
 * 达成判定结果（不可变纯数据）。
 *
 * @param status 达成状态（达标 / 部分 / 未达成 / 未记录）。
 * @param target 生效目标值（>0；≤0 已在上游兜底，本件防御性再兜一层）。
 * @param read 计入判定的已读量；未记录时为 0。
 * @param ratio 完成度，闭区间 [0, 1]；`read / target` 后超额封顶为 1。
 * @param capped 是否发生超额封顶（`read > target`）；封顶只压完成度，不改写已读原值。
 */
data class JudgeCompletion(
    val status: JudgeStatus,
    val target: Long,
    val read: Long,
    val ratio: Double,
    val capped: Boolean,
)
