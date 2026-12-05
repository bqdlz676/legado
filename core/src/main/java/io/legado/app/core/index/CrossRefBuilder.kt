package io.legado.app.core.index

import io.legado.app.core.index.CrossRefState.Backlink
import io.legado.app.core.index.CrossRefState.BacklinkOccurrence
import io.legado.app.core.index.CrossRefState.CrossRef
import io.legado.app.core.index.CrossRefState.CrossRefEvent
import io.legado.app.core.index.CrossRefState.CrossRefResult
import io.legado.app.core.index.CrossRefState.CyclePath
import io.legado.app.core.index.CrossRefState.DanglingRef
import io.legado.app.core.index.CrossRefState.RejectReason

/**
 * 条目交叉引用与反向链接纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定已知条目表与一批 [CrossRef]，归一匹配目标、悬空留痕、环路径标注、
 * 反向链接按目标聚合、边上限截断、空源 / 空目标拒绝都是封闭规则判定；本件不做分词、
 * 不读时钟、不读写存储、不起线程，不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。持久化与渲染归后置接线层。
 *
 * 〔构建顺序，固定不变〕
 * 1. 归一匹配：源名 / 目标名归一后比对；源空或目标空 → 拒绝并留事件，不入图。
 * 2. 悬空闸：目标归一后在已知条目表查无匹配 → 进悬空清单，边记录不静默丢弃。
 * 3. 稳定排序：保留边按章节下标升序 → 源名字典序升序 → 目标名字典序升序；同键保首现序。
 * 4. 上限截断：保留解析边超 [CrossRefState.MAX_EDGES]，尾部截断并在 `dropped` 留痕。
 * 5. 环引用闸：解析边构成的有向图上做三色 DFS，回边落成首尾相接环路径；环上边保留不剔除。
 * 6. 反向链接：按目标归一聚合出处，出处按章节升序 → 源名升序，精确重复去重。
 * 7. 孤立计数：已知条目中既无出边也无入边者计入孤立条目数。
 *
 * 〔纯函数约束〕不就地改动入参表与入参条目；同输入两次调用结论逐字段一致（幂等）；
 * 不抛运行时异常，非法输入一律落封闭 [CrossRefResult] 分支；输出顺序只依赖确定性比较键，
 * 禁依赖哈希遍历序。
 */
object CrossRefBuilder {

    /** 连续空白压缩口径：词面内部空白压成一个，首尾裁掉。 */
    private val WHITESPACE_RUN = Regex("\\s+")

    /**
     * 词面归一：首尾裁空白、压连续空白、ASCII / Unicode 简单小写折叠；CJK 字符保留原样。
     * 归一结果是源名与目标名的比较键；确定性不走区域性大小写规则，同串两次归一逐字符一致。
     */
    fun normalize(raw: String): String {
        val folded = raw.trim().lowercase()
        return WHITESPACE_RUN.replace(folded, " ")
    }

