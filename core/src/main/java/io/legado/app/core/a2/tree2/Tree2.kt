package io.legado.app.core.a2.tree2

/**
 * 目录树组装内核（纯计算）。
 *
 * 职责边界：只吃 `List<String>`，不读文件、不接 IO、不持线程、不读时钟、无可变全局。
 * 扁平路径列表挂成父子树；同层排序（字典序 / 目录优先）；深度上限截断留痕；
 * 重复路径与空白段分别标注计数。
 *
 * 与上层边界：不做文件系统探测、不做后缀类型推断；分隔符只认 `/`。
 */
object Tree2 {

    private const val SEP = '/'
    private const val NUL = '\u0000'

    /**
     * 把扁平路径列表组装成只读目录树。
     *
     * @param paths 路径字符串列表
     * @param maxDepth 深度上限；根下第一层为 1，超出部分截断不入树
     * @param dirFirst 同层排序是否目录优先（有子节点者在前）
     */
    fun build(
        paths: List<String>,
        maxDepth: Int = Int.MAX_VALUE,
        dirFirst: Boolean = false,
    ): Tree2Result {
        if (paths.isEmpty()) {
            return Tree2Result(emptyList(), 0, 0, 0, 0, Tree2Mark.ASSUMED)
        }

        val root = MNode("", "", 0, LinkedHashMap())
        val seen = HashSet<String>()
        var duplicateCount = 0
        var invalidCount = 0
        var truncatedCount = 0

        for (raw in paths) {
            if (raw.contains(NUL)) {
                invalidCount++
                continue
            }
            if (raw.isBlank()) {
                invalidCount++
                continue
            }
            val segs = raw.split(SEP).dropWhile { it.isEmpty() }
            if (segs.isEmpty() || segs.any { it.isBlank() }) {
                invalidCount++
                continue
            }
            val key = segs.joinToString(SEP.toString())
            if (seen.contains(key)) {
                markDuplicate(root, key)
                duplicateCount++
                continue
            }
            seen.add(key)
            val truncated = attach(root, segs, maxDepth)
            if (truncated) truncatedCount++
        }

        val roots = root.children.values.map { assemble(it, dirFirst) }
        val mark = when {
            invalidCount > 0 -> Tree2Mark.INVALID
            truncatedCount > 0 -> Tree2Mark.CLAMPED
            else -> Tree2Mark.PLAIN
        }
        return Tree2Result(
            roots = roots,
            nodeCount = countNodes(roots),
            duplicateCount = duplicateCount,
            invalidCount = invalidCount,
            truncatedCount = truncatedCount,
            mark = mark,
        )
    }

    /** 沿段挂接；返回本条是否越过深度上限被截断。 */
    private fun attach(root: MNode, segs: List<String>, maxDepth: Int): Boolean {
        var cur = root
        var depth = 0
        var truncated = false
        for (seg in segs) {
            depth++
            if (depth > maxDepth) {
                truncated = true
                break
            }
            val child = cur.children.getOrPut(seg) {
                MNode(seg, joinPath(cur.path, seg), depth, LinkedHashMap())
            }
            cur = child
        }
        return truncated
    }

    /** 重复路径：沿既有树找到节点补标 duplicate；节点缺失（首条被截断）只计数。 */
    private fun markDuplicate(root: MNode, key: String) {
        var cur = root
        for (seg in key.split(SEP)) {
            cur = cur.children[seg] ?: return
        }
        cur.duplicate = true
    }

    /** 可变挂接结构，组装完成后冻结为 [Tree2Node]，不对外暴露。 */
    private class MNode(
        val name: String,
        val path: String,
        val depth: Int,
        val children: LinkedHashMap<String, MNode>,
        var duplicate: Boolean = false,
        var invalid: Boolean = false,
    )

    /** 递归冻结为只读节点，同层排序后挂接。 */
    private fun assemble(node: MNode, dirFirst: Boolean): Tree2Node {
        val children = Tree2Order.sort(
            node.children.values.map { assemble(it, dirFirst) },
            dirFirst,
        )
        return Tree2Node(
            name = node.name,
            path = node.path,
            depth = node.depth,
            children = children,
            duplicate = node.duplicate,
            invalid = node.invalid,
        )
    }

    private fun countNodes(nodes: List<Tree2Node>): Int =
        nodes.sumOf { 1 + countNodes(it.children) }

    private fun joinPath(parent: String, seg: String): String =
        if (parent.isEmpty()) seg else "$parent$SEP$seg"
}
