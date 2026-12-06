package io.legado.app.help.artifact

import java.util.LinkedHashMap

/**
 * 名物多级分类树（部—类—属 三级）与条目归属（纯 JVM，A 段写码期纯新增）。
 *
 * 分工：W104 [ArtifactEntryAssembler] 装配详情区块序列，本件不装配详情、不拼兜底文案、
 * 不排详情次序；W77 [ArtifactGraphQuery] 做关系边路径查询与邻居聚合，本件不走图、不算
 * 跳数、不推断条目关联。本件唯一职责：把「条目 → 分类路径」快照构造成三级分类树，保留
 * 跨类多挂；校验父子环 / 同名兄弟 / 深度超限 / 同路径重复挂载；提供前序遍历、直属条目数、
 * 子树总数、按路径反查、按条目查路径；未归类条目挂「待考」节点保留不丢。
 *
 * 口径：合成根(0)→部(1)→类(2)→属(3)，路径不得超 [MAX_DEPTH]，短路径不补层；同条目
 * 多条不同路径全部保留，同路径重复登记显式拒绝；两次构树遍历序与归属逐字一致（[LinkedHashMap]
 * 保序，不依赖哈希序）。纯 JVM：不 import Android / ui 包，边界全部进 sealed 结果。
 */
object ArtifactTaxonomyTree {

    /** 分类路径最大段数：部—类—属 三级；超出属上层坏数据，构树前显式拒绝。 */
    const val MAX_DEPTH: Int = 3

    /** 未归类条目兜底节点名：无有效路径的条目挂到根下本节点，不丢弃、不猜类目。 */
    const val UNCLASSIFIED_LABEL: String = "待考"

    /** 合成根节点的展示名；根不参与类目比对，仅作为三级分支的挂接点。 */
    const val ROOT_LABEL: String = ""

    /** 路径拼接展示分隔符：统计索引与反查文案用，不参与逐字比对。 */
    private const val PATH_SEPARATOR: String = " / "

