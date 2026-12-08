package io.legado.app.core.host.exportrange

/**
 * 导出范围计算迁移器（纯 JVM，可单测；无 IO / 协程 / 日志 / 随机 / 平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - 区间起止倒置时交换归一，记一次 SWAPPED；负章节请求按 0 起算；
 * - 命中条目按章节、start、end 升序回告；selectedOnly 为真时先与 selectedKeys 取交；
 * - [result] 给实际条数与首尾定位锚点；无命中首尾落全零哨兵，不抛异常；
 * - 四态：Ready（有命中且区间规整）/ Degraded（区间被交换修正）/ Empty（无命中）/ Failed（数据源缺失）。
 */
class ExportrangeHost {

    /** 当前范围结果快照（不可变，外部只读）。 */
    var result: RangeResult = RangeResult(
        count = 0,
        first = RangeAnchor(0, 0, 0, ""),
        last = RangeAnchor(0, 0, 0, ""),
        fromChapter = 0,
        toChapter = 0,
    )
        private set

    /** 宿主显式状态。 */
    var stage: RangeStage = RangeStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RangeVerdict = RangeVerdict.EMPTY_HIT
        private set

    /** 失败原因；常规态为空串，不做 null 兜底。 */
    var reason: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ExportrangeStats = ExportrangeStats.Empty
        private set

    /** 事件入口：每条事件先累计 eventTotal，再按 Resolve 解析区间 / DataMissing 落失败 / Reset 清结果，解析与计数在同一处收口。 */
    fun dispatch(event: RangeEvent): RangeResult {
        stats = stats.bumpEvent(1)
        when (event) {
            is RangeEvent.Resolve -> onResolve(
                entries = event.entries,
                fromChapter = event.fromChapter,
                toChapter = event.toChapter,
                selectedOnly = event.selectedOnly,
                selectedKeys = event.selectedKeys,
            )
            is RangeEvent.DataMissing -> onDataMissing(event.reason)
            RangeEvent.Reset -> onReset()
        }
        return result
    }

    private fun onResolve(
        entries: List<RangeEntry>,
        fromChapter: Int,
        toChapter: Int,
        selectedOnly: Boolean,
        selectedKeys: Set<String>,
    ) {
        val lo = if (fromChapter < 0) 0 else fromChapter
        val hi = if (toChapter < 0) 0 else toChapter
        val swapped: Boolean
        val normFrom: Int
        val normTo: Int
        if (lo > hi) {
            normFrom = hi
            normTo = lo
            swapped = true
        } else {
            normFrom = lo
            normTo = hi
            swapped = false
        }
        var matchedCount = 0
        var selectedMatched = 0
        val kept = ArrayList<RangeEntry>()
        for (entry in entries) {
            if (entry.chapterIndex < normFrom || entry.chapterIndex > normTo) continue
            if (selectedOnly && !selectedKeys.contains(rangeKey(entry))) continue
            kept.add(entry)
            matchedCount += 1
            if (selectedOnly) selectedMatched += 1
        }
        kept.sortWith(compareBy({ it.chapterIndex }, { it.start }, { it.end }))
        val first = if (kept.isEmpty()) {
            RangeAnchor(0, 0, 0, "")
        } else {
            anchorOf(kept.first())
        }
        val last = if (kept.isEmpty()) {
            RangeAnchor(0, 0, 0, "")
        } else {
            anchorOf(kept.last())
        }
        result = RangeResult(
            count = kept.size,
            first = first,
            last = last,
            fromChapter = normFrom,
            toChapter = normTo,
        )
        stats = stats.bumpMatched(kept.size).bumpSelectedMatched(selectedMatched)
        if (swapped) stats = stats.bumpSwapped(1)
        if (kept.isEmpty()) stats = stats.bumpEmptyHit(1)
        when {
            kept.isEmpty() -> {
                stage = RangeStage.Empty
                lastMark = RangeVerdict.EMPTY_HIT
            }
            swapped -> {
                stage = RangeStage.Degraded
                lastMark = RangeVerdict.SWAPPED
            }
            else -> {
                stage = RangeStage.Ready
                lastMark = RangeVerdict.PLAIN
            }
        }
        reason = ""
    }

    private fun anchorOf(entry: RangeEntry): RangeAnchor = RangeAnchor(
        chapterIndex = entry.chapterIndex,
        start = entry.start,
        end = entry.end,
        locator = anchorLocator(entry),
    )

    private fun onReset() {
        result = RangeResult(
            count = 0,
            first = RangeAnchor(0, 0, 0, ""),
            last = RangeAnchor(0, 0, 0, ""),
            fromChapter = 0,
            toChapter = 0,
        )
        stage = RangeStage.Empty
        lastMark = RangeVerdict.EMPTY_HIT
        reason = ""
    }

    private fun onDataMissing(missing: String) {
        result = RangeResult(
            count = 0,
            first = RangeAnchor(0, 0, 0, ""),
            last = RangeAnchor(0, 0, 0, ""),
            fromChapter = 0,
            toChapter = 0,
        )
        stage = RangeStage.Failed
        lastMark = RangeVerdict.INVALID
        reason = missing.ifEmpty { "source-missing" }
    }
}
