package io.legado.app.core.a2.tree2

/**
 * 同层排序辅助件：字典序升序；目录优先开关下，含子节点的目录排在叶节点之前。
 *
 * 为什么排序独立成件：建树挂接按输入次序，排序是展示层口径；
 * 排序规则调整不影响挂接与重复判定，两层解耦便于对账。
 */
internal object Tree2Order {

    /**
     * 对一层节点排序并返回新表。
     *
     * @param nodes 待排序同层节点
     * @param dirFirst true 时目录（有子节点）在前，组内仍按字典序；false 时纯字典序
     */
    fun sort(nodes: List<Tree2Node>, dirFirst: Boolean): List<Tree2Node> {
        if (!dirFirst) return nodes.sortedBy { it.name }
        return nodes.sortedWith(
            compareByDescending<Tree2Node> { it.children.isNotEmpty() }
                .thenBy { it.name },
        )
    }
}
