package io.legado.app.core.text.layout.footnote

/**
 * 本页脚注统计。
 *
 * @property noteCount 本页落位注数（含 oversize 独占注）。
 * @property spillCount 顺延下一页的注数。
 * @property oversizeCount 单条超整页高的注数（是 [noteCount] 的子集）。
 * @property occupiedRows 注文占用总行数（不含分隔线占位）。
 */
data class FootnoteStats(
    val noteCount: Int,
    val spillCount: Int,
    val oversizeCount: Int,
    val occupiedRows: Int,
) {

    companion object {
        /** 空页脚统计：全零，不抛空指针。 */
        val Empty: FootnoteStats = FootnoteStats(0, 0, 0, 0)

        /** 从单页规划结果汇总；只读快照，不回写排布裁决。 */
        fun of(plan: FootPlan): FootnoteStats {
            if (plan.placed.isEmpty() && plan.spill.isEmpty()) return Empty
            return FootnoteStats(
                noteCount = plan.placed.size,
                spillCount = plan.spill.size,
                oversizeCount = plan.oversize.size,
                occupiedRows = plan.occupiedRows,
            )
        }
    }
}