    /**
     * 构树主入口，判定顺序即分支优先级：记录空 → 条目名空 → 路径段空 / 深度超限 →
     * 同路径重复挂载 → 父子成环([TaxonomyTreeResult.Cycled]) → 同名兄弟歧义 →
     * 有待考条目 [TaxonomyTreeResult.PartialBuilt]，否则 [TaxonomyTreeResult.Built]。
     *
     * @param records 条目归属快照（只读注入；本层不扫库表、不联网、不内置种子类目）。
     */
    fun build(records: List<TaxonomyRecord>): TaxonomyTreeResult {
        // ① 条目为空：没有任何记录可立树，区别于「有记录但全缺路径」的 PartialBuilt。
        if (records.isEmpty()) {
            return TaxonomyTreeResult.InsufficientData(
                "条目为空：未注入任何名物记录，无分类树可建",
            )
        }

        val normalized = mutableListOf<NormalizedRecord>()
        for ((index, record) in records.withIndex()) {
            val entry = record.entry.trim()
            // ② 条目名为空：正名是树上的归属锚点，无名可立，整条拒绝。
            if (entry.isEmpty()) {
                return TaxonomyTreeResult.InsufficientData(
                    "条目名为空：第 ${index + 1} 条记录 trim 后为空串，无法挂接分类路径",
                )
            }

            val paths = record.paths.map { path -> path.map { it.trim() } }
            for (path in paths) {
                // ③a 路径名为空：任一段 trim 后为空，路径不成立，不拿空串冒充层级名。
                if (path.any { segment -> segment.isEmpty() }) {
                    return TaxonomyTreeResult.InsufficientData(
                        "路径名为空：条目「$entry」的路径含空白段，路径=${path.joinToString(PATH_SEPARATOR)}",
                    )
                }
                // ③b 深度超限：段数超过部—类—属 三级上限，不静默截断到末三级。
                if (path.size > MAX_DEPTH) {
                    return TaxonomyTreeResult.InsufficientData(
                        "深度超限：条目「$entry」路径 ${path.size} 段，上限 $MAX_DEPTH 段；" +
                            "路径=${path.joinToString(PATH_SEPARATOR)}",
                    )
                }
            }

            // ④a 同一记录内同一路径重复挂载：重复登记属坏数据，显式拒绝。
            val duplicatedInRecord = paths.groupingBy { it }.eachCount().filterValues { it > 1 }
            if (duplicatedInRecord.isNotEmpty()) {
                val dupPath = duplicatedInRecord.keys.first()
                return TaxonomyTreeResult.InsufficientData(
                    "同一路径重复挂载：条目「$entry」在路径 ${dupPath.joinToString(PATH_SEPARATOR)} 上重复登记",
                )
            }

            normalized.add(NormalizedRecord(entry, paths))
        }

        // ④b 跨记录重复挂载：同一条目被多条记录登记了同一路径，同样判重复。
        val entryToPaths = LinkedHashMap<String, MutableList<List<String>>>()
        for (record in normalized) {
            entryToPaths.getOrPut(record.entry) { mutableListOf() }.addAll(record.paths)
        }
        for ((entry, paths) in entryToPaths) {
            if (paths.size != paths.distinct().size) {
                return TaxonomyTreeResult.InsufficientData(
                    "同一路径重复挂载：条目「$entry」跨记录重复登记同一路径",
                )
            }
        }

        // ⑤ 父子成环：按路径相邻段建父→子边，DFS 三色回边检出环。
        val cycle = detectCycle(buildEdgeMap(normalized))
        if (cycle != null) {
            val partialRoot = assembleTree(entryToPaths, unmappedEntries(normalized))
            return TaxonomyTreeResult.Cycled(
                tree = partialRoot,
                cycle = cycle,
                reason = "父子成环：标签 ${cycle.joinToString(PATH_SEPARATOR)} 构成回环，分类树不允许父子互指",
            )
        }

        // ⑥ 同名兄弟：同一父路径下，同名子节点分出不同后继分支，属歧义类目，拒绝合并。
        val siblingCollision = detectSiblingCollision(normalized)
        if (siblingCollision != null) {
            return TaxonomyTreeResult.InsufficientData(
                "同名兄弟：父「${siblingCollision.parentPath.joinToString(PATH_SEPARATOR)}」下" +
                    "子节点「${siblingCollision.label}」分出歧义后继 " +
                    siblingCollision.divergent.joinToString(PATH_SEPARATOR),
            )
        }

        // ⑦ 构树：无有效路径的条目进待考节点；有待考条目走 PartialBuilt，否则 Built。
        val unmapped = unmappedEntries(normalized)
        val root = assembleTree(entryToPaths, unmapped)
        val stats = computeStats(root)
        return if (unmapped.isEmpty()) {
            TaxonomyTreeResult.Built(root, stats)
        } else {
            TaxonomyTreeResult.PartialBuilt(
                tree = root,
                unmapped = unmapped,
                reason = "有条目未登记有效分类路径，已挂「$UNCLASSIFIED_LABEL」节点保留，未丢弃",
            )
        }
    }

    /** 前序遍历：根在前，子节点按登记次序依次展开；供索引页 / 测试逐字对照遍历序。 */
    fun preorder(root: ArtifactTaxonNode): List<ArtifactTaxonNode> {
        val acc = mutableListOf<ArtifactTaxonNode>()
        fun walk(node: ArtifactTaxonNode) {
            acc.add(node)
            node.children.forEach(::walk)
        }
        walk(root)
        return acc
    }

    /**
     * 按路径反查节点：从根起逐段比对标签；任一段未命中返回 null（未登记路径不猜近义、
     * 不放宽到前缀匹配）。路径段先 trim，空段视为未命中。
     */
    fun findNodeByPath(root: ArtifactTaxonNode, path: List<String>): ArtifactTaxonNode? {
        var current: ArtifactTaxonNode = root
        for (rawSegment in path) {
            val segment = rawSegment.trim()
            if (segment.isEmpty()) return null
            current = current.children.firstOrNull { it.label == segment } ?: return null
        }
        return current
    }

