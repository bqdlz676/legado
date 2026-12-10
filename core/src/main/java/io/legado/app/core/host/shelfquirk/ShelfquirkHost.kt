package io.legado.app.core.host.shelfquirk

import io.legado.app.core.host.shelfquirk.QuirkSpec
import io.legado.app.core.host.shelfquirk.QuirkState
import io.legado.app.core.host.shelfquirk.ShelfquirkEvent
import io.legado.app.core.host.shelfquirk.ShelfquirkMark
import io.legado.app.core.host.shelfquirk.ShelfquirkStage
import io.legado.app.core.host.shelfquirk.ShelfquirkStats
import kotlin.math.min

/**
 * 书架折角状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，半径 / 角度钳制、
 * 柔化折算与崩角判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① filletRadiusMm 钳到 [0, 25]，越界计 clamped。
 * - ② cornerAngleDeg 钳到 [30, 90]，越界计 clamped。
 * - ③ softening = min(1, radius/25 × 0.6 + (1 − angle/90) × 0.4)，钳到 [0, 1]。
 * - ④ radius < 1mm 且 angle > 85° 时 chipped=true，计 chipped。
 * - ⑤ 同半径同角度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / chipped）/ Empty（未设折角）/ Failed。
 */
class ShelfquirkHost {

    private companion object {
        /** 折角半径下限（毫米，判据①）。 */
        const val RADIUS_MIN = 0f

        /** 折角半径上限（毫米，判据①）。 */
        const val RADIUS_MAX = 25f

        /** 折角角度下限（度，判据②）。 */
        const val ANGLE_MIN = 30f

        /** 折角角度上限（度，判据②）。 */
        const val ANGLE_MAX = 90f

        /** 半径满档基准：25mm 时半径比为 1（判据③）。 */
        const val RADIUS_BASE = 25f

        /** 角度满档基准：90° 时角度比为 1（判据③）。 */
        const val ANGLE_BASE = 90f

        /** 半径项权重（判据③）。 */
        const val RADIUS_WEIGHT = 0.6f

        /** 角度项权重（判据③）。 */
        const val ANGLE_WEIGHT = 0.4f

        /** 柔化下限（判据③）。 */
        const val SOFT_MIN = 0f

        /** 柔化上限（判据③）。 */
        const val SOFT_MAX = 1f

        /** 崩角半径闸门：半径严格小于 1mm（判据④）。 */
        const val CHIP_RADIUS_GATE = 1f

        /** 崩角角度闸门：角度严格大于 85°（判据④）。 */
        const val CHIP_ANGLE_GATE = 85f
    }

