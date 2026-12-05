package io.legado.app.core.a2.huff2

/**
 * 霍夫曼编码内核：频次建树、码表生成、前缀无歧义自校验、编解码往返。
 *
 * 纯计算：无 IO、无线程、无可变全局；优先队列与位串全部自实现，不引三方库。
 * 本层只做编码树与往返；压缩落盘、比特流容器归上层。
 *
 * 确定性口径：同频次合并按子树最小符号字典序兜底，保证同一频次表两次建树码表一致。
 */
object Huffman2 {

    /** 由频次表建树；空表 / 负频次回 INVALID 空树。 */
    fun build(freq: Map<String, Int>): HuffTree2 {
        if (freq.isEmpty()) return HuffTree2(null, 0, emptyList(), HuffMark2.INVALID)
        if (freq.values.any { it < 0 }) return HuffTree2(null, 0, emptyList(), HuffMark2.INVALID)

        // 显式标注元素类型：推断成 MutableList<Leaf> 后无法传入 MutableList<HuffNode2>（泛型不变）。
        val heap: MutableList<HuffNode2> = freq.entries.map { HuffNode2.Leaf(it.key, it.value) }
            .toMutableList()
        sortHeap(heap)

        if (heap.size == 1) {
            // heap 元素类型为基类 HuffNode2，不能再取 Leaf 专属的 symbol；直接用原始频次条目。
            val only = freq.entries.first()
            val leaf = HuffNode2.Leaf(only.key, only.value)
            val code = HuffCode2(only.key, only.value, "0", HuffMark2.ASSUMED)
            return HuffTree2(leaf, 1, listOf(code), HuffMark2.ASSUMED)
        }

        while (heap.size > 1) {
            val a = extractMin(heap)
            val b = extractMin(heap)
            val inner = HuffNode2.Inner(
                freq = a.freq + b.freq,
                left = a,
                right = b,
                minSymbol = minOf(a.minSymbol, b.minSymbol),
            )
            insert(heap, inner)
        }

        val root = heap.first()
        val table = mutableListOf<HuffCode2>()
        dfs(root, "", table)
        return HuffTree2(root, table.size, table, HuffMark2.PLAIN)
    }

    /**
     * 前缀无歧义自校验：两两比对，任一码是另一码前缀即判冲突。
     * 码表为空视为无前缀冲突。
     */
    fun prefixFreeCheck(table: List<HuffCode2>): PrefixCheck2 {
        val violators = mutableListOf<String>()
        for (i in table.indices) {
            for (j in table.indices) {
                if (i == j) continue
                val shorter = table[i].code
                val longer = table[j].code
                if (longer.startsWith(shorter) && longer != shorter) {
                    violators.add("'$shorter' is prefix of '$longer'")
                }
            }
        }
        return PrefixCheck2(violators.isEmpty(), violators)
    }

    /** 编码：符号序列拼前缀码；遇未知符号截断，回已编码部分。 */
    fun encode(tree: HuffTree2, symbols: List<String>): HuffEncode2 {
        if (tree.mark == HuffMark2.INVALID) return HuffEncode2("", 0, HuffMark2.INVALID)
        val byCode = tree.codeTable.associate { it.symbol to it.code }
        val sb = StringBuilder()
        var count = 0
        for (s in symbols) {
            val code = byCode[s] ?: return HuffEncode2(sb.toString(), count, HuffMark2.INVALID)
            sb.append(code)
            count++
        }
        return HuffEncode2(sb.toString(), count, HuffMark2.PLAIN)
    }

    /** 解码：沿树走位串；非法位字符回 INVALID；尾串残缺标 CLAMPED 并回已解部分。 */
    fun decode(tree: HuffTree2, bits: String): HuffDecode2 {
        if (tree.mark == HuffMark2.INVALID) return HuffDecode2(emptyList(), 0, HuffMark2.INVALID)
        if (bits.any { it != '0' && it != '1' }) {
            return HuffDecode2(emptyList(), 0, HuffMark2.INVALID)
        }
        val root = tree.root ?: return HuffDecode2(emptyList(), 0, HuffMark2.INVALID)
        if (root is HuffNode2.Leaf) {
            val out = bits.map { root.symbol }
            return HuffDecode2(out, out.size, HuffMark2.ASSUMED)
        }
        val out = mutableListOf<String>()
        var node = root
        for (ch in bits) {
            val inner = node as HuffNode2.Inner
            node = if (ch == '0') inner.left else inner.right
            if (node is HuffNode2.Leaf) {
                out.add(node.symbol)
                node = root
            }
        }
        val incomplete = node !== root
        return HuffDecode2(out, out.size, if (incomplete) HuffMark2.CLAMPED else HuffMark2.PLAIN)
    }

    /** 深度优先挂码：左支 0，右支 1；单叶子兜底码 0。 */
    private fun dfs(node: HuffNode2, prefix: String, out: MutableList<HuffCode2>) {
        when (node) {
            is HuffNode2.Leaf -> out.add(
                HuffCode2(node.symbol, node.freq, prefix.ifEmpty { "0" }, HuffMark2.PLAIN),
            )
            is HuffNode2.Inner -> {
                dfs(node.left, prefix + "0", out)
                dfs(node.right, prefix + "1", out)
            }
        }
    }

    private fun sortHeap(heap: MutableList<HuffNode2>) {
        heap.sortWith(compareBy({ it.freq }, { it.minSymbol }))
    }

    private fun extractMin(heap: MutableList<HuffNode2>): HuffNode2 {
        sortHeap(heap)
        return heap.removeAt(0)
    }

    private fun insert(heap: MutableList<HuffNode2>, node: HuffNode2) {
        heap.add(node)
        sortHeap(heap)
    }
}
