package io.legado.app.core.host.cutreach

/**
 * 拇指可达状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：总宽、档数、拇指宽 ≥0 合法，负值落 Failed；总宽为 0 或档数为 0 落 Empty；
 * 可触宽 = 总宽 / 档数（档数先判非零）；余量 = 可触宽 − 拇指宽，余量 <8 判重叠并落 Degraded；
 * 建议档数 = 总宽 / (拇指宽 + 8)，下限 1；除法前先判除数非零。
 */
class CutreachHost {

    /** 当前可达结果（不可变，外部只读）。 */
    var state: ReachSlot = ReachSlot(
        spanWidth = 0,
        tierCount = 0,
        thumbWidth = 0,
        reachWidth = 0,
        gap = 0,
        overlap = false,
        suggestedTiers = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: ReachStage = ReachStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReachMark = ReachMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CutreachStats = CutreachStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: ReachEvent): ReachSlot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReachEvent.Reach -> onReach(event)
            ReachEvent.Reset -> onReset()
        }
    }

    private fun onReach(e: ReachEvent.Reach): ReachSlot {
        if (e.spanWidth < 0 || e.tierCount < 0 || e.thumbWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ReachMark.INVALID
            lastHint = "invalid-reach-input"
            reasonCode = CODE_INVALID_INPUT
            stage = ReachStage.Failed
            return state
        }
        if (e.spanWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = ReachMark.SPAN_ZERO
            lastHint = "reach-span-zero"
            reasonCode = 0
            state = ReachSlot(
                spanWidth = 0,
                tierCount = e.tierCount,
                thumbWidth = e.thumbWidth,
                reachWidth = 0,
                gap = 0,
                overlap = false,
                suggestedTiers = 0,
            )
            configured = true
            stage = ReachStage.Empty
            return state
        }
        if (e.tierCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = ReachMark.TIERS_ZERO
            lastHint = "reach-no-tiers"
            reasonCode = 0
            state = ReachSlot(
                spanWidth = e.spanWidth,
                tierCount = 0,
                thumbWidth = e.thumbWidth,
                reachWidth = 0,
                gap = 0,
                overlap = false,
                suggestedTiers = 0,
            )
            configured = true
            stage = ReachStage.Empty
            return state
        }
        val reachWidth = e.spanWidth / e.tierCount
        val gap = reachWidth - e.thumbWidth
        val overlap = gap < MIN_GAP
        val suggested = suggestTiers(e.spanWidth, e.thumbWidth)
        state = ReachSlot(
            spanWidth = e.spanWidth,
            tierCount = e.tierCount,
            thumbWidth = e.thumbWidth,
            reachWidth = reachWidth,
            gap = gap,
            overlap = overlap,
            suggestedTiers = suggested,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            overlapCount = stats.overlapCount + if (overlap) 1 else 0,
            okCount = stats.okCount + if (overlap) 0 else 1,
            reachTotal = stats.reachTotal + reachWidth,
        )
        lastMark = if (overlap) ReachMark.OVERLAP else ReachMark.READY
        lastHint = if (overlap) "reach-overlap" else ""
        refreshStage(overlap)
        return state
    }

    /** 单档占位 = 拇指宽 + 最小间隙；除数 ≥8 不会为零；反推档数下限 1。 */
    private fun suggestTiers(spanWidth: Int, thumbWidth: Int): Int {
        val unit = thumbWidth + MIN_GAP
        val raw = spanWidth / unit
        return if (raw < 1) 1 else raw
    }

    private fun onReset(): ReachSlot {
        state = ReachSlot(
            spanWidth = 0,
            tierCount = 0,
            thumbWidth = 0,
            reachWidth = 0,
            gap = 0,
            overlap = false,
            suggestedTiers = 0,
        )
        configured = false
        stage = ReachStage.Empty
        reasonCode = 0
        lastMark = ReachMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(overlap: Boolean) {
        if (stage == ReachStage.Failed) return
        stage = when {
            !configured -> ReachStage.Empty
            overlap -> ReachStage.Degraded
            else -> ReachStage.Ready
        }
    }

    companion object {
        /** 相邻档最小间隙：小于该值判重叠。 */
        const val MIN_GAP = 8
        const val CODE_INVALID_INPUT = 1
    }
}
