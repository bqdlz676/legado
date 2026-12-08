package io.legado.app.core.host.chronomark

/**
 * 纪元标注状态机迁移器（纯 JVM，可单测）。
 *
 * 换算要点（对应派单主题：纪元标注）：
 * - 段内年份换算成「年号 + 年数」，元年写作「某某元年」；
 * - 同落在两段内的年份（交界重叠）出双纪年：主纪年 + 副纪年；
 * - 落不到任何段的年份回退公元直记，并计 fallbackCount；
 * - 起止倒置或段名空白的段拒收；完全同段名只保留首条；
 * - 四态：Ready / Degraded（拒收 / 去重 / 回退）/ Empty（零标注）/ Failed（源缺失）。
 */
class ChronomarkHost {

    /** 当前标注快照（不可变，外部只读）。 */
    var state: MarkState = MarkState(emptyList(), 0, 0)
        private set

    /** 宿主显式状态。 */
    var stage: MarkStage = MarkStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MarkMark = MarkMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChronomarkStats = ChronomarkStats.Empty
        private set

    /** 已登记的合法段（按登记顺序保留）。 */
    private var segments: List<EraSegment> = emptyList()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；统一收口分派，外部不直接改段表与标注，年号换算与双纪年口径只此一处。 */
    fun dispatch(event: ChronomarkEvent): MarkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is ChronomarkEvent.Register -> onRegister(event.segments)
            is ChronomarkEvent.Annotate -> onAnnotate(event.years)
            is ChronomarkEvent.DataMissing -> onDataMissing(event.reason)
            ChronomarkEvent.Reset -> onReset()
        }
        return state
    }

    private fun onRegister(list: List<EraSegment>) {
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<EraSegment>()
        var rejected = 0
        var deduped = 0
        for (segment in list) {
            if (segment.name.isBlank() || segment.endYear < segment.startYear) {
                rejected += 1
                continue
            }
            if (!seen.add(segment.name)) {
                deduped += 1
                continue
            }
            kept.add(segment)
        }
        segments = kept
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + rejected,
            dedupedCount = stats.dedupedCount + deduped,
        )
        reason = null
        lastMark = if (rejected > 0 || deduped > 0) MarkMark.DEGRADED else MarkMark.PLAIN
    }

    private fun onAnnotate(years: List<Int>) {
        val entries = mutableListOf<MarkEntry>()
        var dual = 0
        var fallback = 0
        for (year in years) {
            val hits = segments.filter { year in it.startYear..it.endYear }
            val entry = when {
                hits.isEmpty() -> {
                    fallback += 1
                    MarkEntry(year = year, primary = fallbackLabel(year), secondary = null, dual = false)
                }
                hits.size == 1 -> {
                    MarkEntry(year = year, primary = eraLabel(hits[0], year), secondary = null, dual = false)
                }
                else -> {
                    dual += 1
                    MarkEntry(
                        year = year,
                        primary = eraLabel(hits[0], year),
                        secondary = eraLabel(hits[1], year),
                        dual = true,
                    )
                }
            }
            entries.add(entry)
        }
        state = MarkState(entries = entries, dualCount = dual, fallbackCount = fallback)
        stats = stats.copy(
            dualCount = stats.dualCount + dual,
            fallbackCount = stats.fallbackCount + fallback,
        )
        reason = null
        when {
            entries.isEmpty() -> {
                stage = MarkStage.Empty
                lastMark = MarkMark.PLAIN
            }
            fallback > 0 || stats.rejectedCount > 0 || stats.dedupedCount > 0 -> {
                stage = MarkStage.Degraded
                lastMark = MarkMark.DEGRADED
            }
            else -> {
                stage = MarkStage.Ready
                lastMark = MarkMark.PLAIN
            }
        }
    }

    private fun onDataMissing(reason: String) {
        segments = emptyList()
        state = MarkState(emptyList(), 0, 0)
        stage = MarkStage.Failed
        this.reason = reason
        lastMark = MarkMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        segments = emptyList()
        state = MarkState(emptyList(), 0, 0)
        stage = MarkStage.Empty
        reason = null
        lastMark = MarkMark.PLAIN
    }

    private fun eraLabel(segment: EraSegment, year: Int): String {
        val local = year - segment.eraStartYear + 1
        return if (local <= 1) {
            "${segment.eraName}元年"
        } else {
            "${segment.eraName}${local}年"
        }
    }

    private fun fallbackLabel(year: Int): String =
        if (year < 0) {
            "公元前${-year}年"
        } else {
            "公元${year}年"
        }
}
