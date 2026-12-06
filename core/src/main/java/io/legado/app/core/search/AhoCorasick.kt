package io.legado.app.core.search

/**
 * 一条命中：[patternId] 回查构建时传入的模式表；[start] 含、[end] 不含，半开区间，
 * UTF-16 code unit 下标，与 [CharSequence] 下标口径一致。
 */
data class Hit(val patternId: Int, val start: Int, val end: Int)

/**
 * FU-130 AC 自动机索引（纯 Kotlin 标准库，零 `android.*` 依赖、零 I/O、零全局可变、
 * 零随机、零系统时钟）。
 *
 * 〔干什么〕多模式字符串匹配：[build] 把模式集压进一颗 Trie 并 BFS 凝固失败链与输出链；
 * [scan] 在文本上单向下行、不回溯文本指针，吐出全部命中 [Hit]。
 *
 * 〔归一口径〕本件不做大小写折叠、不做全半角归一、不做繁简转换；模式与文本按原字符
 * 逐字比较。需要归一（小写化、全半角折叠等）由调用方在 build / scan 之前完成。
 *
 * 〔边界口径〕空模式表 build 出可扫描的空机，[scan] 返回空列表不抛；空模式串在构建期
 * 跳过；重复模式串按首个出现的 patternId 归并，不重复挂 id；未出现的模式绝不返回。
 */
class AhoCorasick private constructor(
    private val children: ArrayList<MutableMap<Char, Int>>,
    private val fail: IntArray,
    private val output: ArrayList<MutableList<Int>>,
    private val patternLen: IntArray,
) {

    /**
     * 在 [text] 上扫描。
     *
     * @param overlap `true`：按 end 位置回溯输出链上全部模式（跨起点的后缀重叠命中保留）；
     * `false`：只给最左最长——同起点压到最长一条，再按起点升序贪心取互不重叠的命中。
     */
    fun scan(text: String, overlap: Boolean = true): List<Hit> {
        if (text.isEmpty()) return emptyList()
        val raw = ArrayList<Hit>()
        var state = 0
        for (pos in text.indices) {
            val c = text[pos]
            while (state != 0 && c !in children[state]) {
                state = fail[state]
            }
            state = children[state][c] ?: 0
            for (id in output[state]) {
                val start = pos + 1 - patternLen[id]
                raw.add(Hit(id, start, pos + 1))
            }
        }
        if (overlap) return raw
        return leftmostLongest(raw)
    }

    /** 最左最长：同起点只留最长一条；再按起点升序贪心，后一条起点不得早于上一条终点。 */
    private fun leftmostLongest(raw: List<Hit>): List<Hit> {
        if (raw.isEmpty()) return emptyList()
        val byStart = LinkedHashMap<Int, Hit>()
        for (h in raw) {
            val prev = byStart[h.start]
            if (prev == null || h.end > prev.end) byStart[h.start] = h
        }
        val best = byStart.values.sortedWith(compareBy({ it.start }, { -it.end }))
        val out = ArrayList<Hit>()
        var lastEnd = -1
        for (h in best) {
            if (h.start >= lastEnd) {
                out.add(h)
                lastEnd = h.end
            }
        }
        return out
    }

    companion object {
        /**
         * 由模式表构建自动机。[patterns] 下标即 patternId；重复出现的同一模式串归并到
         * 首个 id，空串跳过。空表也返回可扫描的空机，不抛异常。
         */
        fun build(patterns: List<String>): AhoCorasick {
            val children = arrayListOf(mutableMapOf<Char, Int>())
            val output = arrayListOf<MutableList<Int>>(mutableListOf())
            val patternLen = IntArray(patterns.size)
            val seen = HashMap<String, Int>()
            val queue = ArrayDeque<Int>()

            patterns.forEachIndexed { id, p ->
                patternLen[id] = p.length
                if (p.isEmpty()) return@forEachIndexed
                if (seen.containsKey(p)) return@forEachIndexed
                seen[p] = id
                var node = 0
                for (c in p) {
                    val next = children[node][c]
                    if (next == null) {
                        children[node][c] = children.size
                        children.add(mutableMapOf())
                        output.add(mutableListOf())
                        node = children.size - 1
                    } else {
                        node = next
                    }
                }
                output[node].add(id)
            }

            // BFS 凝固失败链；输出链把 fail 节点的输出平铺到本节点。
            val fail = IntArray(children.size)
            for ((_, v) in children[0]) {
                fail[v] = 0
                queue.add(v)
            }
            while (queue.isNotEmpty()) {
                val u = queue.removeFirst()
                for ((c, v) in children[u]) {
                    var f = fail[u]
                    while (f != 0 && c !in children[f]) {
                        f = fail[f]
                    }
                    fail[v] = children[f][c] ?: 0
                    output[v].addAll(output[fail[v]])
                    queue.add(v)
                }
            }

            return AhoCorasick(children, fail, output, patternLen)
        }
    }
}
