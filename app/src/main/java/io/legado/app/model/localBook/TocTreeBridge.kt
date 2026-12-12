package io.legado.app.model.localBook

import io.legado.app.core.index.TocFlattener
import io.legado.app.core.index.toc.tree.TocNode
import io.legado.app.core.index.toc.tree.TocTree
import io.legado.app.core.text.layout.ladder.HeadingLevel
import io.legado.app.core.text.layout.tree.ChapterNode
import io.legado.app.data.entities.BookChapter

/**
 * 卷—章—节折叠树接线桥（app 装配层，纯 JVM，不持有视图状态 / 不读时钟）。
 *
 * 分工（层级判定与压树 / 展平规则全部收口在 core 公开件）：
 *  - 层级落档：[HeadingLevel] 阶梯（卷 / 篇 / 章 / 节）把章表条目归到 0 卷 / 1 章 / 2 节；
 *  - 压树：[TocTree] 把扁平章表按层级压成父子树，负层级钳根、跳级降级、倒退弹栈，修补痕留档；
 *  - 树快照：同时出 [ChapterNode]（卷—章—节携偏移的不可变树）与 [TocFlattener.TocNode]
 *    （折叠展平输入树）两份视图；
 *  - 展平：[TocFlattener.flatten] 按已展开 id 集合出前序可见行，被折叠子孙计数记在行上。
 *
 * 〔回落口径〕章表为空 / 章序非法（负数、重复）落 [TocTree] 封闭态时，本桥回 [FlatFallback]，
 * TOC 页退回既有平铺 / 卷组展示，不猜默认父级、不虚构中间卷节点。
 */
object TocTreeBridge {

    /**
     * 桥内树节点（接线层快照；章序回源键 + 层级 + 父章序 + 直接子级数）。
     *
     * @property chapterNo 章序：与 `BookChapter.index` 对齐，0 起始、唯一。
     * @property title 展示标题原文。
     * @property level 层级；0 = 卷，1 = 章，2 = 节。
     * @property parentChapterNo 父章序；null 表示根级（卷）。
     * @property childCount 直接子节点数。
     */
    data class BridgeNode(
        val chapterNo: Int,
        val title: String,
        val level: Int,
        val parentChapterNo: Int?,
        val childCount: Int,
    )

    /**
     * 建成的树视图：两份树快照 + 修补痕 + 全树节点总数。
     *
     * @property flattenNodes 供 [TocFlattener] 展平的节点树。
     * @property chapterNodes [ChapterNode] 层级树快照（level / title / startChar / children）。
     * @property repairs [TocTree] 层级修补痕（负层级钳根 / 跳级降级 / 无祖先钳根）。
     * @property nodes 桥内扁平节点表（含父章序 / 子级数），供 TOC 页挂折叠与缩进。
     * @property totalNodeCount 全树节点总数（含被折叠隐藏者）。
     */
    data class TreeView(
        val flattenNodes: List<TocFlattener.TocNode>,
        val chapterNodes: List<ChapterNode>,
        val repairs: List<TocTree.RepairNote>,
        val nodes: List<BridgeNode>,
        val totalNodeCount: Int,
    )

    /** 建树封闭结果：建成 / 平铺回落 两态互斥，禁 `null`。 */
    sealed interface BuildOutcome {
        /** 建成：[view] 可交 TOC 页折叠展示。 */
        data class Ready(val view: TreeView) : BuildOutcome

        /** 平铺回落：树内核落空目录 / 不可受理态，退回既有平铺展示，[reason] 留痕。 */
        data class FlatFallback(val reason: String) : BuildOutcome
    }

    /** 节级标题：第 N 节（阿拉伯 / 中文数字），与内核 `SectionNumber` 口径同族。 */
    private val SECTION_TITLE_REGEX = Regex("""^第[0-9０-９一二三四五六七八九十百千零两〇]+节""")

