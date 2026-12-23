package io.legado.app.core.index.toc.collapse

import io.legado.app.core.index.toc.tree.TocNode
import io.legado.app.core.index.toc.tree.TocTree

/**
 * 折叠策略三档裁决纯规则内核：默认全展开 / 仅顶层 / 记住上次。
 *
 * 为什么归 core/index：策略到折叠集合的映射是给定树快照与上次记忆后的纯规则，可在纯 JVM 下单测；
 * 本件不读时钟 / 网络、不写库，不引用平台包与视觉层包。用户手动折叠的逐条增删归 [CollapseSet]，
 * 上次记忆的编解码归 [CollapsePersist]，本枚举只出「策略 → 折叠集合」的裁决结果。
 *
 * 〔三档口径冻结〕
 * - [ExpandAll]：全展开，折叠集合恒为空；不保留任何历史折叠。
 * - [TopOnly]：仅顶层可见——所有 level > 0 的节点进折叠集合，顶层卷自身不折叠。
 * - [RememberLast]：记住上次——原样采纳持久化快照；快照为空即全展开，不补猜默认折叠。
 */
enum class CollapsePolicy {
    ExpandAll,
    TopOnly,
    RememberLast,
    ;

    /**
     * 按本档裁决折叠集合。
     *
     * @param roots 顶层节点列表；[TopOnly] 据此收全部非顶层节点。
     * @param persisted 上次记忆集合；[RememberLast] 原样采纳，其余档不读它。
     */
    fun resolve(roots: List<TocNode>, persisted: CollapseSet): CollapseSet = when (this) {
        ExpandAll -> CollapseSet.empty()
        TopOnly -> collapseNonRoot(roots)
        RememberLast -> persisted
    }
}

/** 收集全部非顶层（level > 0）节点章序；递归遍历，叶子与卷标题一视同仁。 */
private fun collapseNonRoot(roots: List<TocNode>): CollapseSet {
    val nos = mutableListOf<Int>()
    fun walk(node: TocNode) {
        if (node.level > TocTree.ROOT_LEVEL) nos += node.chapterNo
        node.children.forEach { walk(it) }
    }
    roots.forEach { walk(it) }
    return CollapseSet.of(*nos.toIntArray())
}
