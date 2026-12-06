package io.legado.app.core.index.toc.tree

/**
 * 树展开 → 可见行序列 纯规则内核：吃树快照 + 折叠章序集合，出前序可见行。
 *
 * 为什么归 core/index：折叠态下哪些行进可见序列、被折叠子孙记多少、缩进按层级差算，都是给定
 * 树快照与折叠集合后的纯拓扑规则，可在纯 JVM 下单测；本件不持有视图状态、不读时钟、不读全局
 * 状态，不引用平台包与视觉层包。树控件渲染、手势归接线层，本件只出一维行数据。
 *
 * 〔口径冻结〕层级 0 起始；前序遍历；折叠节点的整棵子树不进可见行，但被折叠子孙总数记在该行上，
 * 避免用户误以为内容丢失；空树落 [FlattenResult.EmptyCatalog]，禁 `null` 兜底、禁静默丢行。
 */
object TreeFlatten {

    /** 缩进单位步长：每深一层缩进累加一个单位；接线层按自身像素 / dp 口径乘成实际缩进。 */
    const val INDENT_STEP: Int = 1

    /**
     * 可见行（不可变纯数据；展平函数只读输入树，不就地改任何字段）。
     *
     * @param chapterNo 对应 [TocNode.chapterNo]，折叠 / 点击回传用。
     * @param title 展示标题，保留节点原文。
     * @param level 原始层级，0 = 顶层；缩进按 [indent] 算，本字段保留原始口径供回源。
     * @param indent 缩进级：层级相对根级的差值。
     * @param charCount 节点字数原样透传。
     * @param canExpand 是否存在直接子节点；叶子不可展开。
     * @param collapsed 本节点是否处于折叠态（章序在折叠集合内且可展开）。
     * @param foldedDescendantCount 被折叠子孙数；展开态与叶子均为 0。
     */
    data class FlattenRow(
        val chapterNo: Int,
        val title: String,
        val level: Int,
        val charCount: Int,
        val indent: Int,
        val canExpand: Boolean,
        val collapsed: Boolean,
        val foldedDescendantCount: Int,
    )

    /** 展平封闭结果：可见序列 / 空目录 两态互斥，禁 `null`。 */
    sealed interface FlattenResult {
        /**
         * 可见序列：[rows] 前序排列；[totalNodeCount] 全树节点总数（含被折叠隐藏者），
         * 供上层核对「可见行数 + 各行被折叠子孙数 = 总节点数」。
         */
        data class Visible(val rows: List<FlattenRow>, val totalNodeCount: Int) : FlattenResult

        /** 空目录态：roots 为空表；上层必须走空态分支。 */
        data class EmptyCatalog(val reason: String) : FlattenResult
    }

    /** 全树节点总数预算：前序遍历计数，折叠态下也不漂移。 */
    private fun countNodes(nodes: List<TocNode>): Int =
        nodes.sumOf { 1 + countNodes(it.children) }

    /**
     * 展平门面：空表拦截 → 前序遍历 → 折叠子孙计数。本函数纯：不抛运行时异常、不就地改动
     * 入参树与折叠集合；同输入两次调用行序列逐行一致。
     *
     * @param roots 顶层节点列表，顺序即原目录顺序。
     * @param collapsedChapterNos 折叠节点章序集合；集合内节点整棵子树隐藏。
     */
    fun flatten(roots: List<TocNode>, collapsedChapterNos: Set<Int>): FlattenResult {
        if (roots.isEmpty()) {
            return FlattenResult.EmptyCatalog("目录为空：无卷 / 章 / 节节点可展平")
        }

        val rows = mutableListOf<FlattenRow>()

        fun walk(node: TocNode) {
            val isCollapsed = node.hasChildren && node.chapterNo in collapsedChapterNos
            val folded = if (isCollapsed) node.descendantCount() else 0
            rows += FlattenRow(
                chapterNo = node.chapterNo,
                title = node.title,
                level = node.level,
                charCount = node.charCount,
                indent = (node.level - TocTree.ROOT_LEVEL) * INDENT_STEP,
                canExpand = node.hasChildren,
                collapsed = isCollapsed,
                foldedDescendantCount = folded,
            )
            if (!isCollapsed) {
                node.children.forEach { walk(it) }
            }
        }

        roots.forEach { walk(it) }
        return FlattenResult.Visible(rows = rows.toList(), totalNodeCount = countNodes(roots))
    }
}
