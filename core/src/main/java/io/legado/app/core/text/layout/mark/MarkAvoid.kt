package io.legado.app.core.text.layout.mark

/**
 * 避让裁决结果：一个字位上标记去留的逐条记录；保留位交给落位层出几何，未保留位留痕对账。
 *
 * 〔为什么未保留也要留记录〕错标专名是本层最严重的事故：跳过、顺延、上移都必须可回查，
 * 统计与验收要能逐条对上「哪个词的哪个字位被让了、让给谁」，不能静默丢标记。
 *
 * @property spanId 所属区间编号。
 * @property kind 标记种类；顺延与跳过都不改种类，避免串色。
 * @property ordinal 裁决字位序。
 * @property kept 是否保留落位；false 时不进几何，仅留避让记录。
 * @property skippedPunct 是否因标点位 / 排版缺字位而跳过。
 * @property rubyShifted 是否落在注音 / 小字行，落位时上移半行。
 * @property overlapped 是否因重叠被高优先级挤走（原冲突位留痕，计入重叠次数）。
 * @property relief 是否为重叠顺延的目标落点；与 [overlapped] 互斥，不重复计冲突次数。
 * @property delayedTo 顺延目标字位序；未顺延或段内无空位时为 null。
 */
data class AvoidCell(
    val spanId: Int,
    val kind: MarkKind,
    val ordinal: Int,
    val kept: Boolean,
    val skippedPunct: Boolean,
    val rubyShifted: Boolean,
    val overlapped: Boolean,
    val relief: Boolean,
    val delayedTo: Int?,
)

/**
 * 一批避让裁决：逐条记录 + 保留位清单 + 三类避让计数。
 *
 * @property cells 全部裁决记录（含未保留），按区间、字位序排列。
 * @property kept 保留落位子集；落位层只消费这份。
 * @property skippedPunctCount 标点 / 缺字位跳过条数。
 * @property rubyShiftedCount 注音行上移半线条数。
 * @property overlappedCount 重叠被顺延条数（只数原冲突位，不含顺延落点）。
 */
data class AvoidReport(
    val cells: List<AvoidCell>,
    val kept: List<AvoidCell>,
    val skippedPunctCount: Int,
    val rubyShiftedCount: Int,
    val overlappedCount: Int,
) {

    companion object {
        /** 空裁决：全空、计数全零；空区间 / 空帧直返，避免 0 被误读成有标记。 */
        val Empty: AvoidReport =
            AvoidReport(emptyList(), emptyList(), skippedPunctCount = 0, rubyShiftedCount = 0, overlappedCount = 0)
    }
}

/**
 * 避让器：标点跳过、注音行上移、重叠按优先级顺延；不绘制、不算几何。
 *
 * 〔优先级口径〕书名单行最高，同一字位被争用时书名双线保留，其余种类顺延到段内下一个
 * 空闲非标点字位；其余四类之间给稳定兜底次序（人名 > 地名 > 着重点 > 圈点），规格未点名，
 * 调整次序只改 [rank]，不改裁决结构。
 *
 * 〔为什么顺延不跨行〕段是单行单页内的最小单位，跨段续排归切段层；避让只在本段内找空位，
 * 段内无空位则丢弃本字位并留 overlapped 记录，不把标记甩到下一行造成错位。
 */
object MarkAvoid {

    /** 重叠优先级排序键：数值越小越优先；书名双线恒为 0。 */
    private fun rank(kind: MarkKind): Int = when (kind) {
        MarkKind.BOOK_DOUBLE -> 0
        MarkKind.PERSON_LINE -> 1
        MarkKind.PLACE_WAVE -> 2
        MarkKind.DOT -> 3
        MarkKind.RING -> 4
    }

