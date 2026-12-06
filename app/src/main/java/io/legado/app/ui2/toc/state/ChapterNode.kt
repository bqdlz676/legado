package io.legado.app.ui2.toc.state

/**
 * 目录树节点：卷（[isVolume] = true）是容器，其下挂章；章是叶子，[charCount] 为本章字数。
 *
 * @property index flatten 后的全局序号；卷头取其首章序号，无后代时为 -1。
 * @property title 章节标题原文，展示层负责单行省略。
 * @property charCount 本章字数；卷头字数为其自身题名行字数，汇总走 [totalCharCount]。
 * @property isVolume 是否卷头（分卷/卷名行），卷头加大字号、加深墨色。
 * @property children 后代章节；叶子为空表。
 */
data class ChapterNode(
    val index: Int,
    val title: String,
    val charCount: Int,
    val isVolume: Boolean,
    val children: List<ChapterNode> = emptyList(),
) {

    /** 子树总字数：卷头汇总自身与全部后代；叶子即自身字数。 */
    val totalCharCount: Int
        get() = charCount + children.sumOf { it.totalCharCount }
}

/** 深度优先展平：卷头在前、后代紧随其后；保留节点引用，不复制、不改序号。 */
fun flatten(nodes: List<ChapterNode>): List<ChapterNode> {
    val out = ArrayList<ChapterNode>()
    fun walk(node: ChapterNode) {
        out += node
        node.children.forEach(::walk)
    }
    nodes.forEach(::walk)
    return out
}

/**
 * 按标题关键词查全局序号；匹配大小写、全半角、首尾空白与空格均不敏感；
 * 找不到返回 -1。空关键词同样返回 -1，不把空查询当全量命中。
 */
fun indexOfTitle(nodes: List<ChapterNode>, kw: String): Int {
    val needle = normalizeTitle(kw)
    if (needle.isEmpty()) return -1
    flatten(nodes).forEachIndexed { i, node ->
        if (normalizeTitle(node.title).contains(needle)) return i
    }
    return -1
}

/** 标题归一化：去空白、小写、全角 ASCII 折半角；过滤与检索共用同一份口径。 */
internal fun normalizeTitle(raw: String): String = raw.trim().lowercase()
    .map { c -> if (c.code in 0xFF01..0xFF5E) Char(c.code - 0xFEE0) else c }
    .joinToString("")
    .replace(" ", "")
    .replace("\u3000", "")