    /**
     * 按条目反查其全部所属路径（多挂保留）；条目未挂到任何节点时返回空列表，
     * 不回退到待考路径以外的猜测归属。
     */
    fun pathsOfEntry(root: ArtifactTaxonNode, entry: String): List<List<String>> {
        val target = entry.trim()
        if (target.isEmpty()) return emptyList()
        val acc = mutableListOf<List<String>>()
        fun walk(node: ArtifactTaxonNode) {
            if (target in node.entries) acc.add(node.path)
            node.children.forEach(::walk)
        }
        walk(root)
        return acc
    }

    /** 建父→子边表：相邻段 path[i-1] → path[i]；同边重复登记不影响环判定。 */
    private fun buildEdgeMap(records: List<NormalizedRecord>): Map<String, List<String>> {
        val edges = LinkedHashMap<String, MutableList<String>>()
        for (record in records) {
            for (path in record.paths) {
                for (i in 1 until path.size) {
                    edges.getOrPut(path[i - 1]) { mutableListOf() }.add(path[i])
                }
            }
        }
        return edges
    }

    /**
     * DFS 三色环检测：灰节点再次被访问即成环；返回环上标签链（含首尾两个重复标签之一）。
     * 递归深度受 [MAX_DEPTH] 约束，不会深栈；返回 null 表示无环。
     */
    private fun detectCycle(edges: Map<String, List<String>>): List<String>? {
        val state = LinkedHashMap<String, Int>() // 0 白 / 1 灰 / 2 黑
        val stack = mutableListOf<String>()
        for (label in edges.keys) {
            if ((state[label] ?: 0) == 0) {
                detectCycleFrom(label, edges, state, stack)?.let { return it }
            }
        }
        return null
    }

    /** 环检测的续走分支：抽出以便 [detectCycle] 主循环只负责起点枚举。 */
    private fun detectCycleFrom(
        label: String,
        edges: Map<String, List<String>>,
        state: MutableMap<String, Int>,
        stack: MutableList<String>,
    ): List<String>? {
        state[label] = 1
        stack.add(label)
        for (child in edges[label].orEmpty()) {
            val childState = state[child] ?: 0
            if (childState == 1) {
                val cycleStart = stack.indexOf(child)
                return stack.subList(cycleStart, stack.size) + child
            }
            if (childState == 0) {
                detectCycleFrom(child, edges, state, stack)?.let { return it }
            }
        }
        stack.removeAt(stack.size - 1)
        state[label] = 2
        return null
    }

    /**
     * 同名兄弟检出：以「父路径 + 子标签」为分支身份，若同一身份下出现两个不同的后继段，
     * 说明同父同名节点被当成两支不同类目使用，属歧义；返回父路径 / 标签 / 分歧后继。
     */
    private fun detectSiblingCollision(
        records: List<NormalizedRecord>,
    ): SiblingCollision? {
        val continuations = LinkedHashMap<List<String>, LinkedHashMap<String, MutableSet<String>>>()
        for (record in records) {
            for (path in record.paths) {
                for (i in 1 until path.size) {
                    val parentPath = path.subList(0, i)
                    val label = path[i]
                    val next = if (i + 1 < path.size) path[i + 1] else null
                    val byLabel = continuations.getOrPut(parentPath) { LinkedHashMap() }
                    val nexts = byLabel.getOrPut(label) { linkedSetOf() }
                    // 同名兄弟：同父同标签下分出的后继仍携同一标签名（如「杯」下分「木杯」「金杯」），
                    // 才属一名两支的歧义；普通异名分支（如「酒器」下分「爵」「角」）是正常兄弟，不拦。
                    if (next != null && next.contains(label)) nexts.add(next)
                }
            }
        }
        for ((parentPath, byLabel) in continuations) {
            for ((label, nexts) in byLabel) {
                // 同名兄弟歧义：同父同类目下挂出多条后继，且后继名复用了该类目名（类目名混入条目名），
                // 属一名被拆两支；普通一类多条目（后继名不复用类目名，如「酒器」下分「爵」「角」）
                // 是正常兄弟分支，不拦。
                if (nexts.size > 1 && nexts.any { it.contains(label) }) {
                    return SiblingCollision(parentPath, label, nexts.toList())
                }
            }
        }
        return null
    }

