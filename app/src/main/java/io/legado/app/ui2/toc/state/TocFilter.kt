package io.legado.app.ui2.toc.state

/**
 * 目录树过滤。命中口径见 [normalizeTitle]：大小写、全半角、空格不敏感。
 * - 空 / 纯空白关键词：原样返回输入列表，不复制、不折枝。
 * - 命中子章时保留整条父链：卷头不被切掉，未命中的旁支才剪除。
 */
fun filter(nodes: List<ChapterNode>, kw: String): List<ChapterNode> {
    val needle = normalizeTitle(kw)
    if (needle.isEmpty()) return nodes
    return nodes.mapNotNull { keepMatching(it, needle) }
}

/** 递归保留命中分支；自身命中则整棵子树保留，后代命中则只留父链与命中分支。 */
private fun keepMatching(node: ChapterNode, needle: String): ChapterNode? {
    val selfHit = normalizeTitle(node.title).contains(needle)
    val keptChildren = node.children.mapNotNull { keepMatching(it, needle) }
    if (selfHit) return node.copy(children = node.children)
    if (keptChildren.isNotEmpty()) return node.copy(children = keptChildren)
    return null
}

/** 当前章是否在可见列表里：先展平再按 [ChapterNode.index] 比对；找不到当前章返回 false。 */
fun isCurrentVisible(list: List<ChapterNode>, current: Int): Boolean =
    current >= 0 && flatten(list).any { it.index == current }
