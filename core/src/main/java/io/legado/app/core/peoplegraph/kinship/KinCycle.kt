package io.legado.app.core.peoplegraph.kinship

/**
 * 亲属环路记录（不可变回执；只登记，不抛异常）。
 *
 * @param memberIds 闭环人物路径，首尾为同一人物（如 [甲, 乙, 甲]）。
 * @param edgeIds 闭环经过的边标识，与路径逐条对应。
 * @param depth 环长（闭环边数）；自环为 1。
 * @param nowMs 调用方带入的判定时刻（毫秒）；本包不读系统钟。
 */
data class KinCycleRecord(
    val memberIds: List<String>,
    val edgeIds: List<String>,
    val depth: Int,
    val nowMs: Long,
)

/**
 * 亲属有向图环路检测（三色 DFS 纯计算）。
 *
 * 口径：检测到环只登记进回执，不抛异常、不打断归约——自环／互环属于数据噪声，
 * 图谱用于展示，留痕交上层决定是否提示；抛异常会把整图拖垮，故禁止。
 */
object KinCycleDetector {

    /** 不可见分隔符：环去重键内部用，避免人物标识内普通字符造成伪撞键。 */
    private const val KEY_SEP: String = "\u001F"

    /**
     * 沿有向边排查全部闭环。
     *
     * 边界口径：
     * - 空边表 → 空回执；空白起终点的边不参与建图；
     * - 每个闭环只登记一次（按旋转后最小字典序去重）；
     * - 邻接表按终点标识、边标识排序，同入参两次检测结论顺序一致；
     * - [nowMs] 由调用方带入，记录进每条回执。
     */
    fun detect(edges: List<KinEdge>, nowMs: Long): List<KinCycleRecord> {
        if (edges.isEmpty()) return emptyList()

        // 建邻接表：起点 -> 终点与边标识；空白端点边丢弃，不参与环检。
        val adj = LinkedHashMap<String, MutableList<Pair<String, String>>>()
        val vertices = sortedSetOf<String>()
        edges.forEach { edge ->
            val from = edge.fromId.trim()
            val to = edge.toId.trim()
            if (from.isEmpty() || to.isEmpty()) return@forEach
            adj.getOrPut(from) { mutableListOf() }.add(to to edge.edgeId.trim())
            vertices.add(from)
            vertices.add(to)
        }

        // 深度闸：环长不可能超过不同人物数；上限取顶点数 +1，超限即截断下钻，
        // 防异常入参把递归栈压穿或拖成不收敛的死循环。
        val maxDepth = vertices.size + 1
        val color = HashMap<String, Int>() // 0 未访问 / 1 在栈 / 2 已完成
        val stack = mutableListOf<String>()
        val edgeStack = mutableListOf<String>()
        val records = mutableListOf<KinCycleRecord>()
        val seenCycles = mutableSetOf<String>()

        fun dfs(u: String) {
            if (color[u] == 1) return // 栈上重复点交给回边分支处理，不二次下钻。
            if (stack.size >= maxDepth) return // 深度闸触发：停止继续下钻。
            color[u] = 1
            stack.add(u)
            edgeStack.add("") // 栈底入边占位；与 stack 逐位对齐。

            adj[u]?.sortedBy { it.first }?.forEach { (v, edgeId) ->
                when (color[v] ?: 0) {
                    1 -> {
                        // 回边指向栈上点：抽出闭环路径；只登记不抛。
                        val start = stack.indexOf(v)
                        if (start >= 0) {
                            val path = stack.subList(start, stack.size) + v
                            val cycleEdges = edgeStack.subList(start + 1, edgeStack.size) + edgeId
                            val key = canonicalKey(path)
                            if (seenCycles.add(key)) {
                                records.add(
                                    KinCycleRecord(
                                        memberIds = path,
                                        edgeIds = cycleEdges,
                                        depth = path.size - 1,
                                        nowMs = nowMs,
                                    ),
                                )
                            }
                        }
                    }
                    0 -> dfs(v)
                    // 2 已完成：其子图已搜尽，跳过。
                }
            }

            color[u] = 2
            stack.removeAt(stack.size - 1)
            edgeStack.removeAt(edgeStack.size - 1)
        }

        vertices.sorted().forEach { start ->
            if (color[start] == null) dfs(start)
        }
        return records.toList()
    }

    /** 环去重键：路径旋转到最小字典序首位后拼接；同一有向环的不同入口视为一条。 */
    private fun canonicalKey(path: List<String>): String {
        val size = path.size
        var best = path.joinToString(KEY_SEP)
        for (shift in 1 until size) {
            val rotated = path.drop(shift) + path.take(shift)
            val candidate = rotated.joinToString(KEY_SEP)
            if (candidate < best) best = candidate
        }
        return best
    }
}
