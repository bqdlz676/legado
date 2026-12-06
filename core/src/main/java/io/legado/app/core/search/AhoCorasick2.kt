package io.legado.app.core.search

/**
 * FU-130 AC 自动机索引（对照组实现；纯 Kotlin 标准库，零 `android.*` 依赖、
 * 零协程调度、零 I/O，输入输出全部走参数与返回值）。
 *
 * 〔干什么〕多模式字符串匹配：[build] 把模式集压进一颗 Trie 并 BFS 凝固失败链
 * 与输出链；[scan] 在文本上单向下行、不回溯文本指针，吐出全部命中 [Hit]。
 *
 * 〔裁决口径〕
 * - 重叠命中：不同起点的嵌套 / 后缀命中全部保留（如 she 命中时后缀 he 一并吐出）；
 * - 最左最长：同一单词起点挂多条模式时只保留最长那条，同起点的短命中压下；
 * - 下标为半开区间，UTF-16 code unit，与 [CharSequence] 下标口径一致，不拆代理对。
 *
 * 〔边界口径〕空模式集 / 空文本 / 全无命中一律返回空列表，不抛异常、不补造命中；
 * 模式空串在构建期跳过，不进 Trie。本件不读文件 / 网络 / 时钟，不持全局状态。
 *
 * 〔与既有件关系〕本件为 FU-130 派单口径的对照组实现；既有 `core/text/match`
 * 下的同名引擎属 C 排版域，本件不改它、不依赖它，两条链各自可测可换。
 */
class AhoCorasick2 private constructor(
    private val children: Array<Map<Char, Int>>,
    private val fail: IntArray,
    private val outputIds: Array<IntArray>,
    private val outputLens: Array<IntArray>,
) {

    /** 一条命中：[patternId] 回查模式表；[start] 含、[end] 不含。 */
    data class Hit(val patternId: Int, val start: Int, val end: Int)

    /** 一条待匹配模式：[id] 由调用方分配，[text] 为规范词形。 */
    data class Pattern(val id: Int, val text: CharSequence)

    /**
     * 在 [text] 上扫描；空文本直接给空列表。返回命中按起点升序，同起点已压到
     * 最长一条（见类 KDoc「最左最长」）。
     */
    fun scan(text: CharSequence): List<Hit> {
        if (text.isEmpty()) return emptyList()
        val raw = ArrayList<Hit>()
        var state = ROOT
        for (i in text.indices) {
            state = transition(state, text[i])
            val ids = outputIds[state]
            var k = 0
            while (k < ids.size) {
                val len = outputLens[state][k]
                raw.add(Hit(ids[k], i - len + 1, i + 1))
                k++
            }
        }
        return longestPerStart(raw)
    }

    /** 沿失败链回退到能吃 [ch] 的状态；根上吃不掉落回根，不回溯文本。 */
    private fun transition(state: Int, ch: Char): Int {
        var s = state
        while (s != ROOT && children[s][ch] == null) s = fail[s]
        return children[s][ch] ?: ROOT
    }

    companion object {

        const val ROOT = 0

        /** 由模式集构建自动机；[patterns] 顺序即 patternId 归属。重复词形在同一节点叠加。 */
        fun build(patterns: List<Pattern>): AhoCorasick2 {
            val children = mutableListOf<MutableMap<Char, Int>>(mutableMapOf())
            val ownIds = mutableListOf<MutableList<Int>>(mutableListOf())
            val ownLens = mutableListOf<MutableList<Int>>(mutableListOf())

            for (pattern in patterns) {
                if (pattern.text.isEmpty()) continue
                var state = ROOT
                for (ch in pattern.text) {
                    val next = children[state][ch]
                    if (next == null) {
                        val created = children.size
                        children.add(mutableMapOf())
                        ownIds.add(mutableListOf())
                        ownLens.add(mutableListOf())
                        children[state][ch] = created
                        state = created
                    } else {
                        state = next
                    }
                }
                ownIds[state].add(pattern.id)
                ownLens[state].add(pattern.text.length)
            }

            val n = children.size
            val fail = IntArray(n) { ROOT }
            val queue = ArrayDeque<Int>()
            // 根的直接子节点失败链指根，先入队做 BFS 起点。
            for ((_, child) in children[ROOT]) {
                fail[child] = ROOT
                queue.addLast(child)
            }

            val mergedIds = ArrayList<MutableList<Int>>(n)
            val mergedLens = ArrayList<MutableList<Int>>(n)
            for (i in 0 until n) {
                mergedIds.add(ArrayList(ownIds[i]))
                mergedLens.add(ArrayList(ownLens[i]))
            }

            while (queue.isNotEmpty()) {
                val u = queue.removeFirst()
                for ((ch, v) in children[u]) {
                    var f = fail[u]
                    while (f != ROOT && children[f][ch] == null) f = fail[f]
                    fail[v] = children[f][ch]?.takeIf { it != v } ?: ROOT
                    // 输出链合并：本节点自身模式 + 失败链祖先的全部 output。
                    val ancestorIds = mergedIds[fail[v]]
                    if (ancestorIds.isNotEmpty()) {
                        mergedIds[v].addAll(ancestorIds)
                        mergedLens[v].addAll(mergedLens[fail[v]])
                    }
                    queue.addLast(v)
                }
            }

            return AhoCorasick2(
                Array(n) { children[it].toMap() },
                fail,
                Array(n) { mergedIds[it].toIntArray() },
                Array(n) { mergedLens[it].toIntArray() },
            )
        }

        /** 同起点只留最长；等长保留 patternId 小者，结果保持扫描先后。 */
        private fun longestPerStart(hits: List<Hit>): List<Hit> {
            val byStart = LinkedHashMap<Int, Hit>()
            for (hit in hits) {
                val prev = byStart[hit.start]
                val hitLen = hit.end - hit.start
                val prevLen = prev?.let { it.end - it.start } ?: -1
                if (prev == null || hitLen > prevLen ||
                    (hitLen == prevLen && hit.patternId < prev.patternId)
                ) {
                    byStart[hit.start] = hit
                }
            }
            return byStart.values.toList()
        }
    }
}
