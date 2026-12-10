package io.legado.app.core.a2.toc2

import kotlin.math.maxOf

/**
 * 目录树层级内核：卷 / 章 / 节层级推断、缩进与标题正则判定、平铺 ↔ 树互转、层级跳变修补。
 *
 * 为什么只做纯计算：目录条目来自解析层，本层只回答「这条标题归哪一层、父子怎么挂」，
 * 不读文件、不碰线程；输入换源（本地文件 / 网络源）时层级口径不用重写。
 */
object TocHierarchy {

    /** 序号字符集：阿拉伯数字、中文小写、中文大写、繁体万 / 亿。 */
    private const val NUMBER_CHARS =
        "0-9０-９一二三四五六七八九十百千万零两壹贰叁肆伍陆柒捌玖拾佰仟萬億"

    /** 序号词正则：可选「第」+ 序号 + 类别字。 */
    private val HEAD_RE = Regex("^第?[$NUMBER_CHARS]+\\s*([卷部辑编章回节集])")

    /** 纯序号正则：用于把序号从标题正文里剥离。 */
    private val NUMBER_RE = Regex("^第?[$NUMBER_CHARS]+")

    /** 卷 / 部类字。 */
    private val VOLUME_WORDS = setOf('卷', '部', '辑', '编')

    /** 章 / 回类字。 */
    private val CHAPTER_WORDS = setOf('章', '回')

    /** 节 / 小节类字。 */
    private val SECTION_WORDS = setOf('节', '集')

    /**
     * 按标题序号词判定类别。
     *
     * 判定顺序：卷部 > 章回 > 节集；都不命中返回 [HeadingKind2.UNKNOWN]，
     * 由缩进信号兜底。
     */
    fun classify(raw: String): HeadingKind2 {
        val match = HEAD_RE.find(raw.trim()) ?: return HeadingKind2.UNKNOWN
        val word = match.groupValues[1].firstOrNull() ?: return HeadingKind2.UNKNOWN
        return when (word) {
            in VOLUME_WORDS -> HeadingKind2.VOLUME
            in CHAPTER_WORDS -> HeadingKind2.CHAPTER
            in SECTION_WORDS -> HeadingKind2.SECTION
            else -> HeadingKind2.UNKNOWN
        }
    }

    /**
     * 剥离标题前导序号，返回（序号文本或 null，剩余标题）。
     */
    fun splitNumber(raw: String): Pair<String?, String> {
        val trimmed = raw.trim()
        val head = HEAD_RE.find(trimmed)
        if (head != null) {
            // 序号词整段（第 + 序号 + 类别字）一起剥离，标题里不残留类别字。
            val numMatch = NUMBER_RE.find(trimmed)
            val number = numMatch?.value?.removePrefix("第")
            val rest = trimmed.substring(head.range.last + 1).trim()
            return number to rest
        }
        val match = NUMBER_RE.find(trimmed) ?: return null to trimmed
        val number = match.value.removePrefix("第")
        val rest = trimmed.substring(match.range.last + 1).trim()
        return number to rest
    }

    /**
     * 由类别与缩进推定层级。
     *
     * 类别有固定锚点层级；UNKNOWN / FLAT 退化为缩进层级。缩进按每两个空格折一级，
     * Tab 按两级折算，避免空格 / Tab 混用导致层级漂移。
     */
    fun inferLevel(kind: HeadingKind2, indent: Int): Int = when (kind) {
        HeadingKind2.VOLUME -> 0
        HeadingKind2.CHAPTER -> 1
        HeadingKind2.SECTION -> 2
        HeadingKind2.FLAT, HeadingKind2.UNKNOWN -> if (indent < 0) 0 else indent
    }

