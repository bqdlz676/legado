package io.legado.app.core.text.layout.range

/**
 * 区间合并：相邻相接与互相交叠的区间并成一条；完全重合的重复区间去重。
 *
 * 〔合并口径〕按 start 升序后逐条右扫：与末条交叠（次首早于末尾）或相邻（首尾锚点
 * 相接，或同行末位偏移 +1 == 次首偏移）即并入，末条终点抬到较晚端；每并入一条记一次
 * [RangeStats.merged]。跨行相邻需行长表判定，交叠口径已兜住真正压字的情形。
 *
 * 〔重复口径〕起止锚点全等视为重复：只保留首条，重复条数记 [RangeStats.duplicate]。
 *
 * 〔边界〕空输入标 [RangeStats.empty] 返空表；输入数超可注入上限（默认 [DEFAULT_CAP]）
 * 标 [RangeStats.overCap] 但仍合并完，不因超限截断。合并结果恒按 start 升序。
 */
object Merge {

    /** 默认输入条数上限；超限只留痕，不截断。 */
    const val DEFAULT_CAP = 5000

    /**
     * @param ranges 待合并区间；invalid 区间不计入合并结果，只记账。
     * @param cap 输入条数上限；超过只标 overCap，照常合并。
     * @param stats 可选计数句柄；空、超限、无效、反向、点选、并入、重复各口径在此记账。
     */
    fun merge(
        ranges: List<Range>,
        cap: Int = DEFAULT_CAP,
        stats: RangeStats? = null,
    ): List<Range> {
        stats?.recordInputRanges(ranges.size)

        if (ranges.isEmpty()) {
            stats?.recordEmpty()
            stats?.recordMergedRanges(0)
            return emptyList()
        }
        if (ranges.size > cap) stats?.recordOverCap()

        val valid = mutableListOf<Range>()
        for (raw in ranges) {
            // 入参 Range 已在构造时归一化并留痕（reversed / collapsed）；此处不再二次 Range.of，
            // 否则反向选的 reversed 标记会被重新归一化抹掉。
            val r = raw
            when {
                r.invalid -> stats?.recordInvalid()
                else -> {
                    if (r.reversed) stats?.recordReversed()
                    if (r.collapsed) stats?.recordCollapsed()
                    valid += r
                }
            }
        }

        valid.sortWith { a, b ->
            val byStart = a.start.compareTo(b.start)
            if (byStart != 0) byStart else a.end.compareTo(b.end)
        }

        val out = mutableListOf<Range>()
        for (r in valid) {
            val last = out.lastOrNull()
            when {
                last == null -> out += r
                equalAnchors(last, r) -> stats?.recordDuplicate()
                adjacent(last, r) || overlaps(last, r) -> {
                    val lo = if (last.start.before(r.start)) last.start else r.start
                    val hi = if (last.end.after(r.end)) last.end else r.end
                    out[out.lastIndex] = Range.of(lo, hi)
                    stats?.recordMerged()
                }
                else -> out += r
            }
        }

        stats?.recordMergedRanges(out.size)
        return out
    }

    /** 起止锚点全等：重复区间。 */
    private fun equalAnchors(a: Range, b: Range): Boolean =
        a.start.equal(b.start) && a.end.equal(b.end)

    /** 半开交叠：次首严格早于末尾即压字；首尾同点不算交叠。 */
    private fun overlaps(a: Range, b: Range): Boolean = b.start.before(a.end)

    /** 相邻：首尾锚点相接，或同行末位偏移 +1 == 次首偏移（闭区间相邻口径）。 */
    private fun adjacent(a: Range, b: Range): Boolean {
        if (a.end.equal(b.start)) return true
        return a.end.chapterIndex == b.start.chapterIndex &&
            a.end.lineIndex == b.start.lineIndex &&
            a.end.charOffset + 1 == b.start.charOffset
    }
}
