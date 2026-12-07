package io.legado.app.core.annotfold.rangespan

/**
 * 归并产出：归一后的同章段清单 + 统计留痕。
 *
 * @param spans 输出段，按章序、起点、终点、noteId 升序（确定性排序，同输入两次调用逐字一致）
 * @param report 处置统计与留痕
 */
data class FoldSpanOutcome(
    val spans: List<FoldSpan>,
    val report: FoldSpanReport,
)

/**
 * 折叠区间归并纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：折叠批注在同一章内多段重叠 / 相接 / 包含时，展示层只需一份去重后的
 * 覆盖区间；「哪些并、哪些剔内层、哪些钳」是给定段清单后的纯规则计算，不读时钟、
 * 不读全局状态、不持有视图状态。持久化、回显、交互归接线层，本件只出归并后区间与留痕。
 *
 * 〔口径冻结〕
 * - 区间半开 [start, end)；跨章段互不相交，绝不跨章归并。
 * - 逆序（start > end）先交换归一，并记 reversedNormalized；章序 < 0 判脏，剔除留痕。
 * - 零长（end == start）剔除留痕，不参与归并。
 * - 包含关系：一段完整包住另一段时只保外层，内层剔除留痕（由 [SpanPolicy.dropContained] 开关）。
 * - 相接是否并入由 [SpanPolicy.joinAdjacent] 决定：并入口径 next.start <= cursor.end，
 *   仅重叠口径 next.start < cursor.end。
 * - 归并段 noteId：保留当前段首个非空 id；双方皆空留空。
 */
object FoldSpanMerger {

    /**
     * 归并入口：归一 → 剔零长 → 章内排序 → 贪心归并（包含剔内层 / 相接重叠并段）→ 全局排序。
     *
     * @param spans 入参段清单；空表出空结果，不抛运行时异常
     * @param policy 归并口径策略；缺省走 [SpanPolicy.defaultPolicy]
     */
    fun merge(
        spans: List<FoldSpan>,
        policy: SpanPolicy = SpanPolicy.defaultPolicy(),
    ): FoldSpanOutcome {
        val traces = mutableListOf<SpanTrace>()
        var adjacentMerged = 0
        var innerDropped = 0
        var zeroLength = 0
        var reversed = 0
        var invalidChapter = 0

        val normalized = mutableListOf<FoldSpan>()
        for (raw in spans) {
            // 脏章序：章节序号 < 0 无对应正文，剔除留痕，不参与后续任何计算。
            if (raw.chapterIndex < 0) {
                invalidChapter++
                traces += SpanTrace(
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
                traces += SpanTrace(
                    raw.chapterIndex, raw.start, raw.end, raw.noteId,
                    "逆序区间已交换归一",
                )
            }

            // 零长剔除：归一后不覆盖任何字，留痕后不进归并队列。
            if (end <= start) {
                zeroLength++
                traces += SpanTrace(
                    raw.chapterIndex, start, end, raw.noteId,
                    "零长区间剔除留痕",
                )
                continue
            }
            normalized += FoldSpan(raw.chapterIndex, start, end, raw.noteId)
        }

        // 同章归并：按章分组后章内贪心归并；跨章绝不并段。
        val byChapter = normalized.groupBy { it.chapterIndex }
        val merged = mutableListOf<FoldSpan>()
        byChapter.forEach { (_, chapterSpans) ->
            val sorted = chapterSpans.sortedWith(
                compareBy({ it.start }, { it.end }, { it.noteId }),
            )
            var cursor: FoldSpan? = null
            for (seg in sorted) {
                val cur = cursor
                if (cur == null) {
                    cursor = seg
                    continue
                }

                // 包含判定：半开口径下，内层起点不早于外层、终点不晚于外层即被包住。
                val segInsideCursor = cur.start <= seg.start && seg.end <= cur.end
                val cursorInsideSeg = seg.start <= cur.start && cur.end <= seg.end

                if (policy.dropContained && segInsideCursor) {
                    // 后段被当前光标段完整包住：内层剔除，外层光标不动。
                    innerDropped++
                    traces += SpanTrace(
                        seg.chapterIndex, seg.start, seg.end, seg.noteId,
                        "内层区间被外层包含，只保外层",
                    )
                    continue
                }
                if (policy.dropContained && cursorInsideSeg) {
                    // 当前光标被后段完整包住：旧光标作内层剔除，后段升为新外层。
                    innerDropped++
                    traces += SpanTrace(
                        cur.chapterIndex, cur.start, cur.end, cur.noteId,
                        "旧光标被后段包含，外层让位后段",
                    )
                    cursor = seg
                    continue
                }

                // 相接并入：seg.start <= cur.end；仅真重叠：seg.start < cur.end。
                val touches = if (policy.joinAdjacent) seg.start <= cur.end else seg.start < cur.end
                if (touches) {
                    adjacentMerged++
                    val mergedId = if (cur.noteId.isNotEmpty()) cur.noteId else seg.noteId
                    cursor = FoldSpan(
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
        val report = FoldSpanReport(
            inputCount = spans.size,
            outputCount = output.size,
            adjacentMerged = adjacentMerged,
            innerDropped = innerDropped,
            zeroLengthDropped = zeroLength,
            reversedNormalized = reversed,
            invalidChapterDropped = invalidChapter,
            traces = traces,
        )
        return FoldSpanOutcome(output, report)
    }
}
