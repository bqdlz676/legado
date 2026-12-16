package io.legado.app.core.text.layout.motion

/**
 * 动效层计数统计：翻页过渡次数、整行停驻次数、平均残余、越界钳制次数。
 *
 * 口径：平均残余取各次停驻残余绝对值的均值，正负残余不互相抵消；空序列记 0.0，不除零。
 * clamped 次数只汇总过渡信封上的钳制标记；停驻落点不产生越界标记，故不计入本项。
 *
 * @property transitionCount 翻页过渡样本数。
 * @property snapCount 整行停驻样本数。
 * @property averageResidual 平均残余绝对值（px）；无样本为 0.0。
 * @property clampedCount 进度越界被钳制的过渡次数。
 */
data class MotionStats(
    val transitionCount: Int,
    val snapCount: Int,
    val averageResidual: Double,
    val clampedCount: Int,
) {
    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但没残余」。 */
        val Empty: MotionStats = MotionStats(0, 0, 0.0, 0)

        /** 由过渡样本与停驻样本快照汇总；不复制列表，只累加计数与残余。 */
        fun of(transitions: List<PageTransition>, snaps: List<SnapResult>): MotionStats {
            val averageResidual = if (snaps.isEmpty()) {
                0.0
            } else {
                snaps.sumOf { SnapResult.residualMagnitude(it) }.toDouble() / snaps.size
            }
            return MotionStats(
                transitionCount = transitions.size,
                snapCount = snaps.size,
                averageResidual = averageResidual,
                clampedCount = transitions.count { it.clamped },
            )
        }
    }
}
