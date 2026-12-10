package io.legado.app.core.host.inkstippling

import io.legado.app.core.host.inkstippling.InkstipplingEvent
import io.legado.app.core.host.inkstippling.InkstipplingMark
import io.legado.app.core.host.inkstippling.InkstipplingStage
import io.legado.app.core.host.inkstippling.InkstipplingStats
import io.legado.app.core.host.inkstippling.StippleSpec
import io.legado.app.core.host.inkstippling.StippleState

/**
 * 墨点皴状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，点数 / 疏密钳制、
 * 覆盖度折算与过密判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① dotCount 钳到 [0, 5000]，越界计 clamped。
 * - ② density 钳到 [0, 1]，越界计 clamped。
 * - ③ coverage = min(1, dotCount/3000 × (0.4 + density × 0.6))，钳到 [0, 1]。
 * - ④ coverage > 0.9 时 overDense=true，计 overDense。
 * - ⑤ 同 dot+density 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / overDense）/ Empty（未设点数）/ Failed。
 */
class InkstipplingHost {

    private companion object {
        /** 点数下限（判据①）。 */
        const val DOT_MIN = 0

        /** 点数上限（判据①）。 */
        const val DOT_MAX = 5000

        /** 疏密下限（判据②）。 */
        const val DENSITY_MIN = 0f

        /** 疏密上限（判据②）。 */
        const val DENSITY_MAX = 1f

        /** 点数折算除数（判据③）。 */
        const val DOT_DIVISOR = 3000f

        /** 疏度基底：密度为 0 时仍留四成覆盖（判据③）。 */
        const val DENSITY_BASE = 0.4f

        /** 疏密增益：密度满时再补六成（判据③）。 */
        const val DENSITY_GAIN = 0.6f

        /** 过密阈值：覆盖度严格大于该值判过密（判据④）。 */
        const val OVER_DENSE_THRESHOLD = 0.9f
    }

    /** 当前点法快照（不可变，外部只读）。 */
    var state: StippleState = StippleState(
        spec = StippleSpec(dotCount = 0, density = 0f),
        coverage = 0f,
        overDense = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkstipplingStage = InkstipplingStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkstipplingMark = InkstipplingMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkstipplingStats = InkstipplingStats.Empty
        private set

    /** 当前点数（已钳制）。 */
    private var dotCount: Int = 0

    /** 当前疏密（已钳制）。 */
    private var density: Float = 0f

    /** 是否已设点数（判据⑥ Empty 口径）。 */
    private var dotsKnown: Boolean = false

    /** 当前覆盖度（快照回读）。 */
    private var coverage: Float = 0f

    /** 当前过密标记（快照回读）。 */
    private var overDense: Boolean = false

    /** 上一帧过密状态：用于 false→true 边沿触发，避免同一记录被两个 setter 重复计次。 */
    private var wasOverDense: Boolean = false

    /** 上一条原始点数；用于判据⑤幂等比对。 */
    private var rawDot: Int? = null

    /** 上一条原始疏密；用于判据⑤幂等比对。 */
    private var rawDensity: Float? = null

    /** 降级置位：发生过 clamped / overDense 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkstipplingEvent): StippleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkstipplingEvent.DataReady -> onDataReady(event.n)
            is InkstipplingEvent.SetDensity -> onSetDensity(event.v)
            InkstipplingEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(n: Int): StippleState {
        if (stage == InkstipplingStage.Failed) {
            return reject()
        }
        dotsKnown = true

        // 判据⑤：连续同点数同疏密幂等，早退不改状态，避免重复累加过密 / 钳制计数。
        val idempotent = rawDot != null && rawDot == n && rawDensity != null && rawDensity == density
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkstipplingMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < DOT_MIN || n > DOT_MAX
        dotCount = n.coerceIn(DOT_MIN, DOT_MAX)
        rawDot = n
        rawDensity = density

        recomputeCoverage()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkstipplingMark.CLAMPED
            }
            overDense -> lastMark = InkstipplingMark.OVER_DENSE
            else -> lastMark = InkstipplingMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDensity(v: Float): StippleState {
        if (stage == InkstipplingStage.Failed) {
            return reject()
        }
        // 判据⑥：未设点数时疏密上报被拒，快照保持 Empty。
        if (!dotsKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("疏密非有限值：$v")
            return state
        }

        // 判据⑤：连续同疏密同点数幂等，早退不改状态。
        val idempotent = rawDensity != null && rawDensity == v && rawDot != null && rawDot == dotCount
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkstipplingMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < DENSITY_MIN || v > DENSITY_MAX
        density = v.coerceIn(DENSITY_MIN, DENSITY_MAX)
        rawDensity = v

        recomputeCoverage()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkstipplingMark.CLAMPED
            }
            overDense -> lastMark = InkstipplingMark.OVER_DENSE
            else -> lastMark = InkstipplingMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): StippleState {
        dotCount = 0
        density = 0f
        dotsKnown = false
        coverage = 0f
        overDense = false
        wasOverDense = false
        rawDot = null
        rawDensity = null
        degraded = false
        stage = InkstipplingStage.Empty
        reason = null
        lastMark = InkstipplingMark.PLAIN
        return publish()
    }

    /** 判据③：coverage = dotCount/3000 × (0.4 + density×0.6)，钳到 [0, 1]；判据④：>0.9 判过密。 */
    private fun recomputeCoverage() {
        val factor = DENSITY_BASE + density * DENSITY_GAIN
        val rawCoverage = dotCount.toFloat() / DOT_DIVISOR * factor
        coverage = rawCoverage.coerceIn(0f, 1f)
        val nextOverDense = coverage > OVER_DENSE_THRESHOLD
        // 合取从属标记：只在 false→true 边沿累计，两个 setter 共用本段判定，同一条记录不双计。
        if (nextOverDense && !wasOverDense) {
            degraded = true
            stats = stats.copy(overDenseCount = stats.overDenseCount + 1)
        }
        wasOverDense = nextOverDense
        overDense = nextOverDense
    }

    private fun refreshStage() {
        if (stage == InkstipplingStage.Failed) {
            return
        }
        stage = when {
            !dotsKnown -> InkstipplingStage.Empty
            degraded -> InkstipplingStage.Degraded
            else -> InkstipplingStage.Ready
        }
    }

    private fun reject(): StippleState {
        lastMark = InkstipplingMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkstipplingStage.Failed
        lastMark = InkstipplingMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): StippleState {
        state = StippleState(
            spec = StippleSpec(dotCount = dotCount, density = density),
            coverage = coverage,
            overDense = overDense,
        )
        return state
    }
}
