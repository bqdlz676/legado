package io.legado.app.core.host.exportmark

/**
 * 批注划线装配迁移器（纯 JVM，可单测；无 IO / 协程 / 日志 / 随机 / 平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - [load] 先修复越界区间：负偏移钳到 0，start 大于 end 时交换，负章节钳到 0；
 * - 修复后按 [markKey] 去重、保留先到者；再按章节分组，组间章节升序、组内 start 升序；
 * - state 回告分组快照；[lines] 每条出一行 `[定位串] 摘录`，有批注追加 `——批注`；
 * - 四态：Ready（规整有条目）/ Degraded（有修复或去重）/ Empty（无条目）/ Failed（数据源缺失）。
 */
class ExportmarkHost {

    /** 当前装配快照（不可变，外部只读）。 */
    var state: MarkAssembled = MarkAssembled(groups = emptyList(), total = 0)
        private set

    /** 宿主显式状态。 */
    var stage: MarkStage = MarkStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MarkVerdict = MarkVerdict.PLAIN
        private set

    /** 失败原因；常规态为空串，不做 null 兜底。 */
    var reason: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ExportmarkStats = ExportmarkStats.Empty
        private set

    /** 事件入口：每条事件先累计 eventTotal，再按 Load 装配 / DataMissing 落失败 / Reset 清快照，装配与计数在同一处收口。 */
    fun dispatch(event: MarkEvent): MarkAssembled {
        stats = stats.bumpEvent(1)
        when (event) {
            is MarkEvent.Load -> onLoad(event.entries)
            is MarkEvent.DataMissing -> onDataMissing(event.reason)
            MarkEvent.Reset -> onReset()
        }
        return state
    }

    private fun onLoad(entries: List<MarkEntry>) {
        val repaired = ArrayList<MarkEntry>()
        var repairCount = 0
        for (raw in entries) {
            val fixed = repair(raw)
            if (fixed != raw) repairCount += 1
            repaired.add(fixed)
        }
        val seen = HashSet<String>()
        val kept = ArrayList<MarkEntry>()
        var dupCount = 0
        for (entry in repaired) {
            if (seen.add(markKey(entry))) {
                kept.add(entry)
            } else {
                dupCount += 1
            }
        }
        val groups = groupAndSort(kept)
        state = MarkAssembled(groups = groups, total = kept.size)
        stats = stats.bumpLoaded(entries.size).bumpKept(kept.size)
        stats = stats.bumpDeduped(dupCount).bumpRepaired(repairCount)
        when {
            kept.isEmpty() -> {
                stage = MarkStage.Empty
                lastMark = MarkVerdict.INVALID
            }
            repairCount > 0 || dupCount > 0 -> {
                stage = MarkStage.Degraded
                lastMark = if (repairCount > 0) MarkVerdict.REPAIRED else MarkVerdict.DEDUPED
            }
            else -> {
                stage = MarkStage.Ready
                lastMark = MarkVerdict.PLAIN
            }
        }
        reason = ""
    }

    /** 越界修复：章节与偏移负数值钳到 0；start 越过 end 时交换两端。 */
    private fun repair(raw: MarkEntry): MarkEntry {
        val chapter = if (raw.chapterIndex < 0) 0 else raw.chapterIndex
        val lo = if (raw.start < 0) 0 else raw.start
        val hi = if (raw.end < 0) 0 else raw.end
        val start: Int
        val end: Int
        if (lo > hi) {
            start = hi
            end = lo
        } else {
            start = lo
            end = hi
        }
        if (chapter == raw.chapterIndex && start == raw.start && end == raw.end) return raw
        return raw.copy(chapterIndex = chapter, start = start, end = end)
    }

    /** 分组：按章节下标聚合，组间升序；组内先按 start、再按 end 升序。 */
    private fun groupAndSort(kept: List<MarkEntry>): List<MarkGroup> {
        val chapters = kept.map { it.chapterIndex }.distinct().sorted()
        val groups = ArrayList<MarkGroup>()
        for (chapter in chapters) {
            val bucket = kept.filter { it.chapterIndex == chapter }
                .sortedWith(compareBy({ it.start }, { it.end }))
            groups.add(MarkGroup(chapterIndex = chapter, entries = bucket))
        }
        return groups
    }

    /** 导出行：`[定位串] 摘录`；批注非空时追加 `——批注`。 */
    fun lines(): List<String> {
        val out = ArrayList<String>()
        for (group in state.groups) {
            for (entry in group.entries) {
                val head = "[" + locatorOf(entry) + "] " + entry.text
                out.add(if (entry.note.isEmpty()) head else head + "——" + entry.note)
            }
        }
        stats = stats.bumpEmitted(out.size)
        return out
    }

    private fun onReset() {
        state = MarkAssembled(groups = emptyList(), total = 0)
        stage = MarkStage.Empty
        lastMark = MarkVerdict.INVALID
        reason = ""
    }

    private fun onDataMissing(missing: String) {
        state = MarkAssembled(groups = emptyList(), total = 0)
        stage = MarkStage.Failed
        lastMark = MarkVerdict.INVALID
        reason = missing.ifEmpty { "source-missing" }
    }
}
