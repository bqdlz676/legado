package io.legado.app.core.tagboard.tree

/**
 * 标签树归并纯 JVM 内核：同义标签按别名表收敛，父子路径去重，层级截断到深度上限，
 * 别名成环整版拒绝并留痕；不编造层级、不落库。
 *
 * 〔归并口径〕
 * 1. 词面归一：`null` 按空串；全角空白折半角，连续空白压成单个空格，首尾裁掉；
 *    归一后为空的条目剔入留痕、不占位；
 * 2. 别名收敛：别名表键值先过同一归一；沿别名链走到不在表中的名字即正式名；
 *    别名表存在闭合环时前置闸拦下，整版出 [TreeOutcome.Cyclic]；
 * 3. 层级拆分：正式名按 `/` 切段，段内空白裁掉、空段丢弃；同一路径内重复段只留首见，
 *    避免自指环与重复层级；
 * 4. 深度上限：级数超过 [MAX_DEPTH] 的路径截断取前 [MAX_DEPTH] 层并入树，原路径记入
 *    [DeepPath] 留痕；
 * 5. 出树次序：顶层标签与各层子节点均按首见序去重保序，确定性排序，不引入随机 / 哈希次序。
 *
 * 〔边界〕空序列、全空白、全斜杠无段、别名成环均有显式分支，不留空白态与崩溃路径。
 * 纯函数、不可变：同一输入两次调用结论逐字段一致；不联网、不读时钟、不就地修改入参。
 */
object TagTreeMerger {

    /** 层级保留级数上限；超过即截断取前几层并留痕。集中一处，调口径只改这里。 */
    const val MAX_DEPTH: Int = 3

    /**
     * 默认别名表：别名叫法 → 正式标签名。
     * 为什么集中定义：别名归并口径必须一处可查可改；测试可在 [merge] 入参注入自定义表替换。
     */
    val DEFAULT_ALIASES: Map<String, String> = mapOf(
        "网文" to "小说",
        "玄幻小说" to "玄幻",
        "sf" to "科幻",
    )

    /**
     * 归并入口：原始标签路径序列 → sealed 结论。
     *
     * @param inputs 待归并条目；顺序即首见序
     * @param aliases 别名表（别名 → 正式名）；不传走 [DEFAULT_ALIASES]
     */
    fun merge(
        inputs: List<TagInput>,
        aliases: Map<String, String> = DEFAULT_ALIASES,
    ): TreeOutcome {
        val normalizedAliases = normalizeAliases(aliases)
        val cycle = detectAliasCycle(normalizedAliases)
        if (cycle != null) {
            // 成环是前置硬闸：正式名无法收敛，不继续逐条分组，环链回传留痕。
            return TreeOutcome.Cyclic(
                cycle = cycle,
                reason = "别名表存在闭合环 ${cycle.joinToString(" → ")}，正式名无法收敛，拒绝归并",
            )
        }

        if (inputs.isEmpty()) {
            return TreeOutcome.Empty("标签序列为空，无可归并标签", emptyList())
        }

        // 空白剔除：逐条折叠，归一后为空的进留痕清单，存活条目保留归一后词面。
        val blanks = mutableListOf<BlankDropped>()
        val alive = mutableListOf<TagInput>()
        for (inp in inputs) {
            val folded = foldBlank(inp.rawPath)
            if (folded.isEmpty()) {
                blanks += BlankDropped(inp.originalIndex, inp.rawPath)
            } else {
                alive += inp.copy(rawPath = folded)
            }
        }

        if (alive.isEmpty()) {
            return TreeOutcome.Empty("剔除空白后无任何存活标签", blanks.toList())
        }

        val root = MutableNode("")
        val deepPaths = mutableListOf<DeepPath>()
        var mergedAliasCount = 0
        var insertedCount = 0

        for (inp in alive) {
            val normalized = inp.rawPath ?: ""
            val canonical = resolveAlias(normalized, normalizedAliases)
            if (canonical != normalized) mergedAliasCount += 1

            val parts = canonical.split("/").map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.isEmpty()) {
                // 全斜杠 / 空段路径：折叠后非空但拆不出层级，按空白脏数据留痕。
                blanks += BlankDropped(inp.originalIndex, inp.rawPath)
                continue
            }

            val kept = if (parts.size > MAX_DEPTH) {
                deepPaths += DeepPath(inp.originalIndex, canonical, MAX_DEPTH)
                parts.take(MAX_DEPTH)
            } else {
                parts
            }

            val dedup = dedupeSegments(kept)
            insert(root, dedup)
            insertedCount += 1
        }

