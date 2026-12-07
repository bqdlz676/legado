package io.legado.app.core.host.chronomap

/**
 * 时间线映射状态机迁移器（纯 JVM，可单测）。
 *
 * 映射要点（对应派单主题：时间线映射）：
 * - 已知年按年线性映射到横向坐标，缺年落画布尾部；同年事件保持来源序；
 * - 同轨内横向间距小于 [MIN_GAP_PX]（或入参间隙）的事件错到下一轨，轨号从 0 起编；
 * - 空 id / 空标签拒收；完全同 id 只保留首条；
 * - 四态：Ready / Degraded（拒收 / 去重 / 错轨）/ Empty（零有效事件）/ Failed（几何非法或源缺失）。
 */
class ChronomapHost {

    /** 当前映射快照（不可变，外部只读）。 */
    var state: MapState = MapState(emptyList(), 0, 0, 0)
        private set

    /** 宿主显式状态。 */
    var stage: MapStage = MapStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MapMark = MapMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChronomapStats = ChronomapStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ChronomapEvent): MapState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is ChronomapEvent.Layout -> onLayout(event.events, event.widthPx, event.minGapPx)
            is ChronomapEvent.DataMissing -> onDataMissing(event.reason)
            ChronomapEvent.Reset -> onReset()
        }
        return state
    }

    private fun onLayout(events: List<MapEvent>, widthPx: Int, minGapPx: Int) {
        if (widthPx < MIN_WIDTH_PX || minGapPx < MIN_GAP_PX) {
            stage = MapStage.Failed
            reason = if (widthPx < MIN_WIDTH_PX) REASON_TOO_NARROW else REASON_GAP_TOO_SMALL
            lastMark = MapMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            state = MapState(emptyList(), 0, widthPx, minGapPx)
            return
        }
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<Pair<MapEvent, Int>>()
        var rejected = 0
        var deduped = 0
        events.forEachIndexed { index, event ->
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
        val known = kept.filter { it.first.year != null }.sortedBy { it.first.year }
        val unknown = kept.filter { it.first.year == null }
        val ordered = known + unknown
        val minYear = known.minOfOrNull { it.first.year ?: 0 } ?: 0
        val maxYear = known.maxOfOrNull { it.first.year ?: 0 } ?: 0
        val span = maxYear - minYear
        val points = mutableListOf<MapPoint>()
        val trackLastX = mutableListOf<Int>()
        var offset = 0
        for ((event, _) in ordered) {
            val x = xFor(event.year, minYear, span, widthPx)
            val track = assignTrack(trackLastX, x, minGapPx)
            if (track >= trackLastX.size) {
                trackLastX.add(x)
            } else {
                trackLastX[track] = x
            }
            if (track != 0) {
                offset += 1
            }
            points.add(
                MapPoint(
                    id = event.id,
                    label = event.label,
                    year = event.year,
                    xPx = x,
                    track = track,
                    unknown = event.year == null,
                ),
            )
        }
        val unknownCount = unknown.size
        state = MapState(
            points = points,
            trackCount = trackLastX.size,
            widthPx = widthPx,
            minGapPx = minGapPx,
        )
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + rejected,
            dedupedCount = stats.dedupedCount + deduped,
            offsetCount = stats.offsetCount + offset,
            unknownCount = stats.unknownCount + unknownCount,
        )
        reason = null
        when {
            kept.isEmpty() -> {
                stage = MapStage.Empty
                lastMark = MapMark.PLAIN
            }
            rejected > 0 || deduped > 0 || trackLastX.size > 1 -> {
                stage = MapStage.Degraded
                lastMark = MapMark.DEGRADED
            }
            else -> {
                stage = MapStage.Ready
                lastMark = MapMark.PLAIN
            }
        }
    }

    private fun onDataMissing(reason: String) {
        state = MapState(emptyList(), 0, 0, 0)
        stage = MapStage.Failed
        this.reason = reason
        lastMark = MapMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        state = MapState(emptyList(), 0, 0, 0)
        stage = MapStage.Empty
        reason = null
        lastMark = MapMark.PLAIN
    }

    private fun xFor(year: Int?, minYear: Int, span: Int, widthPx: Int): Int {
        if (year == null) {
            return widthPx
        }
        if (span == 0) {
            return widthPx / 2
        }
        val raw = (year - minYear) * widthPx / span
        return raw.coerceIn(0, widthPx)
    }

    private fun assignTrack(trackLastX: MutableList<Int>, x: Int, minGapPx: Int): Int {
        for (track in trackLastX.indices) {
            if (kotlin.math.abs(x - trackLastX[track]) >= minGapPx) {
                return track
            }
        }
        return trackLastX.size
    }

    companion object {
        /** 画布宽度下限（像素）。 */
        const val MIN_WIDTH_PX: Int = 32

        /** 同轨最小间隙下限（像素）。 */
        const val MIN_GAP_PX: Int = 1

        /** 屏宽过小原因码。 */
        const val REASON_TOO_NARROW: String = "TOO_NARROW"

        /** 间隙过小原因码。 */
        const val REASON_GAP_TOO_SMALL: String = "GAP_TOO_SMALL"
    }
}
