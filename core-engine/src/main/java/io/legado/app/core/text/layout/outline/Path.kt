package io.legado.app.core.text.layout.outline

/**
 * 从根到指定节点的完整路径解析：id 列表与标题列表成对返回，供目录高亮与上一层定位。
 *
 * 为什么路径同时给 id 与标题：同名章（各卷都有「序」）必须靠 id 链定位，标题只用于展示；
 * 只给标题会在同名节点间走错卷。
 */
object OutlinePath {

    /**
     * 一条已解析路径。
     *
     * @property ids 根到目标的节点 id 链；截断时只保留上限内前缀。
     * @property titles 与 [ids] 逐位对应的标题链。
     * @property flags 本路径留下的痕迹（ROOT_PATH / TOO_DEEP）。
     */
    data class Result(
        val ids: List<String>,
        val titles: List<String>,
        val flags: Set<OutlineFlag>,
    )

    /**
     * 取 [tree] 中 [nodeId] 的根到节点路径。
     *
     * @param maxDepth 路径长度上限（默认 8）；超出标 [OutlineFlag.TOO_DEEP] 并截断到上限，
     *   截断留痕，不静默丢弃。
     * @return 路径结果；nodeId 不存在返回 null（调用方按 MISS 计数）。
     */
    fun path(
        tree: OutlineBuild.Result,
        nodeId: String,
        maxDepth: Int = 8,
    ): Result? {
        val target = tree.byId[nodeId] ?: return null

        // 沿父链上溯到根；guard 兜底防残留环导致死循环（建树已断环，这里是第二道保险）。
        val chain = mutableListOf<OutlineNode>()
        val guard = mutableSetOf<String>()
        var cur: OutlineNode? = target
        while (cur != null && guard.add(cur.nodeId)) {
            chain.add(cur)
            cur = cur.parentId?.let { tree.byId[it] }
        }
        chain.reverse()

        val flags = mutableSetOf<OutlineFlag>()
        if (chain.size == 1) flags.add(OutlineFlag.ROOT_PATH)

        var ids = chain.map { it.nodeId }
        var titles = chain.map { it.title }
        if (chain.size > maxDepth) {
            flags.add(OutlineFlag.TOO_DEEP)
            ids = ids.take(maxDepth)
            titles = titles.take(maxDepth)
        }
        return Result(ids, titles, flags.toSet())
    }
}
