package io.legado.app.core.goal.progress.target

/**
 * 一份已清洗的目标设定（不可变纯数据；裁决函数产出新实例，不就地改字段）。
 *
 * @param measure 计量口径（分钟 / 页 / 字数）。
 * @param period 统计周期（日 / 周 / 月）。
 * @param rawValue 调用方原始入参；兜底场景原样留痕，便于回溯用户当初填了什么。
 * @param value 生效目标值；`rawValue <= 0` 时回落到「计量日默认 × 周期倍率」，恒 >0。
 * @param fallbackReason 兜底原因：`null` 表示原值直接采纳；非空表示发生了兜底（如 `target-non-positive`）。
 */
data class GoalTargetSpec(
    val measure: GoalMeasure,
    val period: GoalPeriod,
    val rawValue: Long,
    val value: Long,
    val fallbackReason: String?,
) {
    /**
     * 原值是否被采纳：无兜底原因即采纳。
     * 为什么派生属性：调用侧只关心「这份目标是不是用户原值」，不必反复判 null。
     */
    val adopted: Boolean
        get() = fallbackReason == null
}
