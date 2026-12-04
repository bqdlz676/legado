package io.legado.app.core.text.layout.punctpress

/**
 * 挤压 + 悬挂统计只读快照（不可变）。
 *
 * @param charCount 原行字符总数。
 * @param originalWidthPx 挤压前总宽：每字一个全角格。
 * @param squeezedWidthPx 挤压后总宽：各占位格宽之和。
 * @param savedWidthPx 节省宽 = 原始总宽 − 挤压后总宽；挤压不狠时允许为 0，不为负。
 * @param clampedCount 占位比越界被钳制的格数。
 * @param overflowCount 连击超上限单列的字数。
 * @param hungCount 行末已悬挂字数。
 * @param pushbackCount 不可悬挂回退字数。
 */
data class PressStatsSnapshot(
    val charCount: Int,
    val originalWidthPx: Double,
    val squeezedWidthPx: Double,
    val savedWidthPx: Double,
    val clampedCount: Int,
    val overflowCount: Int,
    val hungCount: Int,
    val pushbackCount: Int,
)

/**
 * 挤压与悬挂统计收口：从挤压结果与悬挂结果出只读快照。
 *
 * 为什么统计与裁决分离：挤压格、悬挂条目各有产出入口，分散自报会让口径漂移；
 * 单一装配点汇总，对外只暴露快照，调试与回执不得就地改计数。
 */
object PressStats {

    /**
     * 由一行的挤压结果与悬挂结果汇总统计。
     *
     * @param run 挤压逐格结果。@param hang 逐字悬挂结果。
     */
    fun assemble(run: PressRunResult, hang: HangResult): PressStatsSnapshot {
        val clampedCount = run.entries.count { it.clamped }
        val overflowCount = run.entries.count { it.overflow }
        val savedWidthPx = (run.originalWidthPx - run.squeezedWidthPx).coerceAtLeast(0.0)
        return PressStatsSnapshot(
            charCount = run.charCount,
            originalWidthPx = run.originalWidthPx,
            squeezedWidthPx = run.squeezedWidthPx,
            savedWidthPx = savedWidthPx,
            clampedCount = clampedCount,
            overflowCount = overflowCount,
            hungCount = hang.hungCount,
            pushbackCount = hang.pushbackCount,
        )
    }
}
