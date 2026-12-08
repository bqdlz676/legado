package io.legado.app.core.host.highlightmerge

import kotlin.math.max
import kotlin.math.min

/**
 * 高亮合并状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单主题：高亮合并）：
 * - 按段落归堆，段内按起点升序贪心；下一区间起点 <= 当前右界即并入，新左界取最小起点、
 *   新右界取最大止点（完全包含时取外层边界），标注数累加，来源 id 汇总；
 * - 段间区间永不并组；存在正间隙（next.start > 当前右界）即另起一段；
 * - 非法记录（id 空白 / 段落下标负 / 起点负 / 起点 >= 止点）丢弃并记 invalidCount；
 * - 四态：Ready / Degraded（有区间被并入他段）/ Empty（零有效高亮）/ Failed；Reset 清空。
 */
class HighlightmergeHost {

    /** 当前合并快照（不可变，外部只读）。 */
    var state: MergeState = MergeState(emptyList())
        private set

    /** 宿主显式状态。 */
    var stage: MergeStage = MergeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MergeVerdict = MergeVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: HighlightmergeStats = HighlightmergeStats.Empty
        private set

    /** 当前有效高亮（未合并前的归一化列表）。 */
    private var marks: List<HighlightMark> = emptyList()

    /**
     * 事件入口。
     * 每条事件先计入累计统计再分发，事件总数只增不清，便于回放整批高亮的处置轨迹。
     */
    fun dispatch(event: MergeEvent): MergeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is MergeEvent.DataReady -> onDataReady(event.list)
            is MergeEvent.DataMissing -> onDataMissing(event.reason)
            MergeEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(raw: List<HighlightMark>) {
        val valid = mutableListOf<HighlightMark>()
        var invalid = 0
        for (mark in raw) {
            if (!isValid(mark)) {
                invalid += 1
                continue
            }
            valid.add(mark)
        }
        val spans = merge(valid)
        marks = valid
        stats = stats.copy(
            invalidCount = stats.invalidCount + invalid,
            mergedSpanCount = stats.mergedSpanCount + spans.count { it.markCount >= 2 },
            absorbedCount = stats.absorbedCount + spans.sumOf { it.markCount - 1 },
            spanCount = stats.spanCount + spans.size,
        )
        when {
            valid.isEmpty() -> {
                stage = MergeStage.Empty
                lastMark = if (invalid > 0) MergeVerdict.INVALID else MergeVerdict.PLAIN
            }
            spans.any { it.markCount >= 2 } -> {
                stage = MergeStage.Degraded
                lastMark = MergeVerdict.MERGED
            }
            else -> {
                stage = MergeStage.Ready
                lastMark = if (invalid > 0) MergeVerdict.INVALID else MergeVerdict.PLAIN
            }
        }
        reason = null
        publish(spans)
    }

    private fun onReset() {
        marks = emptyList()
        stage = MergeStage.Empty
        lastMark = MergeVerdict.PLAIN
        reason = null
        publish(emptyList())
    }

    private fun onDataMissing(reason: String) {
        marks = emptyList()
        stage = MergeStage.Failed
        this.reason = reason
        lastMark = MergeVerdict.INVALID
        publish(emptyList())
    }

    /** 合法性：id 非空白、段落下标非负、起点非负且起点严格小于止点。 */
    private fun isValid(mark: HighlightMark): Boolean =
        mark.id.isNotBlank() &&
            mark.paragraphIndex >= 0 &&
            mark.start >= 0 &&
            mark.end > mark.start

    /** 主合并流程：按段归堆，段内按起点升序贪心并段。 */
    private fun merge(valid: List<HighlightMark>): List<MergedSpan> {
        val byParagraph = valid.groupBy { it.paragraphIndex }
        val spans = mutableListOf<MergedSpan>()
        for ((paragraph, paragraphMarks) in byParagraph) {
            val ordered = paragraphMarks.sortedWith(compareBy({ it.start }, { it.end }, { it.id }))
            var curStart = ordered.first().start
            var curEnd = ordered.first().end
            var count = 1
            var ids = mutableListOf(ordered.first().id)
            for (next in ordered.drop(1)) {
                if (next.start <= curEnd) {
                    curStart = min(curStart, next.start)
                    curEnd = max(curEnd, next.end)
                    count += 1
                    ids.add(next.id)
                } else {
                    spans.add(buildSpan(paragraph, curStart, curEnd, count, ids))
                    curStart = next.start
                    curEnd = next.end
                    count = 1
                    ids = mutableListOf(next.id)
                }
            }
            spans.add(buildSpan(paragraph, curStart, curEnd, count, ids))
        }
        return spans.sortedWith(compareBy({ it.paragraphIndex }, { it.start }, { it.sourceIds.firstOrNull() ?: "" }))
    }

    /** 区间构造：来源 id 字典序排列。 */
    private fun buildSpan(
        paragraph: Int,
        start: Int,
        end: Int,
        count: Int,
        ids: List<String>,
    ): MergedSpan = MergedSpan(
        paragraphIndex = paragraph,
        start = start,
        end = end,
        markCount = count,
        sourceIds = ids.sorted(),
    )

    private fun publish(spans: List<MergedSpan>) {
        state = MergeState(spans = spans)
    }
}
