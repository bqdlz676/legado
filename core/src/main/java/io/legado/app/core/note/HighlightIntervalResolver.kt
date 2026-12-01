package io.legado.app.core.note

/**
 * 同一章内多条高亮区间的重叠 / 相邻 / 包含裁决内核（纯 JVM，零平台依赖）。
 *
 * 为什么存在：阅读层拿到一批用户标记之后，相邻字位上可能叠着不同档位的高亮；
 * 谁盖住谁、留痕给谁、边界切成几段，是一套不依赖 Android 绘图与 UI 的规则，
 * 沉到 core 可被纯 JVM 单测，接线层只负责把裁决结果贴到画布上。本件不持有
 * `Paint`、不读时钟、不读全局状态，不 import `android.*` 与 `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔口径冻结〕
 * - 区间为半开区间 [start, end)，字符偏移 0 起始，与章节正文下标同口径。
 * - 标记优先级固定：朱砂 > 暖金 > 铜 > 墨 > 留白（[HighlightMark.ordinal] 越小越高）。
 * - 相邻（end == 下一 start）不合并，保持两段；相邻不等于同段。
 * - 完全包含取外层，内层记留痕，不向外层内部再切碎片。
 * - 边界全部 sealed：空表 / 非法 / 越界 / 未知类型 / 超量各有封闭分支，禁 null 与静默降级。
 *
 * 〔命名留待对齐〕规矩总纲 P-18 原文：「古籍高亮五种标记与现代文一致；分享＝存图到
 * 相册 + toast。」规格未列五种标记的具体名称；本件按 朱砂 / 暖金 / 铜 / 墨 / 留白
 * 五色定名，待 B 段对齐。
 */
object HighlightIntervalResolver {

    /**
     * 单章区间数上限（条）；超限整批拒绝，不截断前缀。
     *
     * 依据：扫线裁决是按断点两两组合的规则，畸形大列表会把纯 JVM 计算量顶爆；
     * 给硬上限并由调用方分批重跑。阈值集中此处定义，不在分支里散落魔法数。
     */
    const val MAX_INTERVALS: Int = 5000

    /**
     * 五种高亮档位；ordinal 越小优先级越高，优先级顺序集中此处定义，不在比较分支里
     * 散落硬编码名次。规格未列名，按五色定名，待 B 段对齐（见件头 KDoc）。
     */
    enum class HighlightMark(val displayName: String) {
        /** 朱砂：最高优先级，压住其余四档。 */
        ZHU_SHA("朱砂"),

        /** 暖金：次高优先级。 */
        WEN_JIN("暖金"),

        /** 铜：中优先级。 */
        TONG("铜"),

        /** 墨：次低优先级。 */
        MO("墨"),

        /** 留白：最低优先级，仍属合法档位，不等于未知类型。 */
        LIU_BAI("留白");

        companion object {
            /**
             * 按显示名反查档位；查不到返回 null，由裁决层判 [Verdict.UnknownMarkType]，
             * 不当作最低优先级静默吞掉。
             */
            fun fromName(name: String): HighlightMark? =
                entries.firstOrNull { it.displayName == name }
        }
    }

    /** 待裁决的原始高亮区间；列表下标即留痕用的原始序号。 */
    data class HighlightInput(
        /** 半开区间起点（字符偏移，0 起始，含本点）。 */
        val start: Int,
        /** 半开区间终点（字符偏移，不含本点）。 */
        val end: Int,
        /** 标记类型原文名；未知名走 [Verdict.UnknownMarkType]，不兜底成最低档。 */
        val mark: String,
    )

    /** 裁决后一段不重叠的最终着色区间；序列按 start 升序、互不相交。 */
    data class ColoredSegment(
        /** 着色段起点（含）。 */
        val start: Int,
        /** 着色段终点（不含）。 */
        val end: Int,
        /** 本段胜方档位。 */
        val mark: HighlightMark,
    )

    /** 留痕关系：内层被外层整体包住 / 低优先级方被部分覆盖。 */
    enum class TraceRelation {
        /** 内层被外层完全包含，整体留痕；外层内部不再切碎片。 */
        CONTAINED_INNER,

        /** 与胜方部分重叠，败方仅重叠段被覆盖；留痕带原始整段区间。 */
        PARTIALLY_OVERWRITTEN,
    }

    /** 被覆盖方的冲突留痕：原始下标、原始区间、败方档位、盖住它的胜方档位、关系。 */
    data class CoverageTrace(
        /** 败方在原始输入列表中的下标，回源用。 */
        val sourceIndex: Int,
        /** 败方原始区间起点（含）。 */
        val start: Int,
        /** 败方原始区间终点（不含）。 */
        val end: Int,
        /** 败方档位。 */
        val loserMark: HighlightMark,
        /** 覆盖败方的胜方档位；同格多胜方取优先级最高者。 */
        val winnerMark: HighlightMark?,
        /** 留痕关系：整体包含或部分覆盖。 */
        val relation: TraceRelation,
    )

    /**
     * 裁决结果封闭族：成功态 [Resolved] 之外，五种边界态各带失败上下文，禁 null 兜底、
     * 禁静默降级、禁空白态。
     */
    sealed interface Verdict {
        /** 输入区间列表为空：无区间态，不产出着色段。 */
        object Empty : Verdict

        /** 区间非法：start < 0 或 end <= start；badIndex 为原始下标。 */
        data class InvalidInterval(
            val badIndex: Int,
            val start: Int,
            val end: Int,
            val mark: String,
        ) : Verdict

        /** 越界：区间超出调用方传入的章长；不静默裁剪到章长以内。 */
        data class OutOfBounds(
            val badIndex: Int,
            val start: Int,
            val end: Int,
            val chapterLength: Int,
        ) : Verdict