    /**
     * 批量构建：已知条目表 + 一批引用经归一、悬空 / 环 / 上限闸后，返回封闭六态之一。
     *
     * 纯函数：不读时钟、不抛异常、不改入参；产出均为不可变快照，由接线层决定如何落表。
     *
     * @param knownEntries 索引中已存在的条目名原文表；悬空判定与孤立计数都基于本表。
     * @param references 待建图的原始引用表（源条目、目标条目、出现章节下标）。
     */
    fun build(knownEntries: List<String>, references: List<CrossRef>): CrossRefResult {
        val events = mutableListOf<CrossRefEvent>()
        val rejected = mutableListOf<CrossRef>()

        // 已知条目归一键 → 展示名（同键首登原文 trim 形），保序去重。
        val known = LinkedHashMap<String, String>()
        knownEntries.forEach { raw ->
            val key = normalize(raw)
            if (key.isNotEmpty()) known.putIfAbsent(key, raw.trim().ifEmpty { key })
        }

        val resolved = mutableListOf<CrossRef>()
        val dangling = mutableListOf<DanglingRef>()

        for (ref in references) {
            val sourceKey = normalize(ref.source)
            val targetKey = normalize(ref.target)
            if (sourceKey.isEmpty()) {
                rejected += ref
                events += CrossRefEvent.SourceEmpty(ref.source, ref.target, ref.chapterIndex)
                continue
            }
            if (targetKey.isEmpty()) {
                rejected += ref
                events += CrossRefEvent.TargetEmpty(ref.source, ref.target, ref.chapterIndex)
                continue
            }
            val targetDisplay = known[targetKey]
            val sourceDisplay = ref.source.trim().ifEmpty { sourceKey }
            if (targetDisplay == null) {
                dangling += DanglingRef(sourceDisplay, ref.target.trim().ifEmpty { targetKey }, ref.chapterIndex)
                events += CrossRefEvent.DanglingDetected(sourceDisplay, ref.target, ref.chapterIndex)
            } else {
                resolved += CrossRef(sourceDisplay, targetDisplay, ref.chapterIndex)
            }
        }

        // 全部引用均被拒绝：整体拒绝，原因按最先失败面落码。
        if (references.isNotEmpty() && rejected.size == references.size) {
            val reason = if (rejected.any { normalize(it.source).isEmpty() }) {
                RejectReason.EMPTY_SOURCE
            } else {
                RejectReason.EMPTY_TARGET
            }
            val message = when (reason) {
                RejectReason.EMPTY_SOURCE -> "源条目名归一后为空，无引用边可建图"
                RejectReason.EMPTY_TARGET -> "目标条目名归一后为空，无引用边可建图"
            }
            return CrossRefResult.Rejected(
                reason = reason,
                message = message,
                rejectedRefs = rejected.toList(),
                events = events.toList(),
            )
        }

        // 无可建边（空入参或全部落空）：无引用态。
        if (resolved.isEmpty() && dangling.isEmpty()) {
            return CrossRefResult.NoReferences(events = events.toList())
        }

        // 稳定排序：章节升序 → 源名升序 → 目标名升序；Linked 保序兜底。
        val sortedResolved = sortEdges(resolved)
        val sortedDangling = sortDangling(dangling)

        // 上限截断：解析边超顶，尾部丢弃并逐条计数留痕。
        val cap = CrossRefState.MAX_EDGES
        if (sortedResolved.size > cap) {
            val kept = sortedResolved.take(cap)
            val dropped = sortedResolved.size - cap
            events += CrossRefEvent.DroppedByCap(dropped)
            return CrossRefResult.Capped(
                edges = kept,
                edgeCount = kept.size,
                dropped = dropped,
                orphanCount = countOrphans(known.keys.toList(), kept, sortedDangling),
                backlinks = buildBacklinks(kept),
                events = events.toList(),
            )
        }

        // 环引用检测：解析边有向图三色 DFS；环上边保留，不剔除。
        val displayByKey = buildDisplayMap(known, sortedResolved)
        val cycles = findCycles(resolvedGraph(sortedResolved), displayByKey)
        cycles.forEach { events += CrossRefEvent.CycleFound(it) }

        val orphanCount = countOrphans(known.keys.toList(), sortedResolved, sortedDangling)
        val backlinks = buildBacklinks(sortedResolved)

        if (cycles.isNotEmpty()) {
            return CrossRefResult.Cyclic(
                edges = sortedResolved,
                cycles = cycles.map { CyclePath(it) },
                dangling = sortedDangling,
                orphanCount = orphanCount,
                backlinks = backlinks,
                events = events.toList(),
            )
        }
        if (sortedDangling.isNotEmpty()) {
            return CrossRefResult.Dangling(
                edges = sortedResolved,
                dangling = sortedDangling,
                orphanCount = orphanCount,
                backlinks = backlinks,
                events = events.toList(),
            )
        }
        return CrossRefResult.Built(
            edges = sortedResolved,
            edgeCount = sortedResolved.size,
            orphanCount = orphanCount,
            backlinks = backlinks,
            events = events.toList(),
        )
    }

    /** 解析边排序：章节下标升序 → 源名字典序升序 → 目标名字典序升序。 */
    private fun sortEdges(edges: List<CrossRef>): List<CrossRef> {
        val comparator = compareBy<CrossRef> { it.chapterIndex }
            .thenBy { it.source }
            .thenBy { it.target }
        return edges.sortedWith(comparator)
    }

    /** 悬空清单排序：章节下标升序 → 源名升序 → 目标名升序，与边排序同键。 */
    private fun sortDangling(refs: List<DanglingRef>): List<DanglingRef> {
        val comparator = compareBy<DanglingRef> { it.chapterIndex }
            .thenBy { it.source }
            .thenBy { it.target }
        return refs.sortedWith(comparator)
    }

