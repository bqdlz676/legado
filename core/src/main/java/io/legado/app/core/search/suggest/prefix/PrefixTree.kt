package io.legado.app.core.search.suggest.prefix

/**
 * 前缀树：插入 / 查询前缀命中；节点数上限，超限拒插并留痕。
 *
 * 为什么带节点上限：建议词来自历史与热词，量级可控；但脏输入 / 超长词灌入时 trie 节点会
 * 线性膨胀。上限内正常插入，超限一律拒插并计入 rejected 留痕，不做半路径写入——先 dry-pass
 * 估缺失分支数，确认容量再落盘，拒绝时不留半截节点。重复词幂等入库，不增节点、不计拒插。
 * 本件纯 JVM：不读时钟、不联网、不碰存储。
 */
class PrefixTree(
    private val maxNodes: Int = DEFAULT_MAX_NODES,
) {

    private class Node(
        val children: MutableMap<Char, Node> = mutableMapOf(),
        var terminal: Boolean = false,
    )

    companion object {
        /** 默认节点上限；兜底：4096 节点约可容纳数千短词，超出即拒插保内存。 */
        const val DEFAULT_MAX_NODES: Int = 4096
    }

    private val root = Node()
    private var _nodeCount = 1
    private var _rejected = 0
    private val words = LinkedHashMap<String, Unit>()

    /** 现存节点数（含根节点）。 */
    val nodeCount: Int get() = _nodeCount

    /** 被拒插次数：空白词、超容量词累计于此，供留痕对账。 */
    val rejectedCount: Int get() = _rejected

    /** 已入库词面数。 */
    val size: Int get() = words.size

    /**
     * 插入一个词；归一后为空判拒，重复词幂等返回 true，超容量判拒并留痕。
     *
     * @return true 入库成功（含幂等重复）；false 被拒（空白 / 超容量）
     */
    fun insert(raw: String): Boolean {
        val word = PrefixKey.normalize(raw)
        if (word.isEmpty()) {
            _rejected++
            return false
        }
        if (words.containsKey(word)) return true

        var depth = 0
        var cur = root
        for (ch in word) {
            val next = cur.children[ch] ?: break
            cur = next
            depth++
        }
        val missing = word.length - depth
        if (_nodeCount + missing > maxNodes) {
            _rejected++
            return false
        }

        cur = root
        for (ch in word) {
            cur = cur.children.getOrPut(ch) {
                _nodeCount++
                Node()
            }
        }
        cur.terminal = true
        words[word] = Unit
        return true
    }

    /** 查询所有以归一前缀开头的已入库词；空前缀返回全量；结果按字典序确定输出。 */
    fun startsWith(raw: String): List<String> {
        val prefix = PrefixKey.normalize(raw)
        var node = root
        if (prefix.isNotEmpty()) {
            for (ch in prefix) {
                node = node.children[ch] ?: return emptyList()
            }
        }
        val out = mutableListOf<String>()
        collect(node, prefix, out)
        return out
    }

    /** 子树收集：按字符字典序深搜，保证同树两次遍历词面顺序一致。 */
    private fun collect(node: Node, acc: String, out: MutableList<String>) {
        if (node.terminal) out += acc
        for ((ch, child) in node.children.toSortedMap()) {
            collect(child, acc + ch, out)
        }
    }
}