        /** 未知标记类型：原文名不在五色表内；不当最低优先级吞掉。 */
        data class UnknownMarkType(
            val badIndex: Int,
            val mark: String,
        ) : Verdict

        /** 超量拒绝：区间数超过 [MAX_INTERVALS]；整批拒绝，不截断前缀。 */
        data class OverQuota(
            val count: Int,
            val limit: Int,
        ) : Verdict

        /** 裁决成功：不重叠着色段序列 + 冲突留痕序列。 */
        data class Resolved(
            val segments: List<ColoredSegment>,
            val traces: List<CoverageTrace>,
        ) : Verdict
    }

    /** 扫线产生的原子单元格 [l, r)，winner 为该格胜方的原始下标。 */
    private data class Cell(val l: Int, val r: Int, val winner: Int)

    /**
     * 裁决一批同章高亮区间。纯函数：同输入两次结果一致；输出段按 start 升序且互不相交。
     *
     * 校验顺序固定为：空表 → 超量 → 几何非法 → 越界 → 未知类型；首个失败即返回，
     * 原始下标随对应状态带出。顺序写死是为了同输入两次裁决走同一失败分支，保证确定性。
     *
     * @param intervals 原始区间列表，下标即留痕序号
     * @param chapterLength 当前章正文字符数；区间 end 不得超过它
     */
    fun resolve(intervals: List<HighlightInput>, chapterLength: Int): Verdict {
        if (intervals.isEmpty()) return Verdict.Empty
        if (intervals.size > MAX_INTERVALS) return Verdict.OverQuota(intervals.size, MAX_INTERVALS)

        intervals.forEachIndexed { i, inp ->
            if (inp.start < 0 || inp.end <= inp.start) {
                return Verdict.InvalidInterval(i, inp.start, inp.end, inp.mark)
            }
            if (inp.start > chapterLength || inp.end > chapterLength) {
                return Verdict.OutOfBounds(i, inp.start, inp.end, chapterLength)
            }
            if (HighlightMark.fromName(inp.mark) == null) {
                return Verdict.UnknownMarkType(i, inp.mark)
            }
        }

        val marks = intervals.map { HighlightMark.fromName(it.mark)!! }
        val cells = sweep(intervals, marks)
        val segments = mergeWinnerCells(cells, marks)
        val traces = buildTraces(intervals, marks, cells)
        return Verdict.Resolved(segments, traces)
    }

    /**
     * 扫线切格：取全部端点排序，相邻断点间成一个原子格；每格胜方为覆盖它的区间里
     * 优先级最高者，同优先级按下标小者。断点之外的空隙不产格。
     */
    private fun sweep(intervals: List<HighlightInput>, marks: List<HighlightMark>): List<Cell> {
        val points = sortedSetOf<Int>()
        intervals.forEach {
            points.add(it.start)
            points.add(it.end)
        }
        val pts = points.toList()
        val cells = mutableListOf<Cell>()
        for (k in 0 until pts.size - 1) {
            val l = pts[k]
            val r = pts[k + 1]
            val active = intervals.indices.filter { j ->
                intervals[j].start <= l && intervals[j].end >= r
            }
            if (active.isEmpty()) continue
            val winner = active.minWith(compareBy({ marks[it].ordinal }, { it }))
            cells.add(Cell(l, r, winner))
        }
        return cells
    }

    /**
     * 合并相邻同胜方的原子格：同一来源区间被切开的格子拼回整段；不同来源即便档位相同、
     * 边界相邻也保持两段（相邻不等于同段）。
     */
    private fun mergeWinnerCells(cells: List<Cell>, marks: List<HighlightMark>): List<ColoredSegment> {
        val segments = mutableListOf<ColoredSegment>()
        var head: Cell? = null
        for (c in cells) {
            val prev = head
            if (prev != null && prev.winner == c.winner && prev.r == c.l) {
                head = Cell(prev.l, c.r, c.winner)
            } else {
                if (prev != null) {
                    segments.add(ColoredSegment(prev.l, prev.r, marks[prev.winner]))
                }
                head = c
            }
        }
        head?.let { segments.add(ColoredSegment(it.l, it.r, marks[it.winner])) }
        return segments
    }

    /**
     * 汇总败方留痕：被胜方覆盖过格子的区间入痕；存在几何上严格包住它的外层区间记
     * [TraceRelation.CONTAINED_INNER]，否则记 [TraceRelation.PARTIALLY_OVERWRITTEN]。
     * 留痕按原始下标升序，保证输出确定性。
     */
    private fun buildTraces(
        intervals: List<HighlightInput>,
        marks: List<HighlightMark>,
        cells: List<Cell>,
    ): List<CoverageTrace> {
        val traces = mutableListOf<CoverageTrace>()
        for (i in intervals.indices) {
            val mine = intervals[i]
            val coveredCells = cells.filter { cell ->
                mine.start <= cell.l && mine.end >= cell.r && cell.winner != i
            }
            if (coveredCells.isEmpty()) continue
            val winnerMark = marks[coveredCells.first().winner]
            val outer = intervals.indices.firstOrNull { j ->
                j != i &&
                    intervals[j].start <= mine.start &&
                    intervals[j].end >= mine.end &&
                    (intervals[j].start < mine.start || intervals[j].end > mine.end)
            }
            val relation = if (outer != null) {
                TraceRelation.CONTAINED_INNER
            } else {
                TraceRelation.PARTIALLY_OVERWRITTEN
            }
            traces.add(
                CoverageTrace(
                    sourceIndex = i,
                    start = mine.start,
                    end = mine.end,
                    loserMark = marks[i],
                    winnerMark = winnerMark,
                    relation = relation,
                ),
            )
        }
        return traces.sortedBy { it.sourceIndex }
    }
}
