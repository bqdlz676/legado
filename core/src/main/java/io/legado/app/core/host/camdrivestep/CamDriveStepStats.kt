package io.legado.app.core.host.camdrivestep

/**
 * 分阶快照：当前命中阶的扁平形态，供注记层与统计层只读引用。
 * 不保留 sealed 分支引用，避免上层为取数值被迫穷举状态。
 */
data class CamDriveStepStats(
    val stepIndex: Int,
    val stepLabel: String,
    val angleDeg: Double,
    val isValid: Boolean
) {

    /** 快照自身：不可变 data class，返回 this 即快照。 */
    fun snapshot(): CamDriveStepStats = this

    companion object {
        /** 空快照：阶序 -1 表示未命中，标签留空，无效态占位。 */
        val Empty = CamDriveStepStats(-1, "", 0.0, false)
    }
}
