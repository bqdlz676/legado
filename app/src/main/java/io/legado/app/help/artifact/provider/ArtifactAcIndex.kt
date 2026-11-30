package io.legado.app.help.artifact.provider

import io.legado.app.help.artifact.entry.ArtifactEntry

/**
 * D16 名物库 Aho–Corasick 多模式串索引（契约 `docs/落文-模块契约索引.md:210`：
 * 「AC 自动机 O(N+M) 扫全文，索引按类懒载」）。
 *
 * 为什么独立成索引类：旧实现按注册 id 取条目后逐条线性 `filter`（`name == clean || clean in aliases`），
 * 词表变大后每次查询都全表扫；本类把主名 + 别名建成一棵 Trie 并补失败链，一次扫描收集全部命中。
 *
 * 纯 JVM：不 import Android / Compose 类型，普通 JVM 单测可直接实例化断言。
 *
 * 内存量级（估算式）：节点数 ≤ 1 + Σ|pattern|；转移边数 ≤ Σ|pattern|；输出引用数 ≤
 * Σ(1 + 别名数)。转移表按节点用 [HashMap]<Char, Int> 稀疏存储，不按 Unicode 全码位开紧凑数组；
 * 字符按 [Char]（UTF-16 码元）逐字转移。
 *
 * 匹配语义：
 *  - [exactMatches]：整串相等匹配，口径与旧线性 filter 一致（主名相等，或某别名与整串相等）；
 *    供 [RegistryEntityProvider.query] 内部检索替换线性 filter。返回条目保持种子序，同一条目不重复。
 *  - [occurrences]：标准 AC 全文扫描，报告全部出现位置（含失败链上的后缀命中）；
 *    同一结束位置多个命中时，深节点（更长模式）在前，等长并列保持种子序先到先得。
 *  - [scanLongest]：在 [occurrences] 之上做贪心最长匹配、非重叠抽取：同一落点取最长模式，
 *    命中一段后从该段末尾继续。供后续书详情页「本书名物索引」全文扫描（F-06）使用，本片不接 UI。
 *
 * 边界定义（均不抛异常）：空词表 → 仅根节点，扫描 / 精确匹配均空列表；单字模式正常建链；
 * 模式互为前缀时终端沿 Trie 链分层挂接；模式重叠时两条命中各自报告、互不吞掉；
 * 非中文（ASCII 等）文本按同一字符转移；BMP 外代理对字符不做特殊拆合（条目名为中文 BMP 字符，不触发）。
 *
 * @param entries 已加载完成的条目列表；索引在构造时一次性构建，不在查询期补挂模式。
 */
class ArtifactAcIndex(entries: List<ArtifactEntry>) {

    /** 一次命中记录：命中条目、命中片段、起止下标（end 为 exclusive）。 */
    data class AcHit(
        val entry: ArtifactEntry,
        val pattern: String,
        val start: Int,
        val end: Int,
    )

    /** Trie 节点：稀疏转移表 + 失败链 + 终端输出（条目下标列表，种子序）。 */
    private class Node {
        val children = HashMap<Char, Int>()
        var fail: Int = 0
        var depth: Int = 0
        val outputs = ArrayList<Int>()
    }

    private val nodes = ArrayList<Node>()
    private val sourceEntries: List<ArtifactEntry> = entries.toList()

    /** 入库模式条数（主名 + 非空别名；空白模式不入库）。 */
    var patternCount: Int = 0
        private set

    /** 入库模式总字数（Σ|pattern|），供内存量级上界估算。 */
    var totalPatternChars: Int = 0
        private set

    /** 节点总数（含根节点）。 */
    val nodeCount: Int get() = nodes.size

    /** 转移边总数（各节点 children 之和）。 */
    val transitionCount: Int get() = nodes.sumOf { it.children.size }

    init {
        nodes.add(Node())
        sourceEntries.forEachIndexed { index, entry ->
            insert(entry.name, index)
            entry.aliases.forEach { alias -> insert(alias, index) }
        }
        buildFailureLinks()
    }

