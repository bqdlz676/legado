package io.legado.app.core.goal.progress.judge

/**
 * 单周期已读输入（不可变纯数据）。
 *
 * @param recorded 是否有记录；`false` 表示当日缺数据，此时 [amount] 强制按 0 计。
 * @param amount 已读量；与目标同口径（分钟 / 页 / 字数）。
 */
data class JudgeReading(
    val recorded: Boolean,
    val amount: Long,
) {
    companion object {
        /**
         * 缺记录基线：`amount = 0`、`recorded = false`。
         * 为什么提供工厂：判定面以此表示「未记录」，避免调用侧手填 `(false, 0)` 时漏标。
         */
        fun unrecorded(): JudgeReading = JudgeReading(recorded = false, amount = 0L)
    }
}