    /**
     * 由持久化章表构折叠树。
     *
     * @param chapters 章表；顺序即原书顺序，`index` 为回源章序。
     */
    fun build(chapters: List<BookChapter>): BuildOutcome {
        if (chapters.isEmpty()) {
            return BuildOutcome.FlatFallback("章表为空，无可压树条目")
        }
        val flat = chapters.map { chapter ->
            TocTree.FlatChapter(
                chapterNo = chapter.index,
                title = chapter.title.ifBlank { "未命名·第${chapter.index + 1}节" },
                level = levelOf(chapter),
                charCount = parseWordCount(chapter.wordCount),
            )
        }
        return when (val tree = TocTree.build(flat)) {
            is TocTree.TocTreeResult.Built -> {
                val flattenNodes = tree.roots.map { toFlattenerNode(it) }
                val chapterNodes = tree.roots.map { toChapterNode(it) }
                val nodes = collectBridgeNodes(tree.roots, parentNo = null)
                val view = TreeView(
                    flattenNodes = flattenNodes,
                    chapterNodes = chapterNodes,
                    repairs = tree.repairs,
                    nodes = nodes,
                    totalNodeCount = nodes.size,
                )
                BuildOutcome.Ready(view)
            }
            is TocTree.TocTreeResult.EmptyCatalog ->
                BuildOutcome.FlatFallback(tree.reason)
            is TocTree.TocTreeResult.Unacceptable ->
                BuildOutcome.FlatFallback(tree.reason)
        }
    }

    /**
     * 按已展开节点 id 集合展平树；委托 [TocFlattener]，封闭态原样上交。
     *
     * @param view [build] 建成的树视图。
     * @param expandedIds 已展开节点 id 集合（id 口径 `chapter:<章序>`）。
     */
    fun flatten(view: TreeView, expandedIds: Set<String>): TocFlattener.TocFlatResult =
        TocFlattener.flatten(view.flattenNodes, expandedIds)

    /**
     * 章表条目 → 树层级：卷标记为卷级 0；节号标题为节级 2；其余为章级 1。
     * 落档经 [HeadingLevel] 阶梯校验，越界由内核阶梯钳档，不在这里另造档位。
     */
    fun levelOf(chapter: BookChapter): Int {
        val raw = when {
            chapter.isVolume -> 0
            SECTION_TITLE_REGEX.containsMatchIn(chapter.title.trim()) -> 2
            else -> 1
        }
        // 阶梯深度口径：卷 1 / 章 3 / 节 4；depthOf 越界钳 1..4 并置 clamped，此处只取档位不展开钳档痕迹。
        val resolution = when (raw) {
            0 -> HeadingLevel.depthOf(HeadingLevel.VOLUME.depth)
            2 -> HeadingLevel.depthOf(HeadingLevel.SECTION.depth)
            else -> HeadingLevel.depthOf(HeadingLevel.CHAPTER.depth)
        }
        return when (resolution.level) {
            HeadingLevel.VOLUME -> 0
            HeadingLevel.SECTION -> 2
            else -> 1
        }
    }

    /** TocTree 节点 → TocFlattener 节点；id 口径 `chapter:<章序>`，折叠 / 点击回传用。 */
    private fun toFlattenerNode(node: TocNode): TocFlattener.TocNode =
        TocFlattener.TocNode(
            id = "chapter:${node.chapterNo}",
            title = node.title,
            level = node.level,
            children = node.children.map { toFlattenerNode(it) },
        )

    /** TocTree 节点 → ChapterNode；startChar 携章序偏移，供定位 / 回源。 */
    private fun toChapterNode(node: TocNode): ChapterNode =
        ChapterNode(
            level = node.level,
            title = node.title,
            startChar = node.chapterNo,
            children = node.children.map { toChapterNode(it) },
        )

    /** 递归收集桥内节点表；父章序沿树边登记，直接子级数就地计数。 */
    private fun collectBridgeNodes(
        roots: List<TocNode>,
        parentNo: Int?,
    ): List<BridgeNode> {
        val result = mutableListOf<BridgeNode>()
        fun walk(node: TocNode, parent: Int?) {
            result += BridgeNode(
                chapterNo = node.chapterNo,
                title = node.title,
                level = node.level,
                parentChapterNo = parent,
                childCount = node.children.size,
            )
            node.children.forEach { walk(it, node.chapterNo) }
        }
        roots.forEach { walk(it, parentNo) }
        return result
    }

    /** 字数展示串 → 整数字数；「1.2万字」折算千，非数字 / 空串钳 0，不猜默认字数。 */
    private fun parseWordCount(wordCount: String?): Int {
        if (wordCount.isNullOrBlank()) return 0
        val trimmed = wordCount.trim()
        val numeric = trimmed.replace("万字", "").replace("字", "").toDoubleOrNull() ?: return 0
        val value = if (trimmed.endsWith("万字")) numeric * 10000 else numeric
        return value.toInt().coerceAtLeast(0)
    }
}
