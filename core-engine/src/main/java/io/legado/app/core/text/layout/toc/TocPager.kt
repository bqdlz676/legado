package io.legado.app.core.text.layout.toc

import kotlin.math.floor

/**
 * 目录排版规格：版心宽、行高、字宽、缩进梯度、点线度量全部注入；
 * 本层不读资产、不测字形，真实测量归渲染接线层。
 *
 * @property contentWidth 版心可用宽（px）。
 * @property lineHeight 单行行高（px）；折行多行按行数叠乘。
 * @property charWidth 单字估宽（px）：标题与页码宽度折算用。
 * @property indentStepsPerLevel 每级缩进占几个字宽。
 * @property dotWidth 单个引导点宽（px）。
 * @property dotSpacing 相邻引导点基础间距（px）。
 */
data class TocSpec(
    val contentWidth: Int,
    val lineHeight: Int = 20,
    val charWidth: Int = 10,
    val indentStepsPerLevel: Int = 1,
    val dotWidth: Int = 6,
    val dotSpacing: Int = 4,
)

/**
 * 一条落位行。
 *
 * @property entryIndex 所属条目序号。
 * @property lineIndex 条目内行序，0 起。
 * @property text 本行文本；折行按字切分，不丢字。
 * @property x 左缘 x；续行与首行标题起点对齐。
 * @property wrapped 本行是否由超宽折行产生。
 * @property carriesPage 首行承载页码与引导点；续行不带页码。
 */
data class TocLine(
    val entryIndex: Int,
    val lineIndex: Int,
    val text: String,
    val x: Int,
    val wrapped: Boolean,
    val carriesPage: Boolean,
)

/**
 * 单条目排版结果。
 *
 * @property entry 原条目回指。
 * @property lines 落位行，序与阅读顺序一致。
 * @property level 归一化级别。
 * @property noDots 首行引导点退化为空格（余量不足一个点宽）。
 * @property entrySplit 条目超页高、被迫跨页拆分的标记。
 */
data class TocEntryLayout(
    val entry: TocEntry,
    val lines: List<TocLine>,
    val level: Int,
    val noDots: Boolean,
    var entrySplit: Boolean = false,
)

/** 排版结果：规格 + 条目落位；分页与统计由后续派生。 */
data class TocLayoutResult(
    val spec: TocSpec,
    val entries: List<TocEntryLayout>,
) {
    /** 落位总行数；空目录为 0。 */
    val lineCount: Int get() = entries.sumOf { it.lines.size }
}

/**
 * 一页落位。
 *
 * @property pageIndex 页序号，0 起。
 * @property lines 本页落位行，序与排版顺序一致。
 * @property splitEntries 本页被迫跨页拆分的条目序号；正常整条落页为空。
 */
data class TocPage(
    val pageIndex: Int,
    val lines: List<TocLine>,
    val splitEntries: List<Int>,
)

/** 分页结果：排版回指 + 页高 + 页列；统计由 [TocStats] 派生。 */
data class TocPagerResult(
    val layout: TocLayoutResult,
    val pageHeight: Int,
    val pages: List<TocPage>,
) {
    /** 总页数；空排版为 0。 */
    val pageCount: Int get() = pages.size
}

/**
 * 目录分页器：条目不跨页。
 *
 * 〔分页口径〕
 * 1. 整条优先：当前页余量放不下整条时，整条下推新页，不留半条缝。
 * 2. 超页高降级：条目本身高于页高时，允许跨页拆分并标 [TocEntryLayout.entrySplit]；
 *    不缩行高、不删行。
 * 3. 续行对齐：折行第二行起与首行标题起点同缩进，不顶格。
 * 4. 空目录直出零页；页高 ≤0 按单行容量兜底，不除零、不崩。
 */
class TocPager(private val spec: TocSpec) {

    /** 执行排版；同一输入重复调用结果一致（无随机、无状态残留）。 */
    fun layout(entries: List<TocEntry>): TocLayoutResult {
        val indent = TocIndent(spec.charWidth, spec.indentStepsPerLevel)
        val dots = LeaderDots(spec.dotWidth, spec.dotSpacing)
        val laid = entries.mapIndexed { index, entry ->
            layoutEntry(index, entry, indent, dots)
        }
        return TocLayoutResult(spec, laid)
    }

