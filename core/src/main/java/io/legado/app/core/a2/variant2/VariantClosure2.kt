package io.legado.app.core.a2.variant2

/**
 * 异体字映射内核：一对多登记、闭包展开、冲突标注。
 *
 * 口径：
 * - 一个正体可挂多个异体；一个异体只认首个正体，再挂第二个标 CONFLICT 且不覆写。
 * - 闭包沿「正体 → 异体」与「异体 → 正体」双向边做 BFS；访问集去环，迭代式队列
 *   不递归，链再长也不爆栈。
 * - 空白标识、自环判 INVALID，不入索引、不计冲突。
 *
 * 为什么与既有 lexicon/variant2 并存：本包服务 core/a2 纯计算面，符号全部带 2 后缀，
 * 不删不改既有实现，后续可逐包灰度对照口径。
 */
class VariantClosure2 {

    /** 正体 → 名下异体（登记序）。 */
    private val standardToVariants = mutableMapOf<String, MutableList<String>>()

    /** 异体 → 所属正体（首个登记关系）。 */
    private val variantToStandard = mutableMapOf<String, String>()

    /** 登记阶段命中冲突的异体标识集合，供闭包展开标注。 */
    private val conflicted = mutableSetOf<String>()

    /** 已入账异体对条数（不含冲突拒登与非法输入）。 */
    var linkCount = 0
        private set

    /** 一异体二正体的冲突累计次数。 */
    var conflictCount = 0
        private set

    /**
     * 登记一对正异体。
     *
     * @return OK 新入账或同对幂等；CONFLICT 异体另有所属；INVALID 脏输入
     */
    fun register(standard: String, variant: String): MapVerdict2 {
        if (standard.isBlank() || variant.isBlank()) return MapVerdict2.INVALID
        if (standard == variant) return MapVerdict2.INVALID

        val prior = variantToStandard[variant]
        when {
            prior == standard -> return MapVerdict2.OK
            prior != null -> {
                conflictCount++
                conflicted.add(variant)
                return MapVerdict2.CONFLICT
            }
        }
        variantToStandard[variant] = standard
        standardToVariants.getOrPut(standard) { mutableListOf() }.add(variant)
        linkCount++
        return MapVerdict2.OK
    }

    /** 取某正体名下全部异体，按登记序；无登记返空表。 */
    fun variantsOf(standard: String): List<String> =
        standardToVariants[standard].orEmpty().toList()

    /** 反查异体所属正体；未登记返 null。 */
    fun standardOf(variant: String): String? = variantToStandard[variant]

    /**
     * 闭包展开：从根出发沿双向边 BFS，直接邻接 depth 1，传递可达 depth ≥ 2。
     *
     * 访问集在入队时标记，避免环上重复入队；冲突异体在结果 conflicts 中单列。
     */
    fun closureOf(token: String): ClosureResult {
        if (token.isBlank()) {
            return ClosureResult(token, emptyList(), emptyList(), invalid = true)
        }
        val visited = linkedSetOf<String>()
        val queue = ArrayDeque<Pair<String, Int>>()
        val nodes = mutableListOf<ClosureNode>()
        queue.add(token to 0)
        visited.add(token)

        while (queue.isNotEmpty()) {
            val (cur, depth) = queue.removeFirst()
            val kind = when {
                depth == 0 -> ClosureKind2.SELF
                depth == 1 -> ClosureKind2.DIRECT
                else -> ClosureKind2.TRANSITIVE
            }
            nodes.add(ClosureNode(cur, kind, depth))

            val neighbors = mutableListOf<String>()
            standardToVariants[cur]?.let { neighbors.addAll(it) }
            variantToStandard[cur]?.let { neighbors.add(it) }
            for (nb in neighbors) {
                if (visited.add(nb)) queue.add(nb to depth + 1)
            }
        }

        val conflicts = nodes.map { it.token }.filter { it in conflicted }
        return ClosureResult(token, nodes, conflicts, invalid = false)
    }

    /** 已登记异体数。 */
    fun variantCount(): Int = variantToStandard.size

    /** 已登记正体数。 */
    fun standardCount(): Int = standardToVariants.size
}
