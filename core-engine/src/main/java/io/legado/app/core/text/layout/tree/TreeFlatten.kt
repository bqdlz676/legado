package io.legado.app.core.text.layout.tree

/**
 * 前序扁平化结果：序号按根到叶的前序遍历排定；深度路径记钳制后各级别序列。
 *
 * 为什么路径与节点分开放：压缩排布按序号消费一条线性表，缩进、归并、折叠归集都要回查
 * 祖先层级；挂在节点上遍历会重复走树，线性表上直接取 path 即可。
 *
 * @property node 原始节点。
 * @property ordinal 前序序号，从 0 起；跨多个根连续编号，不按根重置。
 * @property path 从根到本节点的级别路径（已钳制到 1..3）；渲染缩进与层级归并吃这条路径。
 * @property clamped 本节点原始 level 越过 1..3，被钳到最近端点。
 * @property parentOrdinal 父节点序号；根节点为 null。折叠归并与展开集合按父格归集，
 * 不走路径串匹配。
 */
data class FlatEntry(
    val node: ChapterNode,
    val ordinal: Int,
    val path: List<Int>,
    val clamped: Boolean,
    val parentOrdinal: Int?,
)

/**
 * 章节树扁平化：前序遍历、连续序号、深度路径、级别钳制。
 *
 * 为什么只钳不删：目录解析侧可能喂来 0 级或第四级脏数据，丢掉会让导航粒度静默变粗；
 * 钳到端点并留 clamped 痕迹，统计与排障能数出越界条目。
 */
object TreeFlatten {

    /** 级别下限：卷级。 */
    const val MIN_LEVEL = 1

    /** 级别上限：节级；更深层级并入此档，不另设第四级缩进。 */
    const val MAX_LEVEL = 3

    /** 把多棵根树按前序压成一张线性表；空根表返回空表，不抛空指针。 */
    fun flatten(roots: List<ChapterNode>): List<FlatEntry> {
        val out = mutableListOf<FlatEntry>()
        roots.forEach { root -> walk(root, parentOrdinal = null, parentPath = emptyList(), out) }
        return out
    }

    private fun walk(
        node: ChapterNode,
        parentOrdinal: Int?,
        parentPath: List<Int>,
        out: MutableList<FlatEntry>,
    ) {
        val clampedLevel = node.level.coerceIn(MIN_LEVEL, MAX_LEVEL)
        val entry = FlatEntry(
            node = node,
            ordinal = out.size,
            path = parentPath + clampedLevel,
            clamped = node.level != clampedLevel,
            parentOrdinal = parentOrdinal,
        )
        out.add(entry)
        node.children.forEach { child ->
            walk(child, parentOrdinal = entry.ordinal, parentPath = entry.path, out)
        }
    }
}