    /** 执行分页；同一输入重复调用结果一致（无随机、无状态残留）。 */
    fun paginate(layout: TocLayoutResult, pageHeight: Int): TocPagerResult {
        val groups = layout.entries.map { it.lines }
        if (groups.isEmpty()) return TocPagerResult(layout, pageHeight, emptyList())

        val lineHeight = spec.lineHeight.coerceAtLeast(1)
        val pages = mutableListOf<TocPage>()
        var current = mutableListOf<TocLine>()
        var used = 0
        var splits = mutableListOf<Int>()

        fun flush() {
            if (current.isNotEmpty()) {
                pages += TocPage(pages.size, current.toList(), splits.toList())
            }
            current = mutableListOf()
            used = 0
            splits = mutableListOf()
        }

        groups.forEachIndexed { entryIndex, lines ->
            var rest = lines
            while (rest.isNotEmpty()) {
                val height = rest.size * lineHeight
                when {
                    // 余量放得下：整条落本页。
                    used + height <= pageHeight -> {
                        current += rest
                        used += height
                        rest = emptyList()
                    }
                    current.isEmpty() -> {
                        // 本页空：整条放得下就整落；超页高则降级跨页并标记。
                        if (height <= pageHeight) {
                            current += rest
                            used += height
                            rest = emptyList()
                        } else {
                            val capacity = (pageHeight / lineHeight).coerceAtLeast(1)
                            val fit = rest.take(capacity)
                            current += fit
                            used += fit.size * lineHeight
                            rest = rest.drop(capacity)
                            markSplit(layout, entryIndex)
                            splits += entryIndex
                            flush()
                        }
                    }
                    // 条目不跨页：本页已有内容且整条放不下，整条下推新页。
                    else -> flush()
                }
            }
        }
        flush()
        return TocPagerResult(layout, pageHeight, pages.toList())
    }

    /** 排版单条目：缩进、折行、引导点测算一并落位。 */
    private fun layoutEntry(
        index: Int,
        entry: TocEntry,
        indent: TocIndent,
        dots: LeaderDots,
    ): TocEntryLayout {
        val indentResult = indent.indentOf(entry.level)
        val lead = entry.effectiveLead
        val label = if (lead != null) "$lead ${entry.title}" else entry.title
        val pageWidth = pageWidthOf(entry.pageOrdinal)

        // 首行要给引导点与页码留位；续行不带页码，可用宽回到版心宽。
        val firstCap = charsFit(spec.contentWidth - indentResult.indent - pageWidth - spec.dotWidth)
        val contCap = charsFit(spec.contentWidth - indentResult.indent)
        val segments = wrapLabel(label, firstCap, contCap)

        val lines = segments.mapIndexed { i, seg ->
            TocLine(
                entryIndex = index,
                lineIndex = i,
                text = seg,
                x = indentResult.indent,
                wrapped = i > 0,
                carriesPage = i == 0,
            )
        }

        val firstWidth = segments.firstOrNull().orEmpty().length * safeChar()
        val leader = dots.layout(firstWidth, pageWidth, spec.contentWidth)
        return TocEntryLayout(
            entry = entry,
            lines = lines,
            level = entry.level,
            noDots = leader.noDots,
        )
    }

    /** 标题折行：首行按首行容量切，其后按续行容量分块；不丢字、不硬缩。 */
    private fun wrapLabel(label: String, firstCap: Int, contCap: Int): List<String> {
        if (label.isEmpty()) return listOf("")
        if (label.length <= firstCap) return listOf(label)
        val first = label.substring(0, firstCap)
        val rest = label.substring(firstCap)
        return listOf(first) + rest.chunked(contCap)
    }

    /** 一行可容字数；宽或字宽 ≤0 时退回不限容量，交由上层滚动兜底。 */
    private fun charsFit(width: Int): Int {
        if (spec.charWidth <= 0 || width <= 0) return Int.MAX_VALUE
        return floor(width.toDouble() / spec.charWidth).toInt().coerceAtLeast(1)
    }

    /** 页码宽：按位数折算；非正序号按一位宽兜底。 */
    private fun pageWidthOf(ordinal: Int): Int {
        val digits = if (ordinal <= 0) 1 else ordinal.toString().length
        return digits * safeChar()
    }

    private fun safeChar(): Int = spec.charWidth.coerceAtLeast(1)

    /** 回写条目级跨页标记；标记只挂在排版条目上，不改原始 [TocEntry]。 */
    private fun markSplit(layout: TocLayoutResult, entryIndex: Int) {
        layout.entries.getOrNull(entryIndex)?.entrySplit = true
    }
}