        if (root.children.isEmpty()) {
            return TreeOutcome.Empty("存活标签拆不出有效层级", blanks.toList())
        }

        return TreeOutcome.Built(
            root = freeze(root),
            trace = Trace(
                droppedBlanks = blanks.toList(),
                deepPaths = deepPaths.toList(),
                mergedAliasCount = mergedAliasCount,
                aliveCount = insertedCount,
            ),
        )
    }

    /** 路径内段去重：重复出现的段只保留首见；为什么去重：同段自指会构成层级环。 */
    private fun dedupeSegments(parts: List<String>): List<String> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<String>()
        for (part in parts) {
            if (seen.add(part)) out += part
        }
        return out
    }

    /** 沿可变树插入一段路径；同级同名子节点复用既有节点，子项首见序保存在 LinkedHashMap。 */
    private fun insert(root: MutableNode, parts: List<String>) {
        var cursor = root
        for (part in parts) {
            cursor = cursor.children.getOrPut(part) { MutableNode(part) }
        }
    }

    /** 可变树冻结为不可变节点；出树后上层改不动内部表。 */
    private fun freeze(node: MutableNode): TagTreeNode =
        TagTreeNode(label = node.label, children = node.children.values.map { freeze(it) })

    /** 词面折叠：`null` 按空串；全角空格折半角，连续空白压单空格，首尾裁掉。 */
    internal fun foldBlank(raw: String?): String {
        if (raw == null) return ""
        val halfWidth = raw.map { if (it == '　') ' ' else it }.joinToString("")
        return halfWidth.replace(Regex("[\\s]+"), " ").trim()
    }

    /** 别名表归一：键与值都过折叠，保证别名查表口径与标签归一一致；不改传入表。 */
    private fun normalizeAliases(aliases: Map<String, String>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((alias, canonical) in aliases) {
            val key = foldBlank(alias)
            val value = foldBlank(canonical)
            if (key.isNotEmpty()) out[key] = value
        }
        return out
    }

    /** 沿别名链收敛到正式名；已访问集合兜底防异常输入下死循环（环已被前置闸拦下）。 */
    private fun resolveAlias(name: String, aliases: Map<String, String>): String {
        var current = name
        val visited = mutableSetOf<String>()
        while (aliases.containsKey(current)) {
            if (!visited.add(current)) return current
            current = aliases.getValue(current)
        }
        return current
    }

    /** 检测别名表闭合环：从每个键沿链行走，回到当前路径上的节点即命中环。 */
    private fun detectAliasCycle(aliases: Map<String, String>): List<String>? {
        for (start in aliases.keys) {
            val path = LinkedHashMap<String, String>()
            var cursor: String? = start
            while (cursor != null) {
                if (path.containsKey(cursor)) {
                    return extractCycle(path, cursor)
                }
                val next = aliases[cursor] ?: break
                path[cursor] = next
                cursor = next
            }
        }
        return null
    }

    /** 从行走路径里截出成环节点：回到重复节点处切开，环上节点依次排列。 */
    private fun extractCycle(path: LinkedHashMap<String, String>, entry: String): List<String> {
        val cycle = mutableListOf<String>()
        var cursor: String = entry
        do {
            cycle.add(cursor)
            cursor = path.getValue(cursor)
        } while (cursor != entry)
        return cycle
    }

    /** 归并过程中的可变树节点；只在 [merge] 内部使用，不出现在结论类型里。 */
    private class MutableNode(val label: String) {
        val children = LinkedHashMap<String, MutableNode>()
    }
}
