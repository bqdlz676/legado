package io.legado.app.core.host.chronoscan

/**
 * 事件扫描状态机迁移器（纯 JVM，可单测）。
 *
 * 排布要点（对应派单主题：事件扫描）：
 * - 已知年份事件按年份升序；同年保持来源序（稳定排序，不二次打乱）；
 * - 缺年份（year == null）排末尾，yearLabel 标 [ChronoscanHost.LABEL_UNKNOWN]；
 * - 空 id 或空标签拒收，计 rejectedCount；完全同 id 只保留首条，计 dedupedCount；
 * - 负整数年按公元前文案出；零年按公元零年文案出；
 * - 四态：Ready / Degraded（有去重或拒收）/ Empty（零有效事件）/ Failed（源缺失）。
 */
class ChronoscanHost {

    /** 当前扫描快照（不可变，外部只读）。 */
    var state: ScanState = ScanState(emptyList(), 0, 0)
        private set

    /** 宿主显式状态。 */
    var stage: ScanStage = ScanStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ScanMark = ScanMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChronoscanStats = ChronoscanStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；统一收口分派，外部不直接改排布序列，升序与缺年兜底口径只此一处。 */
    fun dispatch(event: ChronoscanEvent): ScanState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is ChronoscanEvent.DataReady -> onDataReady(event.list)
            is ChronoscanEvent.DataMissing -> onDataMissing(event.reason)
            ChronoscanEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(list: List<ScanEvent>) {
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<Pair<ScanEvent, Int>>()
        var rejected = 0
        var deduped = 0
        list.forEachIndexed { index, event ->
            if (event.id.isBlank() || event.label.isBlank()) {
                rejected += 1
                return@forEachIndexed
            }
            if (!seen.add(event.id)) {
                deduped += 1
                return@forEachIndexed
            }
            kept.add(event to index)
        }
        val known = kept.filter { it.first.year != null }
            .sortedBy { it.first.year }
        val unknown = kept.filter { it.first.year == null }
        val entries = mutableListOf<ScanEntry>()
        for ((event, index) in known) {
            entries.add(buildEntry(event, index, unknown = false))
        }
        for ((event, index) in unknown) {
            entries.add(buildEntry(event, index, unknown = true))
        }
        val knownCount = known.size
        val unknownCount = unknown.size
        state = ScanState(entries, knownCount, unknownCount)
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + rejected,
            dedupedCount = stats.dedupedCount + deduped,
            unknownCount = stats.unknownCount + unknownCount,
        )
        reason = null
        when {
            kept.isEmpty() -> {
                stage = ScanStage.Empty
                lastMark = ScanMark.PLAIN
            }
            rejected > 0 || deduped > 0 -> {
                stage = ScanStage.Degraded
                lastMark = ScanMark.DEGRADED
            }
            else -> {
                stage = ScanStage.Ready
                lastMark = ScanMark.PLAIN
            }
        }
    }

    private fun onDataMissing(reason: String) {
        state = ScanState(emptyList(), 0, 0)
        stage = ScanStage.Failed
        this.reason = reason
        lastMark = ScanMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        state = ScanState(emptyList(), 0, 0)
        stage = ScanStage.Empty
        reason = null
        lastMark = ScanMark.PLAIN
    }

    private fun buildEntry(event: ScanEvent, sourceIndex: Int, unknown: Boolean): ScanEntry {
        val label = if (unknown) LABEL_UNKNOWN else yearLabel(event.year ?: 0)
        return ScanEntry(event = event, sourceIndex = sourceIndex, yearLabel = label, unknown = unknown)
    }

    private fun yearLabel(year: Int): String =
        if (year < 0) {
            "公元前 ${-year} 年"
        } else {
            "公元 $year 年"
        }

    companion object {
        /** 缺年份条目的固定文案；与合法纪年文案区分，便于上层兜底渲染。 */
        const val LABEL_UNKNOWN: String = "Unknown"
    }
}
