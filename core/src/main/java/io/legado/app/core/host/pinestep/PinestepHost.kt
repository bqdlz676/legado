package io.legado.app.core.host.pinestep

/**
 * 松族年轮阶段状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：宽度序列非空、每轮宽度有限且 ≥0、阶段数 ∈ [1, MAX_STAGE]、查询环下标 ∈ [0, ringCount)；
 * 任一不满足落 Failed（错误码 1），不抛异常。序列为空落 Empty；累计总宽为零落 Degraded 兜底均分。
 * 切段按累计宽度均分：目标累计 = 总宽 × k / N，切点取首个累计达到目标的环下标；
 * 落段等值归属写死：查询环起始累计宽恰好等于右边界时，归入左侧阶段（闭左开右的等值侧固定为左）。
 * nowMs 仅入参透传，不取系统时钟。
 */
class PinestepHost {

    /** 当前阶段结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        stageCount = 0,
        ringCount = 0,
        totalWidth = 0.0,
        boundaries = emptyList(),
        ringCuts = emptyList(),
        ringsPerStage = emptyList(),
        assignedStage = -1,
        queryRingIndex = -1,
        queryCumWidth = 0.0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StepStage = StepStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PinestepStats = PinestepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StepEvent.Inspect): StepResolution {
        val widths = e.widths
        if (widths.isEmpty()) {
            // 空序列：没有年轮可切，结论全空并落 Empty；不抛异常、不返 null。
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.EMPTY_SEQUENCE
            lastHint = "pinestep-sequence-empty"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.EMPTY_SEQUENCE,
                messageKey = "pinestep-sequence-empty",
                adviceKey = "pinestep-advice-collect-rings",
                resolved = false,
                stageCount = e.stageCount,
                ringCount = 0,
                totalWidth = 0.0,
                boundaries = emptyList(),
                ringCuts = emptyList(),
                ringsPerStage = emptyList(),
                assignedStage = -1,
                queryRingIndex = -1,
                queryCumWidth = 0.0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.stageCount < 1 || e.stageCount > MAX_STAGE) {
            // 阶段数越界：要么无法切段，要么阶段过碎失去生长阶段意义，统一非法收口。
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "pinestep-invalid-stage-count"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (widths.any { !it.isFinite() || it < 0.0 }) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "pinestep-invalid-width"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.queryRingIndex < 0 || e.queryRingIndex >= widths.size) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "pinestep-invalid-query"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        val cumulative = cumulative(widths)
        val total = cumulative[widths.size]
        if (total <= EPS) {
            // 零宽退化：所有年轮宽度都约为 0，累计切段失去区分度；按环序兜底均分，归属取模。
            val cuts = evenCuts(widths.size, e.stageCount)
            val perStage = perStage(cuts)
            val assigned = e.queryRingIndex % e.stageCount
            stats = stats.copy(zeroCount = stats.zeroCount + 1)
            lastMark = StepMark.TOTAL_ZERO
            lastHint = "pinestep-total-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.TOTAL_ZERO,
                messageKey = "pinestep-total-zero",
                adviceKey = "pinestep-advice-check-measure",
                resolved = false,
                stageCount = e.stageCount,
                ringCount = widths.size,
                totalWidth = 0.0,
                boundaries = List(cuts.size) { 0.0 },
                ringCuts = cuts,
                ringsPerStage = perStage,
                assignedStage = assigned,
                queryRingIndex = e.queryRingIndex,
                queryCumWidth = 0.0,
            )
            configured = true
            stage = StepStage.Degraded
            return state
        }
        val cuts = widthCuts(cumulative, total, e.stageCount)
        val boundaries = cuts.map { cumulative[it] }
        val perStage = perStage(cuts)
        val queryCum = cumulative[e.queryRingIndex]
        val assigned = assignStage(boundaries, queryCum)
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = StepMark.READY
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "pinestep-ready",
            adviceKey = "pinestep-advice-none",
            resolved = true,
            stageCount = e.stageCount,
            ringCount = widths.size,
            totalWidth = total,
            boundaries = boundaries,
            ringCuts = cuts,
            ringsPerStage = perStage,
            assignedStage = assigned,
            queryRingIndex = e.queryRingIndex,
            queryCumWidth = queryCum,
        )
        configured = true
        stage = StepStage.Ready
        return state
    }

    /** 累计宽度前缀和：cumulative[i] = 前 i 轮宽度之和，长度环数 +1。 */
    private fun cumulative(widths: List<Double>): DoubleArray {
        val c = DoubleArray(widths.size + 1)
        widths.forEachIndexed { i, w -> c[i + 1] = c[i] + w }
        return c
    }

    /**
     * 按累计宽度求切点：第 k 段目标累计 = total × k / N；切点取首个累计 ≥ 目标的环下标。
     * 为什么取 ≥ 而非 >：等值轮次整体归入左段，与落段「等值归左」口径一致，避免边界轮被悬空。
     */
    private fun widthCuts(cumulative: DoubleArray, total: Double, stageCount: Int): List<Int> {
        val cuts = ArrayList<Int>(stageCount + 1)
        cuts.add(0)
        for (k in 1 until stageCount) {
            val target = total * k / stageCount
            var hit = cumulative.size - 1
            for (i in 1 until cumulative.size) {
                if (cumulative[i] >= target - EPS) {
                    hit = i
                    break
                }
            }
            cuts.add(hit)
        }
        cuts.add(cumulative.size - 1)
        return cuts
    }

    /** 零宽兜底：按环数均切，余数依次挂到前段，保证每段至少分到可分的环。 */
    private fun evenCuts(ringCount: Int, stageCount: Int): List<Int> {
        val cuts = ArrayList<Int>(stageCount + 1)
        cuts.add(0)
        val base = ringCount / stageCount
        val rem = ringCount % stageCount
        var cursor = 0
        for (k in 1 until stageCount) {
            cursor += base + if (k <= rem) 1 else 0
            cuts.add(cursor)
        }
        cuts.add(ringCount)
        return cuts
    }

    /** 各阶段环数 = 相邻切点之差；切点单调不降，差非负。 */
    private fun perStage(cuts: List<Int>): List<Int> {
        val out = ArrayList<Int>(cuts.size - 1)
        for (k in 0 until cuts.size - 1) out.add(cuts[k + 1] - cuts[k])
        return out
    }

    /**
     * 落段判定：找满足 boundaries[k] ≤ cum < boundaries[k+1] 的阶段；
     * cum 恰好等于右边界时归入左侧阶段（等值归左，写死不改）。
     */
    private fun assignStage(boundaries: List<Double>, cum: Double): Int {
        for (k in 0 until boundaries.size - 1) {
            if (cum <= boundaries[k + 1] + EPS) return k
        }
        return boundaries.size - 2
    }

    private fun onReset(): StepResolution {
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            stageCount = 0,
            ringCount = 0,
            totalWidth = 0.0,
            boundaries = emptyList(),
            ringCuts = emptyList(),
            ringsPerStage = emptyList(),
            assignedStage = -1,
            queryRingIndex = -1,
            queryCumWidth = 0.0,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val MAX_STAGE = 12
        const val EPS = 1e-9
    }
}
