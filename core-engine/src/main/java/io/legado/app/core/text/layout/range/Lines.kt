package io.legado.app.core.text.layout.range

/**
 * 逐行片段：一条区间在某一章某一行内的字段 [from, to)；跨列时带所属列号。
 *
 * @property chapterIndex 所属章 0 基序号。
 * @property lineIndex 章内 0 基行号。
 * @property columnIndex 列号：竖排每列 [linesPerColumn] 行，列号 = 行号整除列行数；
 * 横排调用方按 linesPerColumn = 1 传入，列号即行号。
 * @property from 行内起始偏移（含）。
 * @property to 行内结束偏移（不含），越界时已钳到行末。
 * @property overEnd 尾偏移超出本行字数，已钳到行末（不许越界读下一行 / 下一章）。
 */
data class LineFragment(
    val chapterIndex: Int,
    val lineIndex: Int,
    val columnIndex: Int,
    val from: Int,
    val to: Int,
    val overEnd: Boolean = false,
) {
    /** 片段字数（半开差）；钳制后恒 ≥ 0。 */
    val length: Int get() = to - from
}

/**
 * 区间逐行拆分：把归一化区间切成一行一片的片段，按锚点先后排列，片段间不重叠。
 *
 * 〔列映射〕每行归属一列：columnIndex = lineIndex / linesPerColumn；
 * linesPerColumn < 1 按 1 兜底，除零不发生。
 *
 * 〔行长口径〕行字数由调用方经 [lineLength] 回灌：返回 -1 表示该行 / 该章不存在，
 * 拆分到此为止，不猜行长；本层不读资产、不绑排版行表。
 *
 * 〔越界钳制〕只检末片段尾偏移：raw to > 行字数时标 [LineFragment.overEnd] 并钳到行末；
 * 首片段起点超行末时同样钳到行末，片段长度归 0，不向后一行借字。
 */
object Lines {

    /**
     * @param rng 待拆区间；invalid 返回空表。
     * @param linesPerColumn 每列行数；<1 按 1 兜。
     * @param lineLength 回灌指定章行字数；-1 表示行不存在。
     * @param stats 可选计数句柄：overEnd 次数在此记账。
     */
    fun lines(
        rng: Range,
        linesPerColumn: Int,
        lineLength: (chapterIndex: Int, lineIndex: Int) -> Int,
        stats: RangeStats? = null,
    ): List<LineFragment> {
        if (rng.invalid) return emptyList()
        val perColumn = if (linesPerColumn < 1) 1 else linesPerColumn

        val start = rng.start
        val end = rng.end

        if (start.equal(end)) {
            // 点选：零长片段落在落点行；偏移超行末同样钳制留痕。
            val len = lineLength(start.chapterIndex, start.lineIndex)
            if (len < 0) return emptyList()
            val raw = start.charOffset
            val overEnd = raw > len
            if (overEnd) stats?.recordOverEnd()
            val clamped = raw.coerceIn(0, len)
            return listOf(fragment(start, perColumn, clamped, clamped, overEnd))
        }

        if (start.chapterIndex == end.chapterIndex && start.lineIndex == end.lineIndex) {
            val len = lineLength(start.chapterIndex, start.lineIndex)
            if (len < 0) return emptyList()
            val overEnd = end.charOffset > len
            if (overEnd) stats?.recordOverEnd()
            val from = start.charOffset.coerceIn(0, len)
            val to = end.charOffset.coerceIn(0, len)
            return assertNonOverlap(
                listOf(fragment(start, perColumn, from, to, overEnd)),
            )
        }

        // 跨章 / 跨行：首行取起点到行末，末行取行首到终点，中间整行铺开。
        val out = mutableListOf<LineFragment>()
        appendHead(out, start, perColumn, lineLength)
        appendMiddle(out, start, end, perColumn, lineLength)
        appendTail(out, end, perColumn, lineLength, stats)
        return assertNonOverlap(out)
    }

    private fun fragment(
        anchor: Anchor,
        perColumn: Int,
        from: Int,
        to: Int,
        overEnd: Boolean,
    ) = LineFragment(
        chapterIndex = anchor.chapterIndex,
        lineIndex = anchor.lineIndex,
        columnIndex = anchor.lineIndex.floorDiv(perColumn),
        from = from,
        to = to,
        overEnd = overEnd,
    )

    private fun appendHead(
        out: MutableList<LineFragment>,
        start: Anchor,
        perColumn: Int,
        lineLength: (Int, Int) -> Int,
    ) {
        val len = lineLength(start.chapterIndex, start.lineIndex)
        if (len < 0) return
        val from = start.charOffset.coerceIn(0, len)
        out += fragment(start, perColumn, from, len, overEnd = false)
    }

    private fun appendMiddle(
        out: MutableList<LineFragment>,
        start: Anchor,
        end: Anchor,
        perColumn: Int,
        lineLength: (Int, Int) -> Int,
    ) {
        var chapter = start.chapterIndex
        while (chapter <= end.chapterIndex) {
            val firstLine = if (chapter == start.chapterIndex) start.lineIndex + 1 else 0
            val lastLine = if (chapter == end.chapterIndex) end.lineIndex - 1 else Int.MAX_VALUE
            var line = firstLine
            while (line <= lastLine) {
                val len = lineLength(chapter, line)
                if (len < 0) break // 章内行号断档：停止下钻，不猜后续行
                if (len > 0) {
                    out += LineFragment(
                        chapterIndex = chapter,
                        lineIndex = line,
                        columnIndex = line.floorDiv(perColumn),
                        from = 0,
                        to = len,
                        overEnd = false,
                    )
                }
                line += 1
            }
            chapter += 1
        }
    }

    private fun appendTail(
        out: MutableList<LineFragment>,
        end: Anchor,
        perColumn: Int,
        lineLength: (Int, Int) -> Int,
        stats: RangeStats?,
    ) {
        val len = lineLength(end.chapterIndex, end.lineIndex)
        if (len < 0) return
        val overEnd = end.charOffset > len
        if (overEnd) stats?.recordOverEnd()
        val to = end.charOffset.coerceIn(0, len)
        out += fragment(end, perColumn, 0, to, overEnd)
    }

    /** 片段不重叠自检：同章同行后片 from 不得早于前片 to；跨章跨行按序排列。 */
    private fun assertNonOverlap(frags: List<LineFragment>): List<LineFragment> {
        for (i in 1 until frags.size) {
            val prev = frags[i - 1]
            val cur = frags[i]
            val ordered = prev.chapterIndex < cur.chapterIndex ||
                (prev.chapterIndex == cur.chapterIndex &&
                    (prev.lineIndex < cur.lineIndex ||
                        (prev.lineIndex == cur.lineIndex && prev.to <= cur.from)))
            require(ordered) { "line fragments overlap at line ${cur.lineIndex}" }
        }
        return frags
    }
}
