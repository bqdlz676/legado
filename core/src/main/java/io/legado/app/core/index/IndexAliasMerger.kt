package io.legado.app.core.index

import io.legado.app.core.index.IndexAliasState.AliasConflict
import io.legado.app.core.index.IndexAliasState.AliasEntry
import io.legado.app.core.index.IndexAliasState.AliasMergeEvent
import io.legado.app.core.index.IndexAliasState.AliasMergeResult
import io.legado.app.core.index.IndexAliasState.AliasMergedEntry
import io.legado.app.core.index.IndexAliasState.RejectReason

/**
 * 名物索引别名归并与排序纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定一批 [AliasEntry]，别名归一挂主、自并拒绝、双主冲突并列、别名链
 * 环路拒绝、超条目上限截断、三键稳定排序都是封闭规则判定；本件不做分词、不读时钟、
 * 不读写存储、不起线程，不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。持久化与渲染归后置接线层。
 *
 * 〔归并顺序，固定不变〕
 * 1. 归一分组：主名归一后按键分组；归一主名为空的条落 [AliasMergeResult.Rejected] 留痕。
 * 2. 自并闸：别名归一后与自身主名相同 → 该条自并拒绝，不把主名挂成自己的别名。
 * 3. 双主冲突：同一归一别名指向两个及以上主条目 → 进冲突清单并列，不静默择一；
 *    涉冲突别名从各主条别名表剥离，不挂到任一主条名下。
 * 4. 环路闸：主条目经别名互指成环（A→B→C→A）→ 拒绝并给出环路径，环上条目剔除。
 * 5. 排序：出现次数降序 → 章节首现序升序 → 主名字典序升序；同键保持首现序（稳定）。
 * 6. 上限截断：排序后超 [IndexAliasState.MAX_ENTRIES]，尾部截断并在 `dropped` 留痕。
 *
 * 〔纯函数约束〕不就地改动入参表与入参条目；同输入两次调用结论逐字段一致（幂等）；
 * 不抛运行时异常，非法输入一律落封闭 [AliasMergeResult] 分支。
 */
object IndexAliasMerger {

    /** 全角 ASCII 起点 U+FF01；与同包 WB15 `IndexDeduper` 全半角口径同向。 */
    private const val FULLWIDTH_FIRST: Int = 0xFF01

    /** 全角 ASCII 终点 U+FF5E（不含全角空格 U+3000）。 */
    private const val FULLWIDTH_LAST: Int = 0xFF5E

    /** 全角 → 半角偏移量：U+FF01 − U+0021。 */
    private const val FULLWIDTH_OFFSET: Int = 0xFEE0

    /** 全角空格码位 U+3000；归一半角空格后再按连续空白压缩。 */
    private const val FULLWIDTH_SPACE: Int = 0x3000

    /** 连续空白压缩口径：词面内部空格压成一个，首尾裁掉。 */
    private val WHITESPACE_RUN = Regex("\\s+")

    /**
     * 批量归并：一批原始条目经归一、分组、冲突 / 环路 / 上限闸后，返回封闭五态之一。
     *
     * 纯函数：不读时钟、不抛异常、不改入参；产出条目均为不可变快照，由接线层决定如何落表。
     */
    /** 单条便捷入口：等价于把单条包成一条清单再归并。 */
    fun merge(input: AliasEntry): AliasMergeResult = merge(listOf(input))