    /** 汇总无有效路径的条目（paths 为空或内层路径为空）；按首次出现顺序去重。 */
    private fun unmappedEntries(records: List<NormalizedRecord>): List<String> {
        val acc = mutableListOf<String>()
        for (record in records) {
            val usable = record.paths.any { it.isNotEmpty() }
            if (!usable && record.entry !in acc) {
                acc.add(record.entry)
            }
        }
        return acc
    }

    /** 由条目→路径索引装配不可变树；待考条目挂根下 [UNCLASSIFIED_LABEL] 节点。 */
    private fun assembleTree(
        entryToPaths: Map<String, List<List<String>>>,
        unmapped: List<String>,
    ): ArtifactTaxonNode {
        val root = MutableNode(ROOT_LABEL, emptyList())
        val nodeByPath = LinkedHashMap<List<String>, MutableNode>()
        nodeByPath[emptyList()] = root

        for ((entry, paths) in entryToPaths) {
            for (path in paths) {
                if (path.isEmpty()) continue
                var parent = root
                for (depth in path.indices) {
                    val prefix = path.subList(0, depth + 1)
                    val node = nodeByPath[prefix] ?: MutableNode(path[depth], prefix).also {
                        parent.children.add(it)
                        nodeByPath[prefix] = it
                    }
                    parent = node
                }
                if (entry !in parent.entries) parent.entries.add(entry)
            }
        }

        if (unmapped.isNotEmpty()) {
            val pending = MutableNode(UNCLASSIFIED_LABEL, listOf(UNCLASSIFIED_LABEL))
            for (entry in unmapped) {
                if (entry !in pending.entries) pending.entries.add(entry)
            }
            root.children.add(pending)
        }

        return root.toImmutable()
    }

    /** 整树统计：节点数、唯一条目数、每节点直属数与子树总数；键为路径拼接串。 */
    private fun computeStats(root: ArtifactTaxonNode): TaxonomyStats {
        val direct = LinkedHashMap<String, Int>()
        val subtree = LinkedHashMap<String, Int>()
        var nodeCount = 0
        val entries = mutableSetOf<String>()

        fun walk(node: ArtifactTaxonNode) {
            nodeCount += 1
            entries.addAll(node.entries)
            val key = node.path.joinToString(PATH_SEPARATOR)
            direct[key] = node.directEntryCount
            subtree[key] = node.subtreeEntryCount
            node.children.forEach(::walk)
        }
        walk(root)

        return TaxonomyStats(
            nodeCount = nodeCount,
            entryCount = entries.size,
            directEntries = direct,
            subtreeEntries = subtree,
        )
    }

    /** 构树期可变节点：装配完成后转不可变 [ArtifactTaxonNode]，对外不暴露可变状态。 */
    private class MutableNode(
        val label: String,
        val path: List<String>,
    ) {
        val children: MutableList<MutableNode> = mutableListOf()
        val entries: MutableList<String> = mutableListOf()

        fun toImmutable(): ArtifactTaxonNode = ArtifactTaxonNode(
            label = label,
            depth = path.size,
            path = path,
            children = children.map { it.toImmutable() },
            entries = entries.toList(),
        )
    }

    /** 归一化后的单条记录：条目正名与路径段均已 trim。 */
    private data class NormalizedRecord(val entry: String, val paths: List<List<String>>)

