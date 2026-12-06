package io.legado.app.core.annotate.ranges.merge

/**
 * 合并产出：归一后的同章段清单 + 统计留痕。
 *
 * @param segments 输出段，按章序、起点、终点、noteId 升序（确定性排序，同输入两次调用逐字一致）
 * @param report 处置统计与留痕
 */
data class RangeMergeOutcome(
    val segments: List<RangeSegment>,
    val report: MergeReport,
)

/**
 * 同章内半开区间合并纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：高亮批注在同一章内多段重叠 / 相接时，展示层只需一份去重后的覆盖区间；
 * 「哪些并、哪些剔、哪些钳」是给定段清单与章长后的纯规则计算，不读时钟、不读全局状态、
 * 不持有视图状态。持久化、回显、交互归接线层，本件只出合并后的区间与留痕。
 *
 * 〔口径冻结〕
 * - 区间半开 [start, end)；跨章段互不相交，绝不跨章合并。
 * - 逆序（start > end）先交换归一，并记 reversedNormalized；章序 < 0 判脏，剔除留痕。
 * - 越界钳制：start < 0 钳到 0，end > 章长钳到章长；章长未知不裁尾；钳后零长则剔除留痕。
 * - 零长（end == start）剔除留痕，不参与合并。
 * - 相接是否并入由 [MergePolicy.joinAdjacent] 决定：并入口径 next.start <= cursor.end，
 *   仅重叠口径 next.start < cursor.end。
 * - 合并段 noteId：保留当前段首个非空 id；双方皆空留空。
 */
object RangeMerger {

    /**
     * 合并入口：归一 → 钳制 → 剔零长 → 章内排序 → 贪心合并 → 全局排序。
     *
     * @param segments 入参段清单；空表出空结果，不抛运行时异常
     * @param policy 合并口径策略；缺省走 [MergePolicy.defaultPolicy]
     */
    fun merge(
        segments: List<RangeSegment>,
        policy: MergePolicy = MergePolicy.defaultPolicy(),
    ): RangeMergeOutcome {
        val traces = mutableListOf<RangeMergeTrace>()
        var zeroLength = 0
        var clamped = 0
        var reversed = 0
        var invalidChapter = 0

        val normalized = mutableListOf<RangeSegment>()
        for (raw in segments) {
            // 脏章序：章节序号 < 0 无对应正文，剔除留痕，不参与后续任何计算。
            if (raw.chapterIndex < 0) {
                invalidChapter++
                traces += RangeMergeTrace(
                    raw.chapterIndex, raw.start, raw.end, raw.noteId,
                    "章节序号越界（<0），剔除留痕",
                )
                continue
            }

            var start = raw.start
            var end = raw.end
            // 逆序归一：起点终点互换，保证后续区间计算方向一致；计数并留痕。
            if (start > end) {
                val swap = start
                start = end
                end = swap
                reversed++
                traces += RangeMergeTrace(
                    raw.chapterIndex, raw.start, raw.end, raw.noteId,
                    "逆序区间已交换归一",
                )
            }

            // 越界钳制：章长已知才钳到 [0, 章长)；章长未知只钳负起点，不凭空裁掉段尾。
            val chapterLength = if (policy.clampToChapter) policy.lengthOf(raw.chapterIndex) else null
            if (chapterLength != null) {
                val clampedStart = maxOf(0, start)
                val clampedEnd = minOf(chapterLength, end)
                if (clampedStart != start || clampedEnd != end) {
                    clamped++
                    traces += RangeMergeTrace(
                        raw.chapterIndex, raw.start, raw.end, raw.noteId,
                        "越界段钳到章长 [0, $chapterLength)",
                    )
                }
                start = clampedStart
                end = clampedEnd
            } else if (start < 0) {
                clamped++
                traces += RangeMergeTrace(
                    raw.chapterIndex, raw.start, raw.end, raw.noteId,
                    "负起点钳到 0（章长未知，终点未裁）",
                )
                start = 0
            }

            // 零长剔除：归一 / 钳制后不覆盖任何字，留痕后不进合并队列。
            if (end <= start) {
                zeroLength++
                traces += RangeMergeTrace(
                    raw.chapterIndex, start, end, raw.noteId,
                    "零长区间剔除留痕",
                )
                continue
            }
            normalized += RangeSegment(raw.chapterIndex, start, end, raw.noteId)
        }

        // 同章归并：按章分组后章内贪心合并；跨章绝不并段。
        val byChapter = normalized.groupBy { it.chapterIndex }
        val merged = mutableListOf<RangeSegment>()
        byChapter.forEach { (_, chapterSegments) ->
            val sorted = chapterSegments.sortedWith(
                compareBy({ it.start }, { it.end }, { it.noteId }),
            )
            var cursor: RangeSegment? = null
            for (seg in sorted) {
                val cur = cursor
                if (cur == null) {
                    cursor = seg
                    continue
                }
                // 相接并入：seg.start <= cur.end；仅真重叠：seg.start < cur.end。
                val touches = if (policy.joinAdjacent) seg.start <= cur.end else seg.start < cur.end
                if (touches) {
                    val mergedId = if (cur.noteId.isNotEmpty()) cur.noteId else seg.noteId
                    cursor = RangeSegment(
                        cur.chapterIndex, cur.start, maxOf(cur.end, seg.end), mergedId,
                    )
                } else {
                    merged += cur
                    cursor = seg
                }
            }
            cursor?.let { merged += it }
        }

        val output = merged.sortedWith(
            compareBy({ it.chapterIndex }, { it.start }, { it.end }, { it.noteId }),
        )
        val report = MergeReport(
            inputCount = segments.size,
            outputCount = output.size,
            zeroLengthDropped = zeroLength,
            clampedCount = clamped,
            reversedNormalized = reversed,
            invalidChapterDropped = invalidChapter,
            traces = traces,
        )
        return RangeMergeOutcome(output, report)
    }
}
