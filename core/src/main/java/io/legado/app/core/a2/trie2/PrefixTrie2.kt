package io.legado.app.core.a2.trie2

/**
 * 前缀树节点：子字符表 + 终端标记 + 终端留存的完整词。
 * 节点只被 [PrefixTrie2] 内部持有，不对外暴露。
 */
private class Node(
    val children: MutableMap<Char, Node> = mutableMapOf(),
    var terminal: Boolean = false,
    var word: String? = null,
)

/**
 * 前缀树内核：插入、前缀查询、最长前缀匹配、删除与空节点回收。
 *
 * 纯算口径：可变状态全部封装在实例内部，不读系统时钟、不联网、不做 IO、不持线程、
 * 无可变全局；同一实例按调用序列逐次可复现。词表内容由上层带入，本层只做字符路径
 * 与终端标记管理。
 */
class PrefixTrie2 {

    private val root = Node()

    /** 最近一次操作的回执标记；初始基线 PLAIN。 */
    var lastMark: TrieMark2 = TrieMark2.PLAIN
        private set

    /** 表内完整词数。 */
    var size: Int = 0
        private set

    /**
     * 插入一个词。
     * - 空串 / 纯空白：INVALID，不改表。
     * - 词已在表内：ASSUMED（重复插入推定留痕），不重复计词。
     * - 新词：沿字符路径补节点，终端置位，PLAIN。
     */
    fun insert(word: String): TrieMark2 {
        if (word.isBlank()) {
            lastMark = TrieMark2.INVALID
            return TrieMark2.INVALID
        }
        if (contains(word)) {
            lastMark = TrieMark2.ASSUMED
            return TrieMark2.ASSUMED
        }
        var node = root
        for (ch in word) node = node.children.getOrPut(ch) { Node() }
        node.terminal = true
        node.word = word
        size++
        lastMark = TrieMark2.PLAIN
        return TrieMark2.PLAIN
    }

    /** 词是否在表内；空白词恒为 false。 */
    fun contains(word: String): Boolean {
        if (word.isBlank()) return false
        var node = root
        for (ch in word) {
            node = node.children[ch] ?: return false
        }
        return node.terminal
    }

    /**
     * 前缀查询：返回前缀路径下全部完整词（字典序升序），回执附首个词作最长前缀参考。
     * 前缀空白：INVALID 空回执；前缀路径不存在：PLAIN 空回执。
     */
    fun keysWithPrefix(prefix: String): TrieQuery2 {
        if (prefix.isBlank()) {
            lastMark = TrieMark2.INVALID
            return TrieQuery2("", emptyList(), null, TrieMark2.INVALID)
        }
        var node = root
        for (ch in prefix) {
            node = node.children[ch] ?: run {
                lastMark = TrieMark2.PLAIN
                return TrieQuery2(prefix, emptyList(), null, TrieMark2.PLAIN)
            }
        }
        val out = ArrayList<String>()
        collect(node, out)
        out.sort()
        lastMark = TrieMark2.PLAIN
        return TrieQuery2(prefix, out, out.firstOrNull(), TrieMark2.PLAIN)
    }

    /** 最长前缀匹配：沿查询串逐字符走路径，记录经过的最后一个终端词；无匹配回 null。 */
    fun longestPrefixOf(query: String): String? {
        if (query.isBlank()) {
            lastMark = TrieMark2.INVALID
            return null
        }
        var node = root
        var best: String? = null
        for (ch in query) {
            node = node.children[ch] ?: break
            if (node.terminal) best = node.word
        }
        lastMark = TrieMark2.PLAIN
        return best
    }

    /**
     * 删除一个词：终端置位后向上回收无子节点的空链路节点，保留仍在分叉 / 终端的节点。
     * - 空串 / 纯空白：INVALID。
     * - 路径完全不存在：INVALID，不改表。
     * - 路径存在但非终端（只是前缀）：CLAMPED，不删子树。
     * - 命中终端：摘除终端并回收空叶链，PLAIN。
     */
    fun delete(word: String): TrieMark2 {
        if (word.isBlank()) {
            lastMark = TrieMark2.INVALID
            return TrieMark2.INVALID
        }
        val path = ArrayList<Pair<Char, Node>>()
        var node = root
        for (ch in word) {
            val next = node.children[ch] ?: run {
                lastMark = TrieMark2.INVALID
                return TrieMark2.INVALID
            }
            path.add(ch to next)
            node = next
        }
        if (!node.terminal) {
            lastMark = TrieMark2.CLAMPED
            return TrieMark2.CLAMPED
        }

        node.terminal = false
        node.word = null
        size--

        // 自叶向根回收：仅当子节点已空且非终端时摘除；遇到分叉或终端即止。
        var i = path.lastIndex
        while (i >= 0) {
            val (ch, child) = path[i]
            val parent = if (i == 0) root else path[i - 1].second
            if (child.children.isEmpty() && !child.terminal) {
                parent.children.remove(ch)
                i--
            } else {
                break
            }
        }

        lastMark = TrieMark2.PLAIN
        return TrieMark2.PLAIN
    }

    /** 深度优先收集子树下全部终端词。 */
    private fun collect(node: Node, out: MutableList<String>) {
        if (node.terminal) node.word?.let { out.add(it) }
        node.children.values.forEach { collect(it, out) }
    }
}
