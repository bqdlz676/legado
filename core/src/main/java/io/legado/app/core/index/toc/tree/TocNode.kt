package io.legado.app.core.index.toc.tree

/**
 * 目录树节点（不可变纯数据快照；调用方构造后传入，本件不就地改任何字段）。
 *
 * 字段口径与既有 `core/index` 件对齐：章序对应 `TocDriftRepairer.TocEntry.chapterNo`，
 * 标题对应 `title`，层级对应 `TocPositionTracker.TocPositionItem.level`（0 = 顶层），
 * 字数对应 `BodySegment.charCount`。本件不读时钟、不碰 IO / 网络 / 平台包，纯 JVM。
 *
 * @param chapterNo 章序：扁平表 0 起始位次；同一份目录内唯一，作为折叠 / 定位 / 标记回传键。
 * @param title 标题原文；展示去空白归接线层，本件保留原样不改写。
 * @param level 层级；0 = 顶层（卷），越大越靠内（章 / 节）。
 * @param charCount 字数：本章正文字数；负数在构建层钳到 0，不抛异常。
 * @param children 直接子节点，顺序即原目录顺序；叶子节点为空表。
 */
data class TocNode(
    val chapterNo: Int,
    val title: String,
    val level: Int,
    val charCount: Int,
    val children: List<TocNode>,
) {
    /** 是否有子节：派生自 children 非空，不另存可变标记。 */
    val hasChildren: Boolean get() = children.isNotEmpty()

    /** 全部后代总数（不含自身）；纯递归计数，不改动子表。 */
    fun descendantCount(): Int = children.sumOf { 1 + it.descendantCount() }
}