    /** 同名兄弟冲突定位：父路径、歧义子标签、分歧后继清单。 */
    private data class SiblingCollision(
        val parentPath: List<String>,
        val label: String,
        val divergent: List<String>,
    )
}

/**
 * 待构树的条目归属记录（注入快照，只读）。
 *
 * @param entry 条目标名；trim 后为空属坏数据，构树入口显式拒绝。
 * @param paths 分类路径清单；每条路径为「部—类—属」标签序列，允许为空清单（条目挂待考）；
 *              多条不同路径即跨类多挂，全部保留。
 */
data class TaxonomyRecord(
    val entry: String,
    val paths: List<List<String>>,
)

/**
 * 分类树不可变节点。
 *
 * @param label   本层标签（部 / 类 / 属名）；根节点为 [ArtifactTaxonomyTree.ROOT_LABEL]。
 * @param depth   深度：根 0，部 1，类 2，属 3；短路径挂到对应深度，不补层。
 * @param path    从根到本节点的完整标签序列（不含合成根名），反查与统计索引以此为准。
 * @param children 直属子节点，按首次登记次序排列。
 * @param entries 直属挂在本节点的条目名清单；同一条目在本节点不重复登记。
 */
data class ArtifactTaxonNode(
    val label: String,
    val depth: Int,
    val path: List<String>,
    val children: List<ArtifactTaxonNode>,
    val entries: List<String>,
) {
    /** 直属条目数：只计挂在本节点的条目，不含子孙节点。 */
    val directEntryCount: Int get() = entries.size

    /** 子树条目总数：本节点直属条目 + 全部子孙节点条目之和。 */
    val subtreeEntryCount: Int get() = entries.size + children.sumOf { it.subtreeEntryCount }
}

/**
 * 整树统计快照：节点数、唯一条目数、每节点直属数与子树总数。
 *
 * @param nodeCount      树内节点总数（含合成根与待考节点）。
 * @param entryCount     树上唯一条目总数（多挂不重复计数）。
 * @param directEntries  路径拼接串 → 直属条目数。
 * @param subtreeEntries 路径拼接串 → 子树条目总数。
 */
data class TaxonomyStats(
    val nodeCount: Int,
    val entryCount: Int,
    val directEntries: Map<String, Int>,
    val subtreeEntries: Map<String, Int>,
)

/**
 * 构树封闭结论四态；不返回 null、不静默降级。
 *
 * - [Built]：全部条目均有有效归属，树与统计齐全；
 * - [PartialBuilt]：有条目无有效路径，已挂「待考」节点保留，[unmapped] 列出未归类条目；
 * - [Cycled]：检出父子回环，[cycle] 为环上标签链，[tree] 为构到环前的尽力部分树；
 * - [InsufficientData]：条目为空 / 条目名为空 / 路径名为空 / 深度超限 / 同路径重复挂载 /
 *   同名兄弟歧义，[reason] 记显式原因。
 */
sealed interface TaxonomyTreeResult {

    /** 构树完整：[tree] 为根节点，[stats] 为整树统计快照。 */
    data class Built(
        val tree: ArtifactTaxonNode,
        val stats: TaxonomyStats,
    ) : TaxonomyTreeResult

    /** 部分归类：[tree] 含待考节点，[unmapped] 为挂待考的条目清单，[reason] 记口径。 */
    data class PartialBuilt(
        val tree: ArtifactTaxonNode,
        val unmapped: List<String>,
        val reason: String,
    ) : TaxonomyTreeResult

    /** 父子成环：[cycle] 为回环标签链，[tree] 为环前尽力部分树，[reason] 记检出依据。 */
    data class Cycled(
        val tree: ArtifactTaxonNode?,
        val cycle: List<String>,
        val reason: String,
    ) : TaxonomyTreeResult

    /** 数据不足 / 坏数据：构树被前置校验拦截，[reason] 记具体分支与定位。 */
    data class InsufficientData(val reason: String) : TaxonomyTreeResult
}