    /**
     * 层级跳变修补：当前层级相对前一条不得越级超过一级。
     *
     * @return 修补后的层级与标记；越级钳回前一层 +1 记 [Mark2.CLAMPED]，负层级钳到 0。
     */
    fun repairJump(previousLevel: Int, currentLevel: Int): Pair<Int, Mark2> {
        if (currentLevel < 0) return 0 to Mark2.CLAMPED
        if (previousLevel >= 0 && currentLevel > previousLevel + 1) {
            return previousLevel + 1 to Mark2.CLAMPED
        }
        return currentLevel to Mark2.PLAIN
    }

    /**
     * 解析一条原始标题为平铺条目。
     *
     * @param raw 原始标题行
     * @param indent 前导缩进层级（调用方按空格 / Tab 折算好）
     */
    fun parseLine(raw: String, indent: Int): TocLine2 {
        if (raw.isBlank()) {
            return TocLine2(raw = raw, indent = 0, number = null, title = "", kind = HeadingKind2.UNKNOWN, level = 0, mark = Mark2.INVALID)
        }
        val kind = classify(raw)
        val (number, title) = splitNumber(raw)
        val baseLevel = inferLevel(kind, indent)
        val mark = when {
            kind == HeadingKind2.UNKNOWN && number == null -> Mark2.ASSUMED
            else -> Mark2.PLAIN
        }
        return TocLine2(
            raw = raw.trim(),
            indent = indent,
            number = number,
            title = title,
            kind = kind,
            level = baseLevel,
            mark = mark,
        )
    }

    /**
     * 平铺序列建树：栈式挂载，越级条目先修补再挂父节点。
     */
    fun buildTree(lines: List<TocLine2>): TocTree2 {
        if (lines.isEmpty()) {
            return TocTree2(roots = emptyList(), depth = 0, repairedJumps = 0,
                assumedCount = 0, clampedCount = 0, invalidCount = 0, invalid = true)
        }

        val roots = mutableListOf<TocNode2>()
        val stack = mutableListOf<TocNode2>()
        var previousLevel = -1
        var repairedJumps = 0
        var assumedCount = 0
        var clampedCount = 0
        var invalidCount = 0

        for ((index, line) in lines.withIndex()) {
            val (repairedLevel, repairMark) = repairJump(previousLevel, line.level)
            if (repairMark == Mark2.CLAMPED) {
                repairedJumps++
                clampedCount++
            }
            val node = TocNode2(
                id = index,
                title = line.title,
                level = repairedLevel,
                kind = line.kind,
            )

            while (stack.isNotEmpty() && stack.last().level >= repairedLevel) {
                stack.removeAt(stack.lastIndex)
            }
            if (stack.isEmpty()) {
                roots.add(node)
            } else {
                stack.last().children.add(node)
            }
            stack.add(node)
            previousLevel = repairedLevel

            when (line.mark) {
                Mark2.ASSUMED -> assumedCount++
                Mark2.INVALID -> invalidCount++
                else -> Unit
            }
        }

        val depth = roots.maxOfOrNull { treeDepth(it) } ?: 0
        return TocTree2(
            roots = roots,
            depth = depth,
            repairedJumps = repairedJumps,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            invalid = invalidCount == lines.size,
        )
    }

    /**
     * 树拍平回平铺序列：前序 DFS，层级写入 indent 与 level。
     */
    fun flatten(tree: TocTree2): List<TocLine2> {
        val out = mutableListOf<TocLine2>()
        for (root in tree.roots) {
            walkFlatten(root, out)
        }
        return out
    }

    private fun walkFlatten(node: TocNode2, out: MutableList<TocLine2>) {
        out.add(
            TocLine2(
                raw = node.title,
                indent = node.level,
                number = null,
                title = node.title,
                kind = node.kind,
                level = node.level,
                mark = Mark2.PLAIN,
            ),
        )
        for (child in node.children) {
            walkFlatten(child, out)
        }
    }

    /** 深度取最深节点层级 +1（卷=0 起算），与平铺层级口径一致。 */
    private fun treeDepth(node: TocNode2): Int {
        var best = node.level + 1
        for (child in node.children) best = maxOf(best, treeDepth(child))
        return best
    }
}
