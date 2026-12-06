package io.legado.app.core.host.shelftholus

import io.legado.app.core.host.shelftholus.ShelftholusEvent
import io.legado.app.core.host.shelftholus.ShelftholusMark
import io.legado.app.core.host.shelftholus.ShelftholusStage
import io.legado.app.core.host.shelftholus.ShelftholusStats
import io.legado.app.core.host.shelftholus.TholusSpec
import io.legado.app.core.host.shelftholus.TholusState
import kotlin.math.min

/**
 * 圆顶饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，穹径 / 分肋数钳制、
 * 收束聚顶度折算与凹陷判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① domeRadiusMm 钳到 [20, 400]，越界计 clamped。
 * - ② ribCount 钳到 [4, 24]，越界计 clamped。
 * - ③ convergence = min(1, 半径/400×0.5 + 肋数/24×0.5)，钳到 [0, 1]。
 * - ④ domeRadiusMm < ribCount×8 时 sunken = true，计 sunken。
 * - ⑤ 同半径同肋数重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / sunken）/ Empty（未设穹径）/ Failed。
 */
class ShelftholusHost {

    private companion object {
        /** 穹顶半径下限（毫米，判据①）。 */
        const val RADIUS_MIN = 20f

        /** 穹顶半径上限（毫米，判据①）。 */
        const val RADIUS_MAX = 400f

        /** 分肋数下限（判据②）。 */
        const val RIBS_MIN = 4

        /** 分肋数上限（判据②）。 */
        const val RIBS_MAX = 24

        /** 半径折算分母：满聚顶对应半径 400mm（判据③）。 */
        const val RADIUS_BASE = 400f

        /** 半径项权重（判据③）。 */
        const val RADIUS_WEIGHT = 0.5f

        /** 肋数折算分母：满聚顶对应肋数 24（判据③）。 */
        const val RIBS_BASE = 24f

        /** 肋数项权重（判据③）。 */
        const val RIBS_WEIGHT = 0.5f

        /** 收束聚顶度归一上限（判据③）。 */
        const val CONVERGENCE_MAX = 1f

        /** 凹陷换算系数：肋数×8 为半径下限闸门（判据④）。 */
        const val SUNKEN_PER_RIB = 8f
    }

    /** 当前圆顶饰快照（不可变，外部只读）。 */
    var state: TholusState = TholusState(
        spec = TholusSpec(domeRadiusMm = RADIUS_MIN, ribCount = RIBS_MIN),
        convergence = 0f,
        sunken = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelftholusStage = ShelftholusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelftholusMark = ShelftholusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelftholusStats = ShelftholusStats.Empty
        private set

    /** 当前穹顶半径（已钳制）。 */
    private var radius: Float = RADIUS_MIN

    /** 当前分肋数（已钳制）。 */
    private var ribs: Int = RIBS_MIN

    /** 是否已设穹径（判据⑥ Empty 口径）。 */
    private var radiusKnown: Boolean = false

    /** 是否已设分肋数；未设前不触发凹陷标记，避免空数据误报。 */
    private var ribsKnown: Boolean = false

    /** 当前凹陷标记（快照回读）。 */
    private var sunken: Boolean = false

    /** 当前收束聚顶度（快照回读）。 */
    private var convergence: Float = 0f

    /** 上一条原始穹径；用于判据⑤幂等比对。 */
    private var rawRadius: Float? = null

    /** 上一条原始肋数；用于判据⑤幂等比对。 */
    private var rawRibs: Int? = null

    /** 降级置位：发生过 clamped / sunken 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelftholusEvent): TholusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelftholusEvent.SetRadius -> onSetRadius(event.v)
            is ShelftholusEvent.SetRibs -> onSetRibs(event.n)
            ShelftholusEvent.Reset -> onReset()
        }
    }

    private fun onSetRadius(v: Float): TholusState {
        if (stage == ShelftholusStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("穹顶半径非有限值：$v")
            return state
        }

        // 判据⑤：连续同半径同肋数幂等，早退不改状态，避免重复累加钳制 / 凹陷计数。
        val idempotent = rawRadius != null && rawRibs != null && rawRadius == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelftholusMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RADIUS_MIN || v > RADIUS_MAX
        radius = v.coerceIn(RADIUS_MIN, RADIUS_MAX)
        rawRadius = v
        radiusKnown = true

        recomputeConvergence()
        // 凹陷由肋数闸门共同判定：半径事件只回读快照标记，不重复累计凹陷计数，避免同态双计。
        sunken = ribsKnown && isSunken()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelftholusMark.CLAMPED
            }
            sunken -> {
                degraded = true
                lastMark = ShelftholusMark.SUNKEN
            }
            else -> lastMark = ShelftholusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRibs(n: Int): TholusState {
        if (stage == ShelftholusStage.Failed) {
            return reject()
        }
        // 判据⑥：未设穹径时肋数上报被拒，快照保持 Empty。
        if (!radiusKnown) {
            return reject()
        }
        ribsKnown = true

        val idempotent = rawRadius != null && rawRibs != null && rawRibs == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelftholusMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < RIBS_MIN || n > RIBS_MAX
        ribs = n.coerceIn(RIBS_MIN, RIBS_MAX)
        rawRibs = n

        recomputeConvergence()
        sunken = isSunken()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelftholusMark.CLAMPED
            }
            sunken -> {
                degraded = true
                stats = stats.copy(sunkenCount = stats.sunkenCount + 1)
                lastMark = ShelftholusMark.SUNKEN
            }
            else -> lastMark = ShelftholusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：半径项 ×0.5 + 肋数项 ×0.5，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeConvergence() {
        val radiusTerm = radius / RADIUS_BASE * RADIUS_WEIGHT
        val ribsTerm = ribs.toFloat() / RIBS_BASE * RIBS_WEIGHT
        val rawConvergence = radiusTerm + ribsTerm
        convergence = min(CONVERGENCE_MAX, rawConvergence.coerceIn(0f, CONVERGENCE_MAX))
    }

    /** 判据④：穹径严格小于 肋数×8 才判凹陷。 */
    private fun isSunken(): Boolean {
        return radius < ribs * SUNKEN_PER_RIB
    }

    private fun onReset(): TholusState {
        radius = RADIUS_MIN
        ribs = RIBS_MIN
        radiusKnown = false
        ribsKnown = false
        sunken = false
        convergence = 0f
        rawRadius = null
        rawRibs = null
        degraded = false
        stage = ShelftholusStage.Empty
        reason = null
        lastMark = ShelftholusMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelftholusStage.Failed) {
            return
        }
        stage = when {
            !radiusKnown -> ShelftholusStage.Empty
            degraded -> ShelftholusStage.Degraded
            else -> ShelftholusStage.Ready
        }
    }

    private fun reject(): TholusState {
        lastMark = ShelftholusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelftholusStage.Failed
        lastMark = ShelftholusMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): TholusState {
        state = TholusState(
            spec = TholusSpec(domeRadiusMm = radius, ribCount = ribs),
            convergence = convergence,
            sunken = sunken,
        )
        return state
    }
}
