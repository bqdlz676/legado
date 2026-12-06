package io.legado.app.core.novelty.curio.taxonomy

/**
 * 分类树写入内核：插入去重、深度闸、父引用挂接（纯规则，零平台依赖）。
 *
 * 为什么是类：树内部需要可变节点映射；本件只暴露封闭回执与只读快照，内部映射不外露。
 * 不读时钟、不碰 IO、不持线程；排序口径委托 [TaxonomyQuery]，节点形态见 [TaxonNode]。
 *
 * 〔口径冻结〕
 * - 闸序：非法节点 → 重复 id → 父缺失 → 超深 → 插入。前置闸在前，任一命中即返回。
 * - 根节点 `parentId` 为 `null`（空白串按根处理）；其余父 id 必须已在库，否则悬空拒插。
 * - 深度：根 0，逐层 +1；超 [maxDepth] 拒插并给原因，不静默截断层级。
 */
class TaxonomyTree(
    /** 允许的最大层级深度（含本值）；默认 6，覆盖「大类 → 子类 → 器物」三层以上。 */
    private val maxDepth: Int = DEFAULT_MAX_DEPTH,
) {

    /** id → 节点；保持首入次序，快照排序另由查询件确定性收口。 */
    private val nodes = LinkedHashMap<String, TaxonNode>()

    /**
     * 插入一个器类节点。
     *
     * @param id 节点稳定标识；空白 / 纯空白落非法节点态。
     * @param label 节点展示名；空白落非法节点态。
     * @param parentId 父节点 id；`null` 或空白表示根节点。
     * @param rank 同层排序权重，默认 0；规则见 [TaxonomyQuery.Order]。
     */
    fun insert(
        id: String,
        label: String,
        parentId: String?,
        rank: Int = 0,
    ): TaxonomyInsertResult {
        // 第一闸：id / 标签空白不入库，避免脏节点占坑。
        if (id.isBlank() || label.isBlank()) {
            return TaxonomyInsertResult.IllegalNode(
                id = id,
                reason = "节点 id 或标签为空白，拒绝插入",
            )
        }
        // 第二闸：id 重复走去重分支，不覆盖既有节点。
        if (nodes.containsKey(id)) {
            return TaxonomyInsertResult.Duplicate(
                existingId = id,
                reason = "库内已存在同 id 节点 $id，重复插入被拒",
            )
        }

        val normalizedParent = parentId?.takeIf { it.isNotBlank() }
        val parent = normalizedParent?.let { nodes[it] }
        // 第三闸：非根父节点必须已在库，防悬空引用。
        if (normalizedParent != null && parent == null) {
            return TaxonomyInsertResult.MissingParent(
                id = id,
                parentId = normalizedParent,
                reason = "父节点 $normalizedParent 不在库内，拒绝插入 $id",
            )
        }

        val depth = (parent?.depth ?: -1) + 1
        // 第四闸：超深拒插，防层级失控成链。
        if (depth > maxDepth) {
            return TaxonomyInsertResult.DepthOverflow(
                id = id,
                depth = depth,
                maxDepth = maxDepth,
                reason = "节点 $id 深度 $depth 超过上限 $maxDepth，拒绝插入",
            )
        }

        val node = TaxonNode(
            id = id,
            label = label,
            parentId = normalizedParent,
            depth = depth,
            rank = rank,
            children = emptyList(),
        )
        nodes[id] = node
        if (parent != null) attachChild(parent.id, id)
        return TaxonomyInsertResult.Inserted(node)
    }

    /** 按 id 查节点；不存在返 `null`。纯查询，不改结构。 */
    fun node(id: String): TaxonNode? = nodes[id]

    /** 全库节点确定性快照；只读派生表。 */
    fun snapshot(): List<TaxonNode> = TaxonomyQuery.all(nodes)

    /** 根节点表；次序同查询件排序口径。 */
    fun roots(): List<TaxonNode> = TaxonomyQuery.roots(nodes)

    /** 库内节点条数。 */
    fun size(): Int = nodes.size

    /** 把子 id 挂到父节点 children 表；父节点不可变，复制后回写。 */
    private fun attachChild(parentId: String, childId: String) {
        val parent = nodes[parentId] ?: return
        nodes[parentId] = parent.copy(children = parent.children + childId)
    }

    companion object {
        /** 默认深度上限；集中常量，调参只改这一处。 */
        const val DEFAULT_MAX_DEPTH: Int = 6
    }
}
