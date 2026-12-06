package io.legado.app.core.host.shelffillet

import kotlin.math.min

/**
 * 书架圆角线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，半径钳制、
 * 柔化过渡折算与脱层判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① radiusMm 钳到 [1, 30]，越界计 clamped。
 * - ② transitionAngleDeg 钳到 [10, 90]，越界计 clamped。
 * - ③ softness = min(1, 半径/30×0.6 + 角数/90×0.4)，钳到 [0, 1]。
 * - ④ transitionAngleDeg < 25 时 delaminated=true，计 delaminated。
 * - ⑤ 同半径同角数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / delaminated）/ Empty（未设半径）/ Failed。
 */
class ShelffilletHost {

    private companion object {
        /** 半径下限（判据①）。 */
        const val RADIUS_MIN = 1f

        /** 半径上限（判据①）。 */
        const val RADIUS_MAX = 30f

        /** 角数下限（判据②）。 */
        const val ANGLE_MIN = 10

        /** 角数上限（判据②）。 */
        const val ANGLE_MAX = 90

        /** 半径折算分母：满柔化过渡对应半径 30mm（判据③）。 */
        const val RADIUS_BASE = 30f

        /** 角数折算分母：满柔化过渡对应角数 90 度（判据③）。 */
        const val ANGLE_BASE = 90f

        /** 半径权重（判据③）。 */
        const val RADIUS_WEIGHT = 0.6f

        /** 角数权重（判据③）。 */
        const val ANGLE_WEIGHT = 0.4f

        /** 柔化过渡归一上限（判据③）。 */
        const val SOFTNESS_MAX = 1f

        /** 柔化过渡归一下限（判据③）。 */
        const val SOFTNESS_MIN = 0f

        /** 脱层阈值：角数严格小于该值判脱层（判据④）。 */
        const val DELAM_THRESHOLD = 25
    }

    /** 当前圆角线快照（不可变，外部只读）。 */
    var state: FilletState = FilletState(
        spec = FilletSpec(radiusMm = 0f, transitionAngleDeg = 0),
        softness = 0f,
        delaminated = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelffilletStage = ShelffilletStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelffilletMark = ShelffilletMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelffilletStats = ShelffilletStats.Empty
        private set

    /** 是否已设半径（判据⑥ Empty 口径）。 */
    private var radiusKnown: Boolean = false

    /** 当前归一后的半径。 */
    private var radiusMm: Float = 0f

    /** 当前归一后的过渡角数。 */
    private var angleDeg: Int = 0

    /** 当前柔化过渡归一值（快照回读）。 */
    private var softness: Float = 0f

    /** 当前脱层标记（快照回读）。 */
    private var delaminated: Boolean = false

    /** 降级置位：发生过 clamped / delaminated 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelffilletEvent): FilletState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelffilletEvent.SetRadius -> onSetRadius(event.r)
            is ShelffilletEvent.SetAngle -> onSetAngle(event.n)
            ShelffilletEvent.Reset -> onReset()
        }
    }

    private fun onSetRadius(r: Float): FilletState {
        if (stage == ShelffilletStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("半径非有限值：$r")
            return state
        }

        val clampedRadius = r.coerceIn(RADIUS_MIN, RADIUS_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (radiusKnown && clampedRadius == radiusMm && angleDeg == this.angleDeg) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelffilletMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < RADIUS_MIN || r > RADIUS_MAX
        radiusMm = clampedRadius
        radiusKnown = true
        recompute()

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (delaminated) {
            degraded = true
            stats = stats.copy(delaminatedCount = stats.delaminatedCount + 1)
        }
        lastMark = when {
            clamped -> ShelffilletMark.CLAMPED
            delaminated -> ShelffilletMark.DELAMINATED
            else -> ShelffilletMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAngle(n: Int): FilletState {
        if (stage == ShelffilletStage.Failed) {
            return reject()
        }
        // 判据⑥：未设半径时角数上报被拒，快照保持 Empty。
        if (!radiusKnown) {
            return reject()
        }

        val clampedAngle = n.coerceIn(ANGLE_MIN, ANGLE_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (radiusKnown && clampedAngle == angleDeg && radiusMm == this.radiusMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelffilletMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < ANGLE_MIN || n > ANGLE_MAX
        angleDeg = clampedAngle
        recompute()

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (delaminated) {
            degraded = true
            stats = stats.copy(delaminatedCount = stats.delaminatedCount + 1)
        }
        lastMark = when {
            clamped -> ShelffilletMark.CLAMPED
            delaminated -> ShelffilletMark.DELAMINATED
            else -> ShelffilletMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③④：柔化过渡 = min(1, 半径/30×0.6 + 角数/90×0.4) 钳到 [0,1]；角数 < 25 判脱层。 */
    private fun recompute() {
        val radiusPart = radiusMm / RADIUS_BASE * RADIUS_WEIGHT
        val anglePart = angleDeg.toFloat() / ANGLE_BASE * ANGLE_WEIGHT
        softness = min(SOFTNESS_MAX, (radiusPart + anglePart).coerceIn(SOFTNESS_MIN, SOFTNESS_MAX))
        delaminated = angleDeg < DELAM_THRESHOLD
    }

    private fun onReset(): FilletState {
        radiusMm = 0f
        angleDeg = 0
        radiusKnown = false
        softness = 0f
        delaminated = false
        degraded = false
        stage = ShelffilletStage.Empty
        reason = null
        lastMark = ShelffilletMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelffilletStage.Failed) {
            return
        }
        stage = when {
            !radiusKnown -> ShelffilletStage.Empty
            degraded -> ShelffilletStage.Degraded
            else -> ShelffilletStage.Ready
        }
    }

    private fun reject(): FilletState {
        lastMark = ShelffilletMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelffilletStage.Failed
        lastMark = ShelffilletMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): FilletState {
        state = FilletState(
            spec = FilletSpec(radiusMm = radiusMm, transitionAngleDeg = angleDeg),
            softness = softness,
            delaminated = delaminated,
        )
        return state
    }
}
