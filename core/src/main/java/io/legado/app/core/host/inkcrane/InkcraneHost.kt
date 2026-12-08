package io.legado.app.core.host.inkcrane

import io.legado.app.core.host.inkcrane.InkcraneEvent
import io.legado.app.core.host.inkcrane.InkcraneMark
import io.legado.app.core.host.inkcrane.InkcraneStage
import io.legado.app.core.host.inkcrane.InkcraneStats
import io.legado.app.core.host.inkcrane.CraneSpec
import io.legado.app.core.host.inkcrane.CraneState
import kotlin.math.abs
import kotlin.math.min

/**
 * 墨鹤状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，颈角 / 墨浓钳制、
 * 优雅度折算与走形判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① neckAngleDeg 钳到 [0, 90]，越界计 clamped。
 * - ② inkDensity 钳到 [0, 1]，越界计 clamped。
 * - ③ elegance = min(1, (1 - |neckAngleDeg - 50| / 50) × 0.6 + (1 - inkDensity) × 0.4)，钳到 [0, 1]。
 * - ④ elegance < 0.3 时 distorted=true，计 distorted。
 * - ⑤ 同 neck+density 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / distorted）/ Empty（未设颈角）/ Failed。
 */
class InkcraneHost {

    private companion object {
        /** 颈角下限（判据①）。 */
        const val NECK_MIN = 0f

        /** 颈角上限（判据①）。 */
        const val NECK_MAX = 90f

        /** 墨浓下限（判据②）。 */
        const val DENSITY_MIN = 0f

        /** 墨浓上限（判据②）。 */
        const val DENSITY_MAX = 1f

        /** 颈角理想姿态：50 度时颈角项为 1（判据③）。 */
        const val NECK_IDEAL = 50f

        /** 颈角项满档基准（判据③）。 */
        const val NECK_BASE = 50f

        /** 颈角项权重（判据③）。 */
        const val NECK_WEIGHT = 0.6f

        /** 墨浓项权重（判据③）。 */
        const val DENSITY_WEIGHT = 0.4f

        /** 优雅度下限（判据③）。 */
        const val ELEGANCE_MIN = 0f

        /** 优雅度上限（判据③）。 */
        const val ELEGANCE_MAX = 1f

        /** 走形阈值：优雅度严格小于该值判走形（判据④）。 */
        const val DISTORT_THRESHOLD = 0.3f
    }

    /** 当前墨鹤快照（不可变，外部只读）。 */
    var state: CraneState = CraneState(
        spec = CraneSpec(neckAngleDeg = 0f, inkDensity = 0f),
        elegance = 0f,
        distorted = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkcraneStage = InkcraneStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkcraneMark = InkcraneMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkcraneStats = InkcraneStats.Empty
        private set

    /** 当前颈角（已钳制）。 */
    private var neckAngleDeg: Float = 0f

    /** 当前墨浓（已钳制）。 */
    private var inkDensity: Float = 0f

    /** 是否已设颈角（判据⑥ Empty 口径）。 */
    private var neckKnown: Boolean = false

    /** 当前走形标记（快照回读）。 */
    private var distorted: Boolean = false

    /** 当前优雅度（快照回读）。 */
    private var elegance: Float = 0f

    /** 上一条原始颈角；用于判据⑤幂等比对。 */
    private var rawNeck: Float? = null

    /** 上一条原始墨浓；用于判据⑤幂等比对。 */
    private var rawDensity: Float? = null

    /** 降级置位：发生过 clamped / distorted 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkcraneEvent): CraneState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkcraneEvent.SetNeck -> onSetNeck(event.a)
            is InkcraneEvent.SetDensity -> onSetDensity(event.d)
            InkcraneEvent.Reset -> onReset()
        }
    }

    private fun onSetNeck(a: Float): CraneState {
        if (stage == InkcraneStage.Failed) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("颈角非有限值：$a")
            return state
        }
        neckKnown = true

        // 判据⑤：连续同颈角同墨浓幂等，早退不改状态，避免重复累加走形 / 钳制计数。
        val idempotent = rawNeck != null && rawNeck == a && rawDensity != null && rawDensity == inkDensity
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcraneMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < NECK_MIN || a > NECK_MAX
        neckAngleDeg = a.coerceIn(NECK_MIN, NECK_MAX)
        rawNeck = a
        rawDensity = inkDensity

        recomputeElegance()
        distorted = elegance < DISTORT_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkcraneMark.CLAMPED
            }
            distorted -> {
                degraded = true
                stats = stats.copy(distortedCount = stats.distortedCount + 1)
                lastMark = InkcraneMark.DISTORTED
            }
            else -> lastMark = InkcraneMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDensity(d: Float): CraneState {
        if (stage == InkcraneStage.Failed) {
            return reject()
        }
        // 判据⑥：未设颈角时墨浓上报被拒，快照保持 Empty。
        if (!neckKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("墨浓非有限值：$d")
            return state
        }

        // 判据⑤：连续同墨浓同颈角幂等，早退不改状态。
        val idempotent = rawNeck != null && rawDensity != null && rawDensity == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcraneMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DENSITY_MIN || d > DENSITY_MAX
        inkDensity = d.coerceIn(DENSITY_MIN, DENSITY_MAX)
        rawDensity = d

        recomputeElegance()
        distorted = elegance < DISTORT_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkcraneMark.CLAMPED
            }
            distorted -> {
                degraded = true
                stats = stats.copy(distortedCount = stats.distortedCount + 1)
                lastMark = InkcraneMark.DISTORTED
            }
            else -> lastMark = InkcraneMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CraneState {
        neckAngleDeg = 0f
        inkDensity = 0f
        neckKnown = false
        distorted = false
        elegance = 0f
        rawNeck = null
        rawDensity = null
        degraded = false
        stage = InkcraneStage.Empty
        reason = null
        lastMark = InkcraneMark.PLAIN
        return publish()
    }

    /** 判据③：颈角项 ×0.6 + 墨浓项 ×0.4，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeElegance() {
        val neckPart = 1f - abs(neckAngleDeg - NECK_IDEAL) / NECK_BASE
        val densityPart = 1f - inkDensity
        val rawElegance = neckPart * NECK_WEIGHT + densityPart * DENSITY_WEIGHT
        elegance = min(ELEGANCE_MAX, rawElegance.coerceIn(ELEGANCE_MIN, ELEGANCE_MAX))
    }

    private fun refreshStage() {
        if (stage == InkcraneStage.Failed) {
            return
        }
        stage = when {
            !neckKnown -> InkcraneStage.Empty
            degraded -> InkcraneStage.Degraded
            else -> InkcraneStage.Ready
        }
    }

    private fun reject(): CraneState {
        lastMark = InkcraneMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkcraneStage.Failed
        lastMark = InkcraneMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): CraneState {
        state = CraneState(
            spec = CraneSpec(neckAngleDeg = neckAngleDeg, inkDensity = inkDensity),
            elegance = elegance,
            distorted = distorted,
        )
        return state
    }
}
