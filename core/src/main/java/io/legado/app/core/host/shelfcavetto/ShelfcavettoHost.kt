package io.legado.app.core.host.shelfcavetto

import io.legado.app.core.host.shelfcavetto.CavettoSpec
import io.legado.app.core.host.shelfcavetto.CavettoState
import io.legado.app.core.host.shelfcavetto.ShelfcavettoEvent
import io.legado.app.core.host.shelfcavetto.ShelfcavettoMark
import io.legado.app.core.host.shelfcavetto.ShelfcavettoStage
import io.legado.app.core.host.shelfcavetto.ShelfcavettoStats
import kotlin.math.min

/**
 * 凹弧线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，弧半径 / 出挑深度钳制、
 * 阴影层次折算与啃边判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① radiusMm 钳到 [3, 60]，越界计 clamped。
 * - ② projectionMm 钳到 [2, 40]，越界计 clamped。
 * - ③ shading = min(1, 半径/60×0.5 + 出挑/40×0.5)，钳到 [0, 1]。
 * - ④ projectionMm > radiusMm 时 nicked=true，计 nicked。
 * - ⑤ 同半径同出挑幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / nicked）/ Empty（未设弧半径）/ Failed。
 */
class ShelfcavettoHost {

    private companion object {
        /** 弧半径下限（毫米，判据①）。 */
        const val RADIUS_MIN = 3f

        /** 弧半径上限（毫米，判据①）。 */
        const val RADIUS_MAX = 60f

        /** 出挑深度下限（毫米，判据②）。 */
        const val PROJ_MIN = 2f

        /** 出挑深度上限（毫米，判据②）。 */
        const val PROJ_MAX = 40f

        /** 弧半径满档基准：60mm 时半径项为 1（判据③）。 */
        const val RADIUS_BASE = 60f

        /** 弧半径项权重（判据③）。 */
        const val RADIUS_WEIGHT = 0.5f

        /** 出挑满档基准：40mm 时出挑项为 1（判据③）。 */
        const val PROJ_BASE = 40f

        /** 出挑项权重（判据③）。 */
        const val PROJ_WEIGHT = 0.5f

        /** 阴影层次下限（判据③）。 */
        const val SHADE_MIN = 0f

        /** 阴影层次上限（判据③）。 */
        const val SHADE_MAX = 1f
    }

    /** 当前线脚快照（不可变，外部只读）。 */
    var state: CavettoState = CavettoState(
        spec = CavettoSpec(radiusMm = RADIUS_MIN, projectionMm = PROJ_MIN),
        shading = 0f,
        nicked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfcavettoStage = ShelfcavettoStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfcavettoMark = ShelfcavettoMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcavettoStats = ShelfcavettoStats.Empty
        private set

    /** 当前弧半径（已钳制）。 */
    private var radius: Float = RADIUS_MIN

    /** 当前出挑深度（已钳制）。 */
    private var projection: Float = PROJ_MIN

    /** 是否已设弧半径（判据⑥ Empty 口径）。 */
    private var radiusKnown: Boolean = false

    /** 是否已设出挑深度；未设前默认下限不触发啃边标记，避免空数据误报。 */
    private var projectionKnown: Boolean = false

    /** 当前啃边标记（快照回读）。 */
    private var nicked: Boolean = false

    /** 当前阴影层次（快照回读）。 */
    private var shading: Float = 0f

    /** 上一条原始弧半径；用于判据⑤幂等比对。 */
    private var rawRadius: Float? = null

    /** 上一条原始出挑深度；用于判据⑤幂等比对。 */
    private var rawProjection: Float? = null

    /** 降级置位：发生过 clamped / nicked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcavettoEvent): CavettoState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfcavettoEvent.SetRadius -> onSetRadius(event.v)
            is ShelfcavettoEvent.SetProjection -> onSetProjection(event.v)
            ShelfcavettoEvent.Reset -> onReset()
        }
    }

    private fun onSetRadius(v: Float): CavettoState {
        if (stage == ShelfcavettoStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("弧半径非有限值：$v")
            return state
        }
        radiusKnown = true

        // 判据⑤：连续同半径同出挑幂等，早退不改状态，避免重复累加啃边 / 钳制计数。
        val idempotent = rawRadius != null && rawRadius == v && rawProjection != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcavettoMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RADIUS_MIN || v > RADIUS_MAX
        radius = v.coerceIn(RADIUS_MIN, RADIUS_MAX)
        rawRadius = v

        recomputeShading()
        nicked = projection > radius
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcavettoMark.CLAMPED
            }
            nicked -> {
                degraded = true
                stats = stats.copy(nickedCount = stats.nickedCount + 1)
                lastMark = ShelfcavettoMark.NICKED
            }
            else -> lastMark = ShelfcavettoMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetProjection(v: Float): CavettoState {
        if (stage == ShelfcavettoStage.Failed) {
            return reject()
        }
        // 判据⑥：未设弧半径时出挑深度上报被拒，快照保持 Empty。
        if (!radiusKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("出挑深度非有限值：$v")
            return state
        }
        projectionKnown = true

        // 判据⑤：连续同出挑同半径幂等，早退不改状态。
        val idempotent = rawRadius != null && rawProjection != null && rawProjection == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcavettoMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < PROJ_MIN || v > PROJ_MAX
        projection = v.coerceIn(PROJ_MIN, PROJ_MAX)
        rawProjection = v

        recomputeShading()
        nicked = projection > radius
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcavettoMark.CLAMPED
            }
            nicked -> {
                degraded = true
                stats = stats.copy(nickedCount = stats.nickedCount + 1)
                lastMark = ShelfcavettoMark.NICKED
            }
            else -> lastMark = ShelfcavettoMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：阴影层次 = min(1, 半径/60×0.5 + 出挑/40×0.5)，再钳到 [0, 1]。 */
    private fun recomputeShading() {
        val radiusPart = radius / RADIUS_BASE * RADIUS_WEIGHT
        val projPart = projection / PROJ_BASE * PROJ_WEIGHT
        val rawShading = radiusPart + projPart
        shading = min(SHADE_MAX, rawShading.coerceIn(SHADE_MIN, SHADE_MAX))
    }

    private fun onReset(): CavettoState {
        radius = RADIUS_MIN
        projection = PROJ_MIN
        radiusKnown = false
        projectionKnown = false
        nicked = false
        shading = 0f
        rawRadius = null
        rawProjection = null
        degraded = false
        stage = ShelfcavettoStage.Empty
        reason = null
        lastMark = ShelfcavettoMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfcavettoStage.Failed) {
            return
        }
        stage = when {
            !radiusKnown -> ShelfcavettoStage.Empty
            degraded -> ShelfcavettoStage.Degraded
            else -> ShelfcavettoStage.Ready
        }
    }

    private fun reject(): CavettoState {
        lastMark = ShelfcavettoMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfcavettoStage.Failed
        lastMark = ShelfcavettoMark.INVALID
    }

    private fun publish(): CavettoState {
        state = CavettoState(
            spec = CavettoSpec(radiusMm = radius, projectionMm = projection),
            shading = shading,
            nicked = nicked,
        )
        return state
    }
}