    /**
     * 解析边有向图：归一键 → 指向的归一键去重清单；环判定只走已知条目间的解析边。
     */
    private fun resolvedGraph(edges: List<CrossRef>): Map<String, List<String>> {
        val graph = LinkedHashMap<String, MutableList<String>>()
        edges.forEach { e ->
            val src = normalize(e.source)
            val tgt = normalize(e.target)
            graph.getOrPut(src) { mutableListOf() }.add(tgt)
        }
        return graph.mapValues { (_, targets) -> targets.distinct() }
    }

    /** 归一键 → 展示名回查表：已知条目原文 + 解析边源 / 目标原文同键首登形，查不到回落归一键。 */
    private fun buildDisplayMap(
        known: Map<String, String>,
        edges: List<CrossRef>,
    ): Map<String, String> {
        val display = LinkedHashMap<String, String>()
        known.forEach { (key, value) -> display.putIfAbsent(key, value) }
        edges.forEach { edge ->
            display.putIfAbsent(normalize(edge.source), edge.source.trim().ifEmpty { normalize(edge.source) })
            display.putIfAbsent(normalize(edge.target), edge.target.trim().ifEmpty { normalize(edge.target) })
        }
        return display
    }

    /**
     * 环引用检测：三色标记 DFS（0 未访 / 1 在栈 / 2 已访），回边落到当前栈即成环；
     * 自引（A→A）落 [A, A]。环路径按节点旋转归一去重，保证同环不因起点不同重复登记；
     * 对外路径回填展示名，与边 / 回链条目口径一致。
     * 无环返回空表。
     */
    private fun findCycles(
        graph: Map<String, List<String>>,
        displayByKey: Map<String, String>,
    ): List<List<String>> {
        val color = mutableMapOf<String, Int>()
        val stack = mutableListOf<String>()
        val cycles = mutableListOf<List<String>>()
        val seen = mutableSetOf<String>()

        fun canonicalKey(cycle: List<String>): String {
            val body = cycle.dropLast(1)
            val rotations = body.indices.map { i -> body.drop(i) + body.take(i) }
            return rotations.minBy { it.joinToString("|") }.joinToString("|")
        }

        fun dfs(node: String) {
            color[node] = 1
            stack += node
            for (next in graph[node].orEmpty()) {
                when (color[next]) {
                    null -> dfs(next)
                    1 -> {
                        val idx = stack.indexOf(next)
                        val path = stack.subList(idx, stack.size) + next
                        if (seen.add(canonicalKey(path))) {
                            cycles += path.map { displayByKey[it] ?: it }
                        }
                    }
                }
            }
            stack -= node
            color[node] = 2
        }

        for (node in graph.keys) {
            if (color[node] == null) dfs(node)
        }
        return cycles
    }

    /**
     * 反向链接聚合：按目标归一键分组，出处按章节升序 → 源名升序，精确重复出处去重；
     * 聚合后按目标名字典序升序，输出顺序不依赖哈希遍历序。
     */
    private fun buildBacklinks(edges: List<CrossRef>): List<Backlink> {
        val byTarget = LinkedHashMap<String, MutableList<BacklinkOccurrence>>()
        edges.forEach { e ->
            val key = normalize(e.target)
            val occ = BacklinkOccurrence(e.source, e.chapterIndex)
            val list = byTarget.getOrPut(key) { mutableListOf() }
            if (occ !in list) list += occ
        }
        return byTarget.map { (key, occs) ->
            val sorted = occs.sortedWith(
                compareBy<BacklinkOccurrence> { it.chapterIndex }.thenBy { it.source },
            )
            Backlink(target = knownTargetDisplay(edges, key) ?: key, occurrences = sorted)
        }.sortedBy { it.target }
    }

    /** 回查目标展示名：取解析边中该归一键首次出现的目标原文；查不到回落归一键。 */
    private fun knownTargetDisplay(edges: List<CrossRef>, targetKey: String): String? =
        edges.firstOrNull { normalize(it.target) == targetKey }?.target

    /**
     * 孤立条目计数：已知条目中既不作为源出边、也不作为解析边目标入边者计为孤立；
     * 悬空目标不算已知条目入边（查无匹配，不参与本图连通性）。
     */
    private fun countOrphans(
        knownKeys: List<String>,
        edges: List<CrossRef>,
        dangling: List<DanglingRef>,
    ): Int {
        val referenced = mutableSetOf<String>()
        edges.forEach {
            referenced += normalize(it.source)
            referenced += normalize(it.target)
        }
        dangling.forEach { referenced += normalize(it.source) }
        return knownKeys.count { it !in referenced }
    }
}