    fun merge(input: List<AliasEntry>): AliasMergeResult {
        val events = mutableListOf<AliasMergeEvent>()

        // 空输入：归并空表，主条目数 / 别名数均为零；整批拒绝只针对有输入但全部落闸的情形。
        if (input.isEmpty()) {
            return AliasMergeResult.Merged(
                entries = emptyList(),
                mainCount = 0,
                mergedAliasCount = 0,
                events = events.toList(),
            )
        }

        // 闸一：归一分组；空主名条目留事件并剔出归并表。
        val grouped = LinkedHashMap<String, MutableList<AliasEntry>>()
        val emptyMainNames = mutableListOf<String>()
        for (raw in input) {
            val key = normalize(raw.mainName)
            if (key.isEmpty()) {
                emptyMainNames += raw.mainName
                events += AliasMergeEvent.MainEmpty(raw.mainName)
                continue
            }
            grouped.getOrPut(key) { mutableListOf() } += raw
        }

        // 闸二：同主名合并 + 自并拒绝；别名保序去重，次数累加、首现序取最小。
        val entries = mutableListOf<AliasMergedEntry>()
        val selfRejectedMainNames = mutableListOf<String>()
        for ((key, raws) in grouped) {
            val displayName = raws.firstNotNullOfOrNull { it.mainName.trim().ifEmpty { null } } ?: key
            val occurrence = raws.sumOf { it.occurrence.coerceAtLeast(0) }
            val firstOrder = raws.minOf { it.firstChapterOrder.coerceAtLeast(0) }
            val aliasSet = LinkedHashSet<String>()
            raws.forEach { r ->
                r.aliases.forEach { a ->
                    val na = normalize(a)
                    if (na.isNotEmpty()) aliasSet += na
                }
            }
            val selfAlias = aliasSet.firstOrNull { it == key }
            if (selfAlias != null) {
                selfRejectedMainNames += displayName
                events += AliasMergeEvent.SelfAliasRejected(displayName, selfAlias)
                continue
            }
            entries += AliasMergedEntry(
                mainName = displayName,
                mainKey = key,
                aliases = aliasSet.toList(),
                occurrence = occurrence,
                firstChapterOrder = firstOrder,
            )
        }

        // 无任何可保留条目：整体拒绝，原因按占多数的失败面落码。
        if (entries.isEmpty()) {
            val reason = if (emptyMainNames.isNotEmpty()) RejectReason.EMPTY_MAIN else RejectReason.SELF_ALIAS
            val message = when (reason) {
                RejectReason.EMPTY_MAIN -> "主名归一后为空，无条目可入表"
                RejectReason.SELF_ALIAS -> "条目别名与自身主名相同（自并），无条目可入表"
            }
            return AliasMergeResult.Rejected(
                reason = reason,
                message = message,
                rawMainNames = emptyMainNames + selfRejectedMainNames,
                events = events.toList(),
            )
        }

        // 闸三：双主冲突——同一别名指向多个主条目；冲突别名剥离，不静默挂主。
        val aliasToMains = LinkedHashMap<String, MutableList<String>>()
        entries.forEach { e ->
            e.aliases.forEach { alias ->
                aliasToMains.getOrPut(alias) { mutableListOf() } += e.mainKey
            }
        }
        val conflicts = mutableListOf<AliasConflict>()
        val contestedAliases = mutableSetOf<String>()
        aliasToMains.forEach { (alias, keys) ->
            val distinct = keys.distinct()
            if (distinct.size >= 2) {
                contestedAliases += alias
                conflicts += AliasConflict(alias = alias, mainKeys = distinct)
                events += AliasMergeEvent.ConflictDetected(alias, distinct)
            }
        }
        val cleaned = entries.map { e ->
            if (e.aliases.any { it in contestedAliases }) {
                e.copy(aliases = e.aliases.filterNot { it in contestedAliases })
            } else {
                e
            }
        }

        // 闸四：环路检测——主名经别名互指成环；环路径显式列出，环上条目剔除。
        val mainKeys = cleaned.map { it.mainKey }.toSet()
        val edges = cleaned.associate { e -> e.mainKey to e.aliases.filter { it in mainKeys } }
        val cycle = findCycle(edges)
        if (cycle != null) {
            events += AliasMergeEvent.CycleFound(cycle)
            val cycleSet = cycle.toSet()
            val survivors = cleaned.filterNot { it.mainKey in cycleSet }
            return AliasMergeResult.CycleRejected(
                cycle = cycle,
                entries = sortEntries(survivors),
                events = events.toList(),
            )
        }

        // 闸五：三键稳定排序。
        val sorted = sortEntries(cleaned)

        // 闸六：上限截断；排序后尾部丢弃，丢弃主键逐条留事件。
        val cap = IndexAliasState.MAX_ENTRIES
        if (sorted.size > cap) {
            val kept = sorted.take(cap)
            val dropped = sorted.drop(cap)
            dropped.forEach { events += AliasMergeEvent.DroppedByCap(it.mainKey) }
            return AliasMergeResult.Capped(
                entries = kept,
                mainCount = kept.size,
                mergedAliasCount = kept.sumOf { it.aliases.size },
                dropped = dropped.size,
                events = events.toList(),
            )
        }

        if (conflicts.isNotEmpty()) {
            return AliasMergeResult.Conflict(
                conflicts = conflicts,
                entries = sorted,
                events = events.toList(),
            )
        }
        return AliasMergeResult.Merged(
            entries = sorted,
            mainCount = sorted.size,
            mergedAliasCount = sorted.sumOf { it.aliases.size },
            events = events.toList(),
        )
    }

    /**
     * 词面归一：全角 ASCII / 全角空格归半角，ASCII 字母按 Unicode 简单小写折叠，
     * 连续空白压成一个并首尾裁掉；CJK 字符保留原样。归一结果是主名与别名的比较键。
     *
     * 确定性：不走区域性大小写规则；同串两次归一逐字符一致。
     */
    fun normalize(raw: String): String {
        val folded = buildString {
            raw.forEach { c ->
                val code = c.code
                when {
                    code == FULLWIDTH_SPACE -> append(' ')
                    code in FULLWIDTH_FIRST..FULLWIDTH_LAST ->
                        append((code - FULLWIDTH_OFFSET).toChar().lowercaseChar())
                    c.isWhitespace() -> append(' ')
                    else -> append(c.lowercaseChar())
                }
            }
        }
        return WHITESPACE_RUN.replace(folded.trim(), " ")
    }

    /**
     * 三键稳定排序：出现次数降序 → 章节首现序升序 → 主名字典序升序；
     * 三键全等时保留入参首现序（`LinkedHashMap` 保序，比较器不引入额外乱序）。
     */
    private fun sortEntries(entries: List<AliasMergedEntry>): List<AliasMergedEntry> {
        val comparator = compareByDescending<AliasMergedEntry> { it.occurrence }
            .thenBy { it.firstChapterOrder }
            .thenBy { it.mainName }
        return entries.sortedWith(comparator)
    }

    /**
     * 有向图环路检测：边为主名 → 指向另一主名的别名；检出环时返回首尾相接的环路径，
     * 无环返回 `null`。DFS 三色标记（0 未访 / 1 在栈 / 2 已访），回边落到当前栈即成环。
     */
    private fun findCycle(edges: Map<String, List<String>>): List<String>? {
        val state = mutableMapOf<String, Int>()
        val stack = mutableListOf<String>()

        fun dfs(node: String): List<String>? {
            state[node] = 1
            stack += node
            for (next in edges[node].orEmpty()) {
                when (state[next]) {
                    null -> dfs(next)?.let { return it }
                    1 -> {
                        val idx = stack.indexOf(next)
                        return stack.subList(idx, stack.size) + next
                    }
                }
            }
            stack -= node
            state[node] = 2
            return null
        }

        for (node in edges.keys) {
            if (state[node] == null) dfs(node)?.let { return it }
        }
        return null
    }
}
