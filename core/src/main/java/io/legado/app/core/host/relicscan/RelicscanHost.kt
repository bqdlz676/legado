package io.legado.app.core.host.relicscan

/**
 * 正文器物识别宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 名物词表逐条在正文里做原文子串匹配，回执偏移与词条 id。
 * - 区间重叠时取最长词条；同长重叠时起始下标靠前者留，并列且同长记为歧义。
 * - 词条编号或词面空白判非法，落 [RelicscanState.Failed]，不静默兜底。
 * - 词表内重复编号保留首条，重复数记入 [RelicscanState.Degraded.duplicates]。
 */
sealed interface RelicscanState {

    /** 正常出命中，无重复编号、无同长歧义。 */
    data class Ready(
        val hits: List<ScanHit>,
    ) : RelicscanState

    /** 出命中，但存在重复编号或同长重叠歧义；[duplicates] 为重复编号条数，[ambiguous] 为被并列压下的条数。 */
    data class Degraded(
        val hits: List<ScanHit>,
        val duplicates: Int,
        val ambiguous: Int,
    ) : RelicscanState

    /** 正文为空或词表为空，链路正常但无可扫描对象。 */
    data object Empty : RelicscanState

    /** 入参非法：携带可读原因，等待下一次扫描恢复。 */
    data class Failed(
        val reason: String,
    ) : RelicscanState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [RelicscanState] 一一对应。 */
enum class RelicscanStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 识别宿主：一次 [scan] 调用迁移一次状态；统计只读累计，不参与命中判定。
 */
class RelicscanHost {

    private var stats: RelicscanStats = RelicscanStats.Empty

    private var state: RelicscanState = RelicscanState.Empty

    /**
     * 扫描 [text]，词表 [entries]。返回迁移后的状态；非法入参不抛异常，落 Failed。
     */
    fun scan(text: String, entries: List<ScanEntry>): RelicscanState {
        stats = stats.bumpScan()
        val invalid = entries.firstOrNull { it.id.isBlank() || it.name.isBlank() }
        if (invalid != null) {
            state = RelicscanState.Failed("entry id/name must not be blank")
            stats = stats.bumpMiss()
            return state
        }
        if (text.isEmpty() || entries.isEmpty()) {
            state = RelicscanState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val dedup = dedupe(entries)
        val candidates = mutableListOf<Candidate>()
        dedup.list.forEachIndexed { order, entry ->
            collectOccurrences(text, entry, order, candidates)
        }
        if (candidates.isEmpty()) {
            state = RelicscanState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val settled = resolveOverlaps(candidates)
        val hits = settled.selected.sortedBy { it.startIndex }.map { it.toHit() }
        state = if (dedup.duplicates == 0 && settled.ambiguous == 0) {
            RelicscanState.Ready(hits)
        } else {
            RelicscanState.Degraded(hits, dedup.duplicates, settled.ambiguous)
        }
        stats = stats.bumpHit(hits.size)
        return state
    }

    /** 当前状态只读副本。 */
    fun state(): RelicscanState = state

    /** 当前宿主显式状态。 */
    fun stage(): RelicscanStage = when (state) {
        is RelicscanState.Ready -> RelicscanStage.Ready
        is RelicscanState.Degraded -> RelicscanStage.Degraded
        is RelicscanState.Empty -> RelicscanStage.Empty
        is RelicscanState.Failed -> RelicscanStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): RelicscanStats = stats

    private fun dedupe(entries: List<ScanEntry>): DedupeResult {
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<ScanEntry>()
        var duplicates = 0
        for (entry in entries) {
            if (seen.add(entry.id)) {
                kept.add(entry)
            } else {
                duplicates++
            }
        }
        return DedupeResult(kept, duplicates)
    }

    private fun collectOccurrences(
        text: String,
        entry: ScanEntry,
        order: Int,
        sink: MutableList<Candidate>,
    ) {
        var from = 0
        while (from <= text.length - entry.name.length) {
            val at = text.indexOf(entry.name, from)
            if (at < 0) break
            sink.add(Candidate(entry, at, entry.name.length, order))
            from = at + 1
        }
    }

    private fun resolveOverlaps(candidates: List<Candidate>): SettleResult {
        val ordered = candidates.sortedWith(
            compareBy<Candidate> { it.start }.thenByDescending { it.length }.thenBy { it.order },
        )
        val selected = mutableListOf<Candidate>()
        var ambiguous = 0
        for (candidate in ordered) {
            val tail = selected.lastOrNull()
            if (tail == null || candidate.start >= tail.start + tail.length) {
                selected.add(candidate)
                continue
            }
            when {
                candidate.length > tail.length -> {
                    selected[selected.lastIndex] = candidate
                }
                candidate.length == tail.length -> ambiguous++
                else -> Unit
            }
        }
        return SettleResult(selected.toList(), ambiguous)
    }

    private data class Candidate(
        val entry: ScanEntry,
        val start: Int,
        val length: Int,
        val order: Int,
    ) {
        fun toHit(): ScanHit = ScanHit(entry.id, entry.name, start, length)
    }

    private data class DedupeResult(
        val list: List<ScanEntry>,
        val duplicates: Int,
    )

    private data class SettleResult(
        val selected: List<Candidate>,
        val ambiguous: Int,
    )
}