    /** 当前折角快照（不可变，外部只读）。 */
    var state: QuirkState = QuirkState(
        spec = QuirkSpec(filletRadiusMm = 0f, cornerAngleDeg = 90f),
        softening = 0f,
        chipped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfquirkStage = ShelfquirkStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfquirkMark = ShelfquirkMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfquirkStats = ShelfquirkStats.Empty
        private set

    /** 当前折角半径（已钳制）。 */
    private var radius: Float = 0f

    /** 当前折角角度（已钳制）。 */
    private var angle: Float = 90f

    /** 是否已设折角半径（判据⑥ Empty 口径）。 */
    private var radiusKnown: Boolean = false

    /** 是否已设折角角度；角度未上报前默认 90° 不参与崩角判定，避免空数据误报。 */
    private var angleKnown: Boolean = false

    /** 当前崩角标记（快照回读）。 */
    private var chipped: Boolean = false

    /** 当前柔化程度（快照回读）。 */
    private var softening: Float = 0f

    /** 上一条原始半径；用于判据⑤幂等比对。 */
    private var rawRadius: Float? = null

    /** 上一条原始角度；用于判据⑤幂等比对。 */
    private var rawAngle: Float? = null

    /** 降级置位：发生过 clamped / chipped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfquirkEvent): QuirkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfquirkEvent.SetRadius -> onSetRadius(event.r)
            is ShelfquirkEvent.SetAngle -> onSetAngle(event.a)
            ShelfquirkEvent.Reset -> onReset()
        }
    }

    private fun onSetRadius(r: Float): QuirkState {
        if (stage == ShelfquirkStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("折角半径非有限值：$r")
            return state
        }
        radiusKnown = true

        // 判据⑤：连续同半径同角度幂等，早退不改状态，避免重复累加崩角 / 钳制计数。
        val idempotent = rawRadius != null && rawRadius == r && rawAngle != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfquirkMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < RADIUS_MIN || r > RADIUS_MAX
        radius = r.coerceIn(RADIUS_MIN, RADIUS_MAX)
        rawRadius = r

        recomputeSoftening()
        refreshChipped()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfquirkMark.CLAMPED
            }
            chipped -> {
                degraded = true
                stats = stats.copy(chippedCount = stats.chippedCount + 1)
                lastMark = ShelfquirkMark.CHIPPED
            }
            else -> lastMark = ShelfquirkMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAngle(a: Float): QuirkState {
        if (stage == ShelfquirkStage.Failed) {
            return reject()
        }
        // 判据⑥：未设折角半径时角度上报被拒，快照保持 Empty。
        if (!radiusKnown) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("折角角度非有限值：$a")
            return state
        }
        angleKnown = true

        // 判据⑤：连续同角度同半径幂等，早退不改状态。
        val idempotent = rawRadius != null && rawAngle != null && rawAngle == a
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfquirkMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < ANGLE_MIN || a > ANGLE_MAX
        angle = a.coerceIn(ANGLE_MIN, ANGLE_MAX)
        rawAngle = a

        recomputeSoftening()
        refreshChipped()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfquirkMark.CLAMPED
            }
            chipped -> {
                degraded = true
                lastMark = ShelfquirkMark.CHIPPED
            }
            else -> lastMark = ShelfquirkMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：柔化 = min(1, radius/25×0.6 + (1 − angle/90)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeSoftening() {
        val radiusPart = radius / RADIUS_BASE * RADIUS_WEIGHT
        val anglePart = (1f - angle / ANGLE_BASE) * ANGLE_WEIGHT
        val rawSoft = radiusPart + anglePart
        softening = min(SOFT_MAX, rawSoft.coerceIn(SOFT_MIN, SOFT_MAX))
    }

    /** 判据④：半径 < 1mm 且角度 > 85° 判崩角；角度未上报前不判，仅在 false→true 跃迁时落账。 */
    private fun refreshChipped() {
        val nextChipped = angleKnown && radius < CHIP_RADIUS_GATE && angle > CHIP_ANGLE_GATE
        if (nextChipped && !chipped) {
            degraded = true
            stats = stats.copy(chippedCount = stats.chippedCount + 1)
        }
        chipped = nextChipped
    }

    private fun onReset(): QuirkState {
        radius = 0f
        angle = 90f
        radiusKnown = false
        angleKnown = false
        chipped = false
        softening = 0f
        rawRadius = null
        rawAngle = null
        degraded = false
        stage = ShelfquirkStage.Empty
        reason = null
        lastMark = ShelfquirkMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfquirkStage.Failed) {
            return
        }
        stage = when {
            !radiusKnown -> ShelfquirkStage.Empty
            degraded -> ShelfquirkStage.Degraded
            else -> ShelfquirkStage.Ready
        }
    }

    private fun reject(): QuirkState {
        lastMark = ShelfquirkMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfquirkStage.Failed
        lastMark = ShelfquirkMark.INVALID
    }

    private fun publish(): QuirkState {
        state = QuirkState(
            spec = QuirkSpec(filletRadiusMm = radius, cornerAngleDeg = angle),
            softening = softening,
            chipped = chipped,
        )
        return state
    }
}