    /** 插入一条模式；空白模式跳过；同一终端节点同一条目只挂一次输出。 */
    private fun insert(pattern: String, entryIndex: Int) {
        if (pattern.isBlank()) return
        var cur = 0
        for (ch in pattern) {
            val next = nodes[cur].children[ch]
            if (next == null) {
                nodes.add(Node().apply { depth = nodes[cur].depth + 1 })
                val added = nodes.size - 1
                nodes[cur].children[ch] = added
                cur = added
            } else {
                cur = next
            }
        }
        if (entryIndex !in nodes[cur].outputs) {
            nodes[cur].outputs.add(entryIndex)
        }
        patternCount += 1
        totalPatternChars += pattern.length
    }

    /** 广度优先补失败链：失败指针指向「最长真后缀所落节点」；根的子节点失败链回根。 */
    private fun buildFailureLinks() {
        val queue = ArrayList<Int>()
        var head = 0
        nodes[0].children.values.forEach { child ->
            nodes[child].fail = 0
            queue.add(child)
        }
        while (head < queue.size) {
            val u = queue[head++]
            nodes[u].children.forEach { (ch, v) ->
                var f = nodes[u].fail
                while (f != 0 && !nodes[f].children.containsKey(ch)) {
                    f = nodes[f].fail
                }
                nodes[v].fail = nodes[f].children[ch]?.takeIf { it != v } ?: 0
                queue.add(v)
            }
        }
    }

    /** 沿失败链回退找字符转移；回退到根仍无转移则回根节点。 */
    private fun go(from: Int, ch: Char): Int {
        var u = from
        while (u != 0 && !nodes[u].children.containsKey(ch)) {
            u = nodes[u].fail
        }
        return nodes[u].children[ch] ?: 0
    }

    /**
     * 整串相等匹配：从根沿文本走完整条路径，终端输出即与整串相等的模式；
     * 失败链上的后缀模式短于文本，不算整串相等，不纳入结果。
     *
     * @return 命中条目，保持种子序；同一条目即便主名与别名都等于文本也只出现一次。
     */
    fun exactMatches(text: String): List<ArtifactEntry> {
        if (text.isEmpty()) return emptyList()
        var cur = 0
        for (ch in text) {
            cur = nodes[cur].children[ch] ?: return emptyList()
        }
        val seen = HashSet<Int>()
        val out = ArrayList<ArtifactEntry>()
        for (index in nodes[cur].outputs) {
            if (seen.add(index)) out.add(sourceEntries[index])
        }
        return out
    }

    /**
     * 标准 AC 全文扫描：报告全部出现位置。同一结束位置多条命中时，沿失败链从深到浅收集，
     * 即长模式在前；同一节点多输出保持种子序。
     */
    fun occurrences(text: String): List<AcHit> {
        val hits = ArrayList<AcHit>()
        var cur = 0
        text.forEachIndexed { endExclusive, ch ->
            cur = go(cur, ch)
            var v = cur
            while (v != 0) {
                for (entryIndex in nodes[v].outputs) {
                    val depth = nodes[v].depth
                    val start = endExclusive - depth + 1
                    hits.add(
                        AcHit(
                            entry = sourceEntries[entryIndex],
                            pattern = text.substring(start, endExclusive + 1),
                            start = start,
                            end = endExclusive + 1,
                        ),
                    )
                }
                v = nodes[v].fail
            }
        }
        return hits
    }

    /**
     * 贪心最长匹配、非重叠抽取：从左到右扫描，同一开始位置取最长命中；命中后从该段末尾继续，
     * 不与后续命中重叠。无命中时下移一个字符。
     */
    fun scanLongest(text: String): List<AcHit> {
        val all = occurrences(text)
        if (all.isEmpty()) return emptyList()
        val hits = ArrayList<AcHit>()
        var cursor = 0
        val byStart = all.groupBy { it.start }
        for (start in byStart.keys.sorted()) {
            if (start < cursor) continue
            // 同一开始位置：按模式长度降序取最长；等长并列稳定排序保持种子序先到先得。
            val chosen = byStart[start]!!
                .sortedWith(compareByDescending<AcHit> { it.end - it.start })
                .first()
            hits.add(chosen)
            cursor = chosen.end
        }
        return hits
    }
}
