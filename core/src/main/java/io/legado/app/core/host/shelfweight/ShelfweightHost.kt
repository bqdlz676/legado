package io.legado.app.core.host.shelfweight

import io.legado.app.core.host.shelfweight.ShelfweightEvent
import io.legado.app.core.host.shelfweight.ShelfweightMark
import io.legado.app.core.host.shelfweight.ShelfweightStage
import io.legado.app.core.host.shelfweight.ShelfweightStats
import io.legado.app.core.host.shelfweight.WeightSpec
import io.legado.app.core.host.shelfweight.WeightState
import kotlin.math.min

/**
 * 书架压书石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，石重 / 堆高钳制、
 * 压稳折算与过载判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① stoneMassKg 钳到 [0.5, 5]，越界计 clamped。
 * - ② stackHeightMm 钳到 [50, 400]，越界计 clamped。
 * - ③ steadiness = min(1, stoneMassKg/5 × 0.6 + (1 − stackHeightMm/400) × 0.4)，钳到 [0, 1]。
 * - ④ stackHeightMm > 320 时 overloaded=true，计 overloaded。
 * - ⑤ 同重同高幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / overloaded）/ Empty（未设石重）/ Failed。
 */
class ShelfweightHost {

    private companion object {
        /** 石重下限（kg，判据①）。 */
        const val MASS_MIN = 0.5f

        /** 石重上限（kg，判据①）。 */
        const val MASS_MAX = 5f

        /** 堆高下限（mm，判据②）。 */
        const val HEIGHT_MIN = 50f

        /** 堆高上限（mm，判据②）。 */
        const val HEIGHT_MAX = 400f

        /** 石重满档除数（判据③）。 */
        const val MASS_DIV = 5f

        /** 堆高满档除数（判据③）。 */
        const val HEIGHT_DIV = 400f

        /** 石重项权重（判据③）。 */
        const val MASS_WEIGHT = 0.6f

        /** 堆高项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.4f

        /** 压稳度下限（判据③）。 */
        const val STEADY_MIN = 0f

        /** 压稳度上限（判据③）。 */
        const val STEADY_MAX = 1f

        /** 过载闸门：严格大于才过载（判据④）。 */
        const val OVERLOAD_GATE = 320f
    }

    /** 当前压书石快照（不可变，外部只读）。 */
    var state: WeightState = WeightState(
        spec = WeightSpec(stoneMassKg = 0f, stackHeightMm = 0f),
        steadiness = 0f,
        overloaded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfweightStage = ShelfweightStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfweightMark = ShelfweightMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfweightStats = ShelfweightStats.Empty
        private set

    /** 当前石重（已钳制）。 */
    private var mass: Float = 0f

    /** 当前堆高（已钳制）。 */
    private var height: Float = 0f

    /** 是否已设石重（判据⑥ Empty 口径）。 */
    private var massKnown: Boolean = false

    /** 当前过载标记（快照回读）。 */
    private var overloaded: Boolean = false

    /** 当前压稳度（快照回读）。 */
    private var steadiness: Float = 0f

    /** 上一条原始石重；用于判据⑤幂等比对。 */
    private var rawMass: Float? = null

    /** 上一条原始堆高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 降级置位：发生过 clamped / overloaded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfweightEvent): WeightState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfweightEvent.SetMass -> onSetMass(event.m)
            is ShelfweightEvent.SetStack -> onSetStack(event.h)
            ShelfweightEvent.Reset -> onReset()
        }
    }

    private fun onSetMass(m: Float): WeightState {
        if (stage == ShelfweightStage.Failed) {
            return reject()
        }
        if (m.isNaN() || m.isInfinite()) {
            fail("石重非有限值：$m")
            return state
        }
        massKnown = true

        // 判据⑤：连续同重同高幂等，早退不改状态，避免重复累加过载 / 钳制计数。
        val idempotent = rawMass != null && rawMass == m && rawHeight != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfweightMark.IDEMPOTENT
            return publish()
        }

        val clamped = m < MASS_MIN || m > MASS_MAX
        mass = m.coerceIn(MASS_MIN, MASS_MAX)
        rawMass = m

        recomputeSteadiness()
        overloaded = height > OVERLOAD_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfweightMark.CLAMPED
            }
            overloaded -> {
                degraded = true
                stats = stats.copy(overloadedCount = stats.overloadedCount + 1)
                lastMark = ShelfweightMark.OVERLOADED
            }
            else -> lastMark = ShelfweightMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetStack(h: Float): WeightState {
        if (stage == ShelfweightStage.Failed) {
            return reject()
        }
        // 判据⑥：未设石重时堆高上报被拒，快照保持 Empty。
        if (!massKnown) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("堆高非有限值：$h")
            return state
        }

        // 判据⑤：连续同高同重幂等，早退不改状态。
        val idempotent = rawMass != null && rawHeight != null && rawHeight == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfweightMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        height = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = h

        recomputeSteadiness()
        overloaded = height > OVERLOAD_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfweightMark.CLAMPED
            }
            overloaded -> {
                degraded = true
                stats = stats.copy(overloadedCount = stats.overloadedCount + 1)
                lastMark = ShelfweightMark.OVERLOADED
            }
            else -> lastMark = ShelfweightMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): WeightState {
        mass = 0f
        height = 0f
        massKnown = false
        overloaded = false
        steadiness = 0f
        rawMass = null
        rawHeight = null
        degraded = false
        stage = ShelfweightStage.Empty
        reason = null
        lastMark = ShelfweightMark.PLAIN
        return publish()
    }

    /** 判据③：石重项 ×0.6 + 堆高项 ×0.4，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeSteadiness() {
        val massPart = mass / MASS_DIV * MASS_WEIGHT
        val heightPart = (1f - height / HEIGHT_DIV) * HEIGHT_WEIGHT
        val rawSteady = massPart + heightPart
        steadiness = min(STEADY_MAX, rawSteady.coerceIn(STEADY_MIN, STEADY_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfweightStage.Failed) {
            return
        }
        stage = when {
            !massKnown -> ShelfweightStage.Empty
            degraded -> ShelfweightStage.Degraded
            else -> ShelfweightStage.Ready
        }
    }

    private fun reject(): WeightState {
        lastMark = ShelfweightMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfweightStage.Failed
        lastMark = ShelfweightMark.INVALID
    }

    private fun publish(): WeightState {
        state = WeightState(
            spec = WeightSpec(stoneMassKg = mass, stackHeightMm = height),
            steadiness = steadiness,
            overloaded = overloaded,
        )
        return state
    }
}
