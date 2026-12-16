package io.legado.app.core.text.layout.inline

/**
 * 一行切片后的一个片段（不可变）。
 *
 * @property source 切出本片段的原元素；占位片段与原元素同区间，正文片段是其子区间。
 * @property sliceOrdinal 片段在整行切片序列中的序号（0 起）。
 * @property text 正文片段文字；占位片段为空串。
 * @property startOrdinal 片段覆盖起点（含）。
 * @property endOrdinal 片段覆盖终点（不含）。
 * @property rows 片段占行数；正文 1，占位取元素自身行数。
 */
data class InlineSlice(
    val source: InlineItem,
    val sliceOrdinal: Int,
    val text: String,
    val startOrdinal: Int,
    val endOrdinal: Int,
    val rows: Int,
) {

    /** 片段分类，随源元素走；续接与统计按此归桶。 */
    val kind: InlineKind get() = source.kind

    /** 片段覆盖槽数（半开区间长）。 */
    val length: Int get() = endOrdinal - startOrdinal
}

/**
 * 覆盖校验结果：切片区间并集必须等于整行序号区间 [0, lineLength)，不丢字、不重字。
 *
 * @property lineLength 整行序号总长（原文条数）。
 * @property coveredCount 被片段覆盖的槽数（按重复计次；无重叠时应等于 lineLength）。
 * @property gaps 未被任何片段覆盖的序号区间；空表即无漏字。
 * @property overlaps 被两个及以上片段重复覆盖的序号区间；空表即无重字。
 */
data class CoverageCheck(
    val lineLength: Int,
    val coveredCount: Int,
    val gaps: List<IntRange>,
    val overlaps: List<IntRange>,
) {

    /** 校验通过：无缺口、无重叠、覆盖槽数等于整行长度。任一不满足即不通过。 */
    val valid: Boolean
        get() = gaps.isEmpty() && overlaps.isEmpty() && coveredCount == lineLength
}

/**
 * 切片产物：片段序列 + 覆盖校验结果。纯快照，入参改动不回流。
 */
data class SliceResult(
    val slices: List<InlineSlice>,
    val coverage: CoverageCheck,
)

/**
 * 行内切片段器：把一行元素按字宽切成片段序列，并做全行覆盖对账。
 *
 * 〔切片口径〕
 * 1. 正文串按字宽累计：逐字加入当前片段，下一字加入后累计宽超过行宽则另起一片；
 *    超宽部分留在下一片，直到正文排尽。单字本身超宽仍单独成片，不在单字内死循环。
 * 2. 占位（图 / 表 / 注锚 / 空白 / 分隔线）整块成片，不切内部。
 * 3. 切片区间做覆盖校验：并集应等于 [0, lineLength)；缺口与重叠都记入结果，
 *    不静默吞掉，交给统计层计数上报。
 */
object InlineSlicer {

    /**
     * 切分一行元素序列。
     *
     * @param items 行内元素序列；须按原文序排列，区间首尾相接。
     * @param lineLength 整行序号总长；与元素区间上界对账用。
     * @param lineWidth 行宽容量（字宽单位）；非正按 1 兜底，不除零。
     * @param charWidth 单字宽探针；默认每字 1 单位，宽字 / 窄字折算归度量层。
     */
    fun slice(
        items: List<InlineItem>,
        lineLength: Int,
        lineWidth: Int,
        charWidth: (Char) -> Int = { 1 },
    ): SliceResult {
        val capacity = lineWidth.coerceAtLeast(1)
        val slices = ArrayList<InlineSlice>()

        for (item in items) {
            if (item.kind == InlineKind.BODY) {
                slices += sliceBody(item, capacity, charWidth, slices.size)
            } else {
                slices += InlineSlice(
                    source = item,
                    sliceOrdinal = slices.size,
                    text = "",
                    startOrdinal = item.startOrdinal,
                    endOrdinal = item.endOrdinal,
                    rows = item.rows,
                )
            }
        }

        val coverage = checkCoverage(slices, lineLength)
        return SliceResult(slices, coverage)
    }

    /**
     * 正文串按累计宽切片。
     *
     * 为什么超宽先封口再加字：当前片已非空时再塞超宽字会突破行宽；封口另起一片，
     * 既保上一片不溢出，又让超宽字独占下一片，后续字再接回。
     */
    private fun sliceBody(
        item: InlineItem,
        capacity: Int,
        charWidth: (Char) -> Int,
        firstOrdinal: Int,
    ): List<InlineSlice> {
        val out = ArrayList<InlineSlice>()
        var cursor = 0
        var width = 0
        var segStart = 0
        val text = item.text

        for (index in text.indices) {
            val charW = charWidth(text[index]).coerceAtLeast(0)
            if (width > 0 && width + charW > capacity) {
                out += buildBodySlice(item, text, segStart, cursor, firstOrdinal + out.size)
                segStart = index
                width = 0
            }
            width += charW
            cursor = index + 1
        }
        if (segStart < text.length) {
            out += buildBodySlice(item, text, segStart, cursor, firstOrdinal + out.size)
        }
        return out
    }

    private fun buildBodySlice(
        item: InlineItem,
        text: String,
        segStart: Int,
        segEnd: Int,
        sliceOrdinal: Int,
    ): InlineSlice {
        val offset = item.startOrdinal
        return InlineSlice(
            source = item,
            sliceOrdinal = sliceOrdinal,
            text = text.substring(segStart, segEnd),
            startOrdinal = offset + segStart,
            endOrdinal = offset + segEnd,
            rows = 1,
        )
    }

    /**
     * 覆盖对账：逐槽计数，压缩成缺口 / 重叠区间。
     *
     * 为什么按槽计数而不是只比首尾：首尾相接的两段在端点相接处看似无重叠，
     * 但中间漏一段从首尾根本看不出来；逐槽标记才能同时抓漏字与重字。
     */
    private fun checkCoverage(slices: List<InlineSlice>, lineLength: Int): CoverageCheck {
        val marks = IntArray(lineLength.coerceAtLeast(0))
        var coveredCount = 0
        for (slice in slices) {
            for (ordinal in slice.startOrdinal until slice.endOrdinal) {
                if (ordinal in marks.indices) marks[ordinal] += 1
            }
            coveredCount += slice.length
        }

        val gaps = compress(marks) { it == 0 }
        val overlaps = compress(marks) { it >= 2 }
        return CoverageCheck(
            lineLength = lineLength,
            coveredCount = coveredCount,
            gaps = gaps,
            overlaps = overlaps,
        )
    }

    /** 把满足谓词的连续下标压缩成区间列表；空序列返回空表。 */
    private fun compress(marks: IntArray, predicate: (Int) -> Boolean): List<IntRange> {
        val ranges = ArrayList<IntRange>()
        var start = -1
        for (index in marks.indices) {
            val hit = predicate(marks[index])
            if (hit && start < 0) start = index
            if (!hit && start >= 0) {
                ranges += start until index
                start = -1
            }
        }
        if (start >= 0) ranges += start until marks.size
        return ranges
    }
}
