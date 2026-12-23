package io.legado.app.core.index.toc.collapse

import io.legado.app.core.index.toc.tree.TocNode
import io.legado.app.core.index.toc.tree.TreeFlatten

/**
 * 同屏可见行数上限与自动折叠策略纯规则内核。
 *
 * 为什么归 core/index：行数超限时先折哪个分支、折到几行为止，是给定树快照与折叠集合后的
 * 纯拓扑 / 数值规则，可在纯 JVM 下单测；本件不持有视图状态、不读时钟 / 网络，不引用平台包
 * 与视觉层包。滚动懒加载、面板像素测量归接线层，本件只出自动折叠后的可见行序列。
 *
 * 〔策略冻结〕
 * - 上限 [maxVisibleRows] ≤ 0 时回落 [DEFAULT_MAX_VISIBLE_ROWS]，不除零、不折到空。
 * - 超限自动折叠候选：可见行里「可展开且尚未折叠」的节点，取最右（最深分支优先）一条收起；
 *   叶子不可折叠，不参与候选。
 * - 自动折叠只追加进本次裁决结果的自动折叠集，不改写传入的 [CollapseSet]；手动折叠原样保留。
 * - 全部节点都已无可折叠分支仍超限：停止折叠，如实返回当前行序列，不硬砍行。
 */
object CollapseLimit {

    /** 默认同屏可见行数上限：规格未给面板行数，兜底档位（约两屏目录条目）。 */
    const val DEFAULT_MAX_VISIBLE_ROWS: Int = 200

    /**
     * 上限裁决结果（不可变）。
     *
     * @param rows 裁决后的可见行序列。
     * @param autoCollapsed 本次自动折叠追加的章序集合；不含传入的既有手动折叠。
     * @param visibleRowCount 可见行数，与 [rows] 条数一致。
     * @param reachedCap 是否收敛到上限内；false 表示已无可折叠分支、仍超限。
     */
    data class LimitResult(
        val rows: List<TreeFlatten.FlattenRow>,
        val autoCollapsed: Set<Int>,
        val visibleRowCount: Int,
        val reachedCap: Boolean,
    )

    /**
     * 超限收口门面：展平 → 超限则循环收最右可展开分支 → 收敛或无候选即止。
     * 本函数纯：不就地改动入参树与折叠集合，同输入两次调用结果逐行一致。
     */
    fun enforce(
        roots: List<TocNode>,
        collapsed: CollapseSet,
        maxVisibleRows: Int,
    ): LimitResult {
        val cap = if (maxVisibleRows > 0) maxVisibleRows else DEFAULT_MAX_VISIBLE_ROWS
        var working = collapsed
        val auto = mutableSetOf<Int>()

        while (true) {
            val result = TreeFlatten.flatten(roots, working.collapsedChapterNos)
            if (result !is TreeFlatten.FlattenResult.Visible) {
                return LimitResult(emptyList(), auto.toSet(), 0, reachedCap = false)
            }
            if (result.rows.size <= cap) {
                return LimitResult(
                    rows = result.rows,
                    autoCollapsed = auto.toSet(),
                    visibleRowCount = result.rows.size,
                    reachedCap = true,
                )
            }
            val candidate = result.rows.lastOrNull { it.canExpand && !it.collapsed }
                ?: return LimitResult(
                    rows = result.rows,
                    autoCollapsed = auto.toSet(),
                    visibleRowCount = result.rows.size,
                    reachedCap = false,
                )
            working = working.add(candidate.chapterNo)
            auto += candidate.chapterNo
        }
    }
}
