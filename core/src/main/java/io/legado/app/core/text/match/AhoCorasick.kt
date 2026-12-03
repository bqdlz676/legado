package io.legado.app.core.text.match

/**
 * 词条多模式匹配 AC 自动机（纯 Kotlin 标准库，零平台依赖，构建后不可变）。
 *
 * 为什么归 core/text/match：词条命中（典故 / 人物 / 地名 / 名物 / 度量）不能在 UI 层
 * 用正则堆——正则逐条扫描是 O(词数 × 文本长)，万级词条必掉线；AC 自动机把全部词条
 * 压进一颗 Trie，失败链把「前缀共享」短路成单向下行，构建 O(总词长)、匹配 O(文本长 + 命中数)，
 * 不回溯整段文本。
 *
 * 〔不可变口径〕构造只在 companion 工厂内跑一遍 BFS 凝固失败链与 output 链；构造完成后
 * 对外暴露的全是只读数组与 [Sequence]，二次扫描与首次逐字段一致。本件不读文件 / 网络 /
 * 时钟，不持全局状态，不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 */
class AhoCorasick private constructor(
    private val children: Array<Map<Char, Int>>,
    private val fail: IntArray,
    private val outputTermIds: Array<IntArray>,
    private val outputLengths: Array<IntArray>,
) {

    /**
     * 一条命中：[start] 含、[end] 不含（UTF-16 code unit 下标）；[termId] 回查词典条目。
     * 不拆代理对，与 [CharSequence] 下标口径一致。
     */
    data class Hit(val start: Int, val end: Int, val termId: Int)

    /** 一条待插词条：[id] 由词典分配，[text] 为折叠后的规范词形。 */
    data class Term(val id: Int, val text: CharSequence)

    /** 自动机节点数（含根节点），供 [TermIndex.stats] 汇报。 */
    val nodeCount: Int = children.size

    /** 词条总数（同一节点挂多条 output 时逐条计数）。 */
    val termCount: Int = outputTermIds.sumOf { it.size }

    /**
     * 在 [text] 的区间 [from, to) 上扫描；越界下标钳位，空区间直接给空序列。
     * 返回懒序列：边走状态边 yield 命中，不先收集整段结果，匹配全程不回退文本指针。
     */
    fun match(text: CharSequence, from: Int = 0, to: Int = text.length): Sequence<Hit> = sequence {
        if (text.isEmpty()) return@sequence
        val lo = from.coerceIn(0, text.length)
        val hi = to.coerceIn(lo, text.length)
        if (lo >= hi) return@sequence
        var state = ROOT
        var i = lo
        while (i < hi) {
            val ch = text[i]
            state = transition(state, ch)
            val ids = outputTermIds[state]
            if (ids.isNotEmpty()) {
                val lengths = outputLengths[state]
                var k = 0
                while (k < ids.size) {
                    val len = lengths[k]
                    yield(Hit(i - len + 1, i + 1, ids[k]))
                    k++
                }
            }
            i++
        }
    }

    /** 沿失败链回退到能吃 [ch] 的状态；根上吃不掉就落回根，不回溯文本。 */
    private fun transition(state: Int, ch: Char): Int {
        var s = state
        while (s != ROOT && children[s][ch] == null) s = fail[s]
        return children[s][ch] ?: ROOT
    }

    companion object {

        const val ROOT = 0

        /**
         * 由词条集构建自动机；[terms] 顺序即 termId 顺序。重复词形会在同一节点叠加
         * 多条 output，去重职责在上层词典 [TermDictionary]，本件不静默合并 id。
         */
        fun build(terms: List<Term>): AhoCorasick {
            val builder = Builder()
            for (term in terms) builder.insert(term)
            return builder.freeze()
        }

        /** 构建期内部表：BFS 凝固失败链与 output 链后拷成只读数组，构造完成即丢弃。 */
        private class Builder {
            val children = mutableListOf<MutableMap<Char, Int>>(mutableMapOf())
            val ownIds = mutableListOf<MutableList<Int>>(mutableListOf<MutableList<Int>>(mutableListOf<Int>()))
            val ownLengths = mutableListOf<MutableList<Int>>(mutableListOf<MutableList<Int>>(mutableListOf<Int>()))

            fun insert(term: Term) {
                if (term.text.isEmpty()) return
                var state = ROOT
                for (ch in term.text) {
                    val next = children[state][ch]
                    if (next == null) {
                        val created = children.size
                        children.add(mutableMapOf())
                        ownIds.add(mutableListOf())
                        ownLengths.add(mutableListOf())
                        children[state][ch] = created
                        state = created
                    } else {
                        state = next
                    }
                }
                ownIds[state].add(term.id)
                ownLengths[state].add(term.text.length)
            }

            fun freeze(): AhoCorasick {
                val n = children.size
                val fail = IntArray(n) { ROOT }
                val queue = ArrayDeque<Int>()

                // 根的直接子节点失败链一律指根，先入队做 BFS 起点。
                for ((_, child) in children[ROOT]) {
                    fail[child] = ROOT
                    queue.addLast(child)
                }

                val mergedIds = ArrayList<MutableList<Int>>(n)
                val mergedLengths = ArrayList<MutableList<Int>>(n)
                for (i in 0 until n) {
                    mergedIds.add(ArrayList(ownIds[i]))
                    mergedLengths.add(ArrayList(ownLengths[i]))
                }

                while (queue.isNotEmpty()) {
                    val u = queue.removeFirst()
                    for ((ch, v) in children[u]) {
                        var f = fail[u]
                        while (f != ROOT && children[f][ch] == null) f = fail[f]
                        fail[v] = children[f][ch]?.takeIf { it != v } ?: ROOT
                        // output 链合并：本节点自身词条 + 失败链祖先节点的全部 output，
                        // 匹配时一次取出，不必沿失败链逐条回查。
                        val ancestorIds = mergedIds[fail[v]]
                        if (ancestorIds.isNotEmpty()) {
                            mergedIds[v].addAll(ancestorIds)
                            mergedLengths[v].addAll(mergedLengths[fail[v]])
                        }
                        queue.addLast(v)
                    }
                }

                val frozenChildren = Array(n) { i -> children[i].toMap() }
                val frozenIds = Array(n) { i -> mergedIds[i].toIntArray() }
                val frozenLengths = Array(n) { i -> mergedLengths[i].toIntArray() }
                return AhoCorasick(frozenChildren, fail, frozenIds, frozenLengths)
            }
        }
    }
}
