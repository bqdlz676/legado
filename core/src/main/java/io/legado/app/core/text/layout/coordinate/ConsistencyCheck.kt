package io.legado.app.core.text.layout.coordinate

/**
 * 跨包坐标系自洽检查：分页 / 对齐 / 注等三组来源各出一份映射，
 * 核对同一字在各来源的三段式一致、区间不重叠不丢字、总字数守恒。
 *
 * 本层只出 [Issue] 清单与 [Report.ok] 结论，不回改任何来源；段长表与映射均由调用方注入。
 * 区间一律半开：首尾相接不算重叠也不算丢字。
 */
object ConsistencyCheck {

    /** 问题类别：段式不一致 / 区间重叠 / 区间丢字 / 总字数不守恒 / 锚点越界。 */
    enum class Kind { SEGMENT_MISMATCH, OVERLAP, GAP, TOTAL_MISMATCH, OUT_OF_RANGE }

    /** 一条自洽问题：类别、来源名、可回源的明细描述。 */
    data class Issue(val kind: Kind, val source: String, val detail: String)

    /** 一条锚点映射：ref 为页号 / 行号 / 注号等来源内标识，ordinal 为该来源记的字坐标。 */
    data class AnchorEntry(val ref: String, val ordinal: Ordinal)

    /** 一组来自同一包的映射：锚点清单 + 区间清单（纯锚点来源区间可空）。 */
    data class SourceMapping(
        val name: String,
        val anchors: List<AnchorEntry> = emptyList(),
        val spans: List<SpanRange> = emptyList(),
    )

    /** 一趟检查结论：问题清单、核对条目数、是否全部自洽。 */
    data class Report(
        val issues: List<Issue>,
        val checkedItems: Int,
        val ok: Boolean,
    )

    /**
     * 跑三组来源对账；[stats] 可选，传入时回放核对条目数与问题数。
     * 任一条锚点越界、任两源同址段式不符、任一区间重叠或丢字、并集字数不等于段长表总数，
     * 都记一条问题；结论 [Report.ok] 仅当问题清单为空。
     */
    fun check(
        sources: List<SourceMapping>,
        segmentTable: SegmentTable,
        stats: CoordinateStats? = null,
    ): Report {
        val issues = ArrayList<Issue>()
        var items = 0

        // 锚点对账：先越界检出，再按同一 ref、同一全局序两个口径交叉比对段式。
        val byRef = HashMap<String, Pair<String, Ordinal>>()
        val byGlobal = HashMap<Int, Pair<String, Ordinal>>()
        for (src in sources) {
            for (a in src.anchors) {
                items += 1
                val norm = a.ordinal.normalized(segmentTable)
                if (norm.clamped) {
                    issues += Issue(
                        Kind.OUT_OF_RANGE,
                        src.name,
                        "锚点 ${a.ref} 越界，已钳制到 $norm",
                    )
                    continue
                }
                val g = norm.toGlobal(segmentTable)

                val prevRef = byRef[a.ref]
                if (prevRef != null && prevRef.second != norm) {
                    issues += Issue(
                        Kind.SEGMENT_MISMATCH,
                        src.name,
                        "ref ${a.ref}：${prevRef.first} 记 ${prevRef.second}，${src.name} 记 $norm",
                    )
                } else {
                    byRef[a.ref] = src.name to norm
                }

                val prevGlobal = byGlobal[g]
                if (prevGlobal != null && prevGlobal.second != norm) {
                    issues += Issue(
                        Kind.SEGMENT_MISMATCH,
                        src.name,
                        "全局 $g：${prevGlobal.first} 记 ${prevGlobal.second}，${src.name} 记 $norm",
                    )
                } else {
                    byGlobal[g] = src.name to norm
                }
            }
        }

        // 区间对账：各来源内部按起点排序，逐对查重叠与丢字。
        for (src in sources) {
            val sorted = src.spans.sortedBy { it.start.toGlobal(segmentTable) }
            items += sorted.size
            for (i in 1 until sorted.size) {
                val prev = sorted[i - 1]
                val cur = sorted[i]
                val prevEnd = prev.end.toGlobal(segmentTable)
                val curStart = cur.start.toGlobal(segmentTable)
                val curEnd = cur.end.toGlobal(segmentTable)
                when {
                    curStart < prevEnd -> issues += Issue(
                        Kind.OVERLAP,
                        src.name,
                        "区间 [$prev] 与 [$cur] 在全局 [$curStart,$prevEnd) 重叠",
                    )
                    curStart > prevEnd -> issues += Issue(
                        Kind.GAP,
                        src.name,
                        "区间 [$prev] 与 [$cur] 之间丢字 [$prevEnd,$curStart)",
                    )
                }
                if (curEnd < curStart) {
                    issues += Issue(
                        Kind.OVERLAP,
                        src.name,
                        "区间 [$cur] 起止颠倒未换位，尾字早于首字",
                    )
                }
            }
        }

        // 总字数守恒：全部区间并集字数必须等于段长表总字数；纯锚点来源不参与守恒对账。
        if (sources.any { it.spans.isNotEmpty() }) {
            val pairs = sources
                .flatMap { it.spans }
                .map { it.start.toGlobal(segmentTable) to it.end.toGlobal(segmentTable) }
                .sortedBy { it.first }
            var covered = 0
            var curEnd = -1
            for ((s, e) in pairs) {
                if (s > curEnd) {
                    covered += e - s
                    curEnd = e
                } else if (e > curEnd) {
                    covered += e - curEnd
                    curEnd = e
                }
            }
            if (covered != segmentTable.totalChars) {
                issues += Issue(
                    Kind.TOTAL_MISMATCH,
                    "all",
                    "区间并集覆盖 $covered 字，段长表总字数 ${segmentTable.totalChars}",
                )
            }
        }

        stats?.let {
            it.recordCheck(items)
            it.recordIssues(issues.size)
        }
        return Report(issues = issues, checkedItems = items, ok = issues.isEmpty())
    }
}