    /**
     * 批量裁决。
     *
     * @param segments 切段器产出的段序列。
     * @param frames 已排行 / 页帧，供字位回查与注音标记读取。
     */
    fun resolve(segments: List<MarkSegment>, frames: List<LineFrame>): AvoidReport {
        if (segments.isEmpty() || frames.isEmpty()) return AvoidReport.Empty

        val cellByOrdinal = frames.flatMap { it.cells }.associateBy { it.ordinal }
        val occupied = mutableSetOf<Int>()
        val relieved = mutableSetOf<Pair<Int, Int>>()
        val records = mutableListOf<AvoidCell>()

        // 先按字位序分组争用；同一位上多条标记才进优先级裁决。
        val byOrdinal = segments.flatMap { seg ->
            (seg.startOrdinal until seg.endOrdinal).map { ordinal -> seg to ordinal }
        }.groupBy { it.second }

        for (ordinal in byOrdinal.toSortedMap().keys) {
            val contenders = byOrdinal.getValue(ordinal)
            val cell = cellByOrdinal[ordinal]
            // 已作为顺延目标位入账的候选，不再回争本位，也不另记标点跳过留痕。
            val active = contenders.filter { (seg, o) -> seg.spanId to o !in relieved }
            val usable = active.filter { (seg, o) ->
                val c = cellByOrdinal[o]
                c != null && !c.isPunct
            }

            // 全部候选已是顺延落点：本位无新裁决，直接收口。
            if (active.isEmpty()) continue

            // 标点 / 缺字位：逐条跳过，不参与争用；线长不计这些位。
            if (usable.isEmpty()) {
                for ((seg, o) in active) {
                    records += AvoidCell(
                        spanId = seg.spanId, kind = seg.kind, ordinal = o,
                        kept = false, skippedPunct = true, rubyShifted = false,
                        overlapped = false, relief = false, delayedTo = null,
                    )
                }
                continue
            }

            // 优先级排序：高位在前；同位次按区间编号稳定排序，避免裁决随入参序漂移。
            val ordered = usable.sortedWith(compareBy({ rank(it.first.kind) }, { it.first.spanId }))

            for ((index, contender) in ordered.withIndex()) {
                val (seg, o) = contender
                if (index == 0) {
                    // 胜出位：注音 / 小字行打 rubyShifted，几何上移半行由落位层执行。
                    val ruby = cell?.rubySmall == true
                    records += AvoidCell(
                        spanId = seg.spanId, kind = seg.kind, ordinal = o,
                        kept = true, skippedPunct = false, rubyShifted = ruby,
                        overlapped = false, relief = false, delayedTo = null,
                    )
                    occupied += o
                } else {
                    // 落选：段内向后顺延到第一个空闲非标点位；找不到则丢弃留痕。
                    val relief = findRelief(seg, occupied, cellByOrdinal)
                    records += AvoidCell(
                        spanId = seg.spanId, kind = seg.kind, ordinal = o,
                        kept = false, skippedPunct = false, rubyShifted = false,
                        overlapped = true, relief = false, delayedTo = relief,
                    )
                    if (relief != null) {
                        // 顺延目标位另立一条保留记录，几何挂到 relief 字身上；原冲突位只留痕。
                        val reliefCell = cellByOrdinal.getValue(relief)
                        records += AvoidCell(
                            spanId = seg.spanId, kind = seg.kind, ordinal = relief,
                            kept = true, skippedPunct = false,
                            rubyShifted = reliefCell.rubySmall,
                            overlapped = false, relief = true, delayedTo = null,
                        )
                        occupied += relief
                        relieved += seg.spanId to relief
                    }
                }
            }
        }

        val kept = records.filter { it.kept }
        return AvoidReport(
            cells = records,
            kept = kept,
            skippedPunctCount = records.count { it.skippedPunct },
            rubyShiftedCount = records.count { it.rubyShifted },
            overlappedCount = records.count { it.overlapped },
        )
    }

    /** 段内向后找第一个空闲、非标点、存在的字位；找不到返回 null。 */
    private fun findRelief(
        seg: MarkSegment,
        occupied: Set<Int>,
        cellByOrdinal: Map<Int, GlyphCell>,
    ): Int? {
        for (o in seg.startOrdinal until seg.endOrdinal) {
            val c = cellByOrdinal[o] ?: continue
            if (c.isPunct || occupied.contains(o)) continue
            return o
        }
        return null
    }
}
