package io.legado.app.core.host.inkmassicot

import kotlin.math.min

/**
 * 铅黄状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度钳制、
 * 遮盖折算与结块判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① oxideRatio 钳到 [0, 1]，越界计 clamped。
 * - ② grindPasses 钳到 [0, 160]，越界计 clamped。
 * - ③ coverage = min(1, 纯度×0.6 + 遍数/160×0.4)，钳到 [0, 1]。
 * - ④ grindPasses < 16 时 clumped=true，计 clumped。
 * - ⑤ 同纯度同遍数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / clumped）/ Empty（未设氧化铅）/ Failed。
 */
class InkmassicotHost {

    private companion object {
        /** 纯度下限（判据①）。 */
        const val OXIDE_MIN = 0f

        /** 纯度上限（判据①）。 */
        const val OXIDE_MAX = 1f

        /** 遍数下限（判据②）。 */
        const val PASSES_MIN = 0

        /** 遍数上限（判据②）。 */
        const val PASSES_MAX = 160

        /** 纯度权重（判据③）。 */
        const val OXIDE_WEIGHT = 0.6f

        /** 遍数折算分母：满遮盖对应遍数 160（判据③）。 */
        const val PASSES_BASE = 160f

        /** 遍数权重（判据③）。 */
        const val PASSES_WEIGHT = 0.4f

        /** 遮盖归一上限（判据③）。 */
        const val COVERAGE_MAX = 1f

        /** 结块阈值：遍数严格小于该值判结块（判据④）。 */
        const val CLUMP_GATE = 16
    }

    /** 当前铅黄快照（不可变，外部只读）。 */
    var state: MassicotState = MassicotState(
        spec = MassicotSpec(oxideRatio = 0f, grindPasses = 0),
        coverage = 0f,
        clumped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkmassicotStage = InkmassicotStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkmassicotMark = InkmassicotMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkmassicotStats = InkmassicotStats.Empty
        private set

    /** 当前纯度（已钳制）。 */
    private var oxide: Float = 0f

    /** 当前遍数（已钳制）。 */
    private var passes: Int = 0

    /** 是否已设氧化铅（判据⑥ Empty 口径）。 */
    private var oxideKnown: Boolean = false

    /** 是否已设遍数；未设前结块标记不按默认 0 误判（次维齐套守卫）。 */
    private var passesKnown: Boolean = false

    /** 当前结块标记（快照回读）。 */
    private var clumped: Boolean = false

    /** 当前遮盖（快照回读）。 */
    private var coverage: Float = 0f

    /** 上一条原始纯度；用于判据⑤幂等比对。 */
    private var rawOxide: Float? = null

    /** 上一条原始遍数；用于判据⑤幂等比对。 */
    private var rawPasses: Int? = null

    /** 降级置位：发生过 clamped / clumped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkmassicotEvent): MassicotState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkmassicotEvent.SetOxide -> onSetOxide(event.v)
            is InkmassicotEvent.SetPasses -> onSetPasses(event.n)
            InkmassicotEvent.Reset -> onReset()
        }
    }

    private fun onSetOxide(v: Float): MassicotState {
        if (stage == InkmassicotStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("氧化铅纯度非有限值：$v")
            return state
        }
        oxideKnown = true

        // 判据⑤：连续同纯度同遍数幂等，早退不改状态，避免重复累加结块 / 钳制计数。
        val idempotent = rawOxide != null && rawOxide == v && rawPasses != null && rawPasses == passes
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkmassicotMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < OXIDE_MIN || v > OXIDE_MAX
        oxide = v.coerceIn(OXIDE_MIN, OXIDE_MAX)
        rawOxide = v
        rawPasses = passes

        recomputeCoverage()
        // 判据④：遍数维未上报时不按默认零值判结块；齐套后按 false→true 跃迁落账一次。
        val wasClumped = clumped
        val clumpedNow = passes < CLUMP_GATE
        clumped = clumpedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkmassicotMark.CLAMPED
            }
            clumpedNow -> {
                degraded = true
                if (!wasClumped) {
                    stats = stats.copy(clumpedCount = stats.clumpedCount + 1)
                }
                lastMark = InkmassicotMark.CLUMPED
            }
            else -> lastMark = InkmassicotMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPasses(n: Int): MassicotState {
        if (stage == InkmassicotStage.Failed) {
            return reject()
        }
        // 判据⑥：未设氧化铅时遍数上报被拒，快照保持 Empty。
        if (!oxideKnown) {
            return reject()
        }

        // 判据⑤：连续同遍数同纯度幂等，早退不改状态。
        val idempotent = rawOxide != null && rawPasses != null && rawPasses == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkmassicotMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PASSES_MIN || n > PASSES_MAX
        passes = n.coerceIn(PASSES_MIN, PASSES_MAX)
        passesKnown = true
        rawPasses = n
        rawOxide = oxide

        recomputeCoverage()
        val wasClumped = clumped
        val clumpedNow = passes < CLUMP_GATE
        clumped = clumpedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkmassicotMark.CLAMPED
            }
            clumpedNow -> {
                degraded = true
                if (!wasClumped) {
                    stats = stats.copy(clumpedCount = stats.clumpedCount + 1)
                }
                lastMark = InkmassicotMark.CLUMPED
            }
            else -> lastMark = InkmassicotMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): MassicotState {
        oxide = 0f
        passes = 0
        oxideKnown = false
        passesKnown = false
        clumped = false
        coverage = 0f
        rawOxide = null
        rawPasses = null
        degraded = false
        stage = InkmassicotStage.Empty
        reason = null
        lastMark = InkmassicotMark.PLAIN
        return publish()
    }

    /** 判据③：遮盖 = min(1, 纯度×0.6 + 遍数/160×0.4)，再钳到 [0, 1]。 */
    private fun recomputeCoverage() {
        val passesRatio = passes / PASSES_BASE
        val raw = oxide * OXIDE_WEIGHT + passesRatio * PASSES_WEIGHT
        coverage = min(COVERAGE_MAX, raw.coerceIn(0f, COVERAGE_MAX))
    }

    private fun refreshStage() {
        if (stage == InkmassicotStage.Failed) {
            return
        }
        stage = when {
            !oxideKnown -> InkmassicotStage.Empty
            degraded -> InkmassicotStage.Degraded
            else -> InkmassicotStage.Ready
        }
    }

    private fun reject(): MassicotState {
        lastMark = InkmassicotMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkmassicotStage.Failed
        lastMark = InkmassicotMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): MassicotState {
        state = MassicotState(
            spec = MassicotSpec(oxideRatio = oxide, grindPasses = passes),
            coverage = coverage,
            clumped = clumped,
        )
        return state
    }
}
