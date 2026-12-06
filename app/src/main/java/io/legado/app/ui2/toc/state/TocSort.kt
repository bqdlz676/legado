package io.legado.app.ui2.toc.state

/** 目录排序口径：正序（按阅读序号）/ 倒序 / 按字数。 */
enum class SortMode { Asc, Desc, ByLength }

/**
 * 稳定排序：卷头与其后代作为子树一起移动，子树内部递归同口径排序。
 * 按字数时卷头按子树总字数（[ChapterNode.totalCharCount]）参与比较；
 * 不改动输入列表，返回新列表；相等键保持原相对次序（Kotlin 排序稳定）。
 */
fun sort(list: List<ChapterNode>, mode: SortMode): List<ChapterNode> = when (mode) {
    SortMode.Asc -> list.map { it.sortedChildren(mode) }.sortedBy { it.index }
    SortMode.Desc -> list.map { it.sortedChildren(mode) }.sortedByDescending { it.index }
    SortMode.ByLength -> list.map { it.sortedChildren(mode) }.sortedByDescending { it.totalCharCount }
}

/** 子树内部先按同口径排序，再交回上层排序；叶子原样返回。 */
private fun ChapterNode.sortedChildren(mode: SortMode): ChapterNode =
    if (children.isEmpty()) this else copy(children = sort(children, mode))
