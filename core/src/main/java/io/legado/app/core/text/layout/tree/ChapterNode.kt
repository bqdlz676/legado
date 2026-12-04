package io.legado.app.core.text.layout.tree

/**
 * 章节层级节点：卷 1 / 章 2 / 节 3；标题与全书字符偏移随节点携带。
 *
 * 为什么 children 用不可变 List：层级树由目录解析侧一次性构好，压缩与折叠只做只读遍历，
 * 不在排布过程中增删节点；可变表会诱导上层把折叠结果回写进目录树。
 *
 * @property level 原始级别；越界钳制归 TreeFlatten 做，本节点保留原始值可回溯。
 * @property title 标题正文。
 * @property startChar 在全书中的字符偏移；本层不解释是否含卷首空白。
 * @property children 下级节点；空表表示叶子。
 */
data class ChapterNode(
    val level: Int,
    val title: String,
    val startChar: Int,
    val children: List<ChapterNode> = emptyList(),
) {
    /** 后代节点总数（不含自身）；空 children 列表递归出 0，不抛空指针。 */
    val descendantCount: Int
        get() = children.sumOf { 1 + it.descendantCount }
}
