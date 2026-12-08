package io.legado.app.core.host.shelfbevel

import io.legado.app.core.host.shelfbevel.BevelSpec
import io.legado.app.core.host.shelfbevel.BevelState
import io.legado.app.core.host.shelfbevel.ShelfbevelEvent
import io.legado.app.core.host.shelfbevel.ShelfbevelMark
import io.legado.app.core.host.shelfbevel.ShelfbevelStage
import io.legado.app.core.host.shelfbevel.ShelfbevelStats
import kotlin.math.min

/**
 * 书架斜边状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，斜边宽 / 斜角钳制、
 * 视觉轻量折算与失衡判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bevelWidthMm 钳到 [0, 30]，越界计 clamped。
 * - ② bevelAngleDeg 钳到 [10, 80]，越界计 clamped。
 * - ③ lightness = min(1, bevelWidthMm/30 × 0.6 + bevelAngleDeg/80 × 0.4)，钳到 [0, 1]。
 * - ④ bevelAngleDeg < 25 且 bevelWidthMm > 20 时 unbalanced=true，计 unbalanced。
 * - ⑤ 同宽同角幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / unbalanced）/ Empty（未设斜边）/ Failed。
 */
class ShelfbevelHost {

    private companion object {
        /** 斜边宽下限（毫米，判据①）。 */
        const val WIDTH_MIN = 0f

        /** 斜边宽上限（毫米，判据①）。 */
        const val WIDTH_MAX = 30f

        /** 斜角下限（度，判据②）。 */
        const val ANGLE_MIN = 10f

        /** 斜角上限（度，判据②）。 */
        const val ANGLE_MAX = 80f

        /** 斜边宽满档基准：30mm 时宽比为 1（判据③）。 */
        const val WIDTH_BASE = 30f

        /** 斜角满档基准：80 度时角比为 1（判据③）。 */
        const val ANGLE_BASE = 80f

        /** 斜边宽项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.6f

        /** 斜角项权重（判据③）。 */
        const val ANGLE_WEIGHT = 0.4f

        /** 轻量下限（判据③）。 */
        const val LIGHT_MIN = 0f

        /** 轻量上限（判据③）。 */
        const val LIGHT_MAX = 1f

        /** 失衡斜角闸门：斜角严格小于 25 度才参与失衡（判据④）。 */
        const val UNBALANCED_ANGLE_GATE = 25f

        /** 失衡宽度闸门：斜边宽严格大于 20mm 才参与失衡（判据④）。 */
        const val UNBALANCED_WIDTH_GATE = 20f
    }

    /** 当前斜边快照（不可变，外部只读）。 */
    var state: BevelState = BevelState(
        spec = BevelSpec(bevelWidthMm = WIDTH_MIN, bevelAngleDeg = ANGLE_MIN),
        lightness = 0f,
        unbalanced = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfbevelStage = ShelfbevelStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfbevelMark = ShelfbevelMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfbevelStats = ShelfbevelStats.Empty
        private set

    /** 当前斜边宽（已钳制）。 */
    private var widthMm: Float = WIDTH_MIN

    /** 当前斜角（已钳制）。 */
    private var angleDeg: Float = ANGLE_MIN

    /** 是否已设斜边宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 是否已设斜角；未设前不触发失衡标记，避免空数据误报。 */
    private var angleKnown: Boolean = false

    /** 当前失衡标记（快照回读）。 */
    private var unbalanced: Boolean = false

    /** 当前视觉轻量（快照回读）。 */
    private var lightness: Float = 0f

    /** 上一条原始斜边宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始斜角；用于判据⑤幂等比对。 */
    private var rawAngle: Float? = null

    /** 降级置位：发生过 clamped / unbalanced 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfbevelEvent): BevelState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfbevelEvent.SetWidth -> onSetWidth(event.w)
            is ShelfbevelEvent.SetAngle -> onSetAngle(event.a)
            ShelfbevelEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(w: Float): BevelState {
        if (stage == ShelfbevelStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("斜边宽非有限值：$w")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同宽同角幂等，早退不改状态，避免重复累加失衡 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == w && rawAngle != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfbevelMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        widthMm = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = w

        recomputeLightness()
        // 失衡由角宽合取判定：边沿触发，仅 false→true 跃迁累计，两侧入口共用。
        settleUnbalanced()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfbevelMark.CLAMPED
        } else {
            lastMark = ShelfbevelMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAngle(a: Float): BevelState {
        if (stage == ShelfbevelStage.Failed) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("斜角非有限值：$a")
            return state
        }
        // 判据⑥：未设斜边宽时斜角上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }
        angleKnown = true

        // 判据⑤：连续同角同宽幂等，早退不改状态。
        val idempotent = rawWidth != null && rawAngle != null && rawAngle == a
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfbevelMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < ANGLE_MIN || a > ANGLE_MAX
        angleDeg = a.coerceIn(ANGLE_MIN, ANGLE_MAX)
        rawAngle = a

        recomputeLightness()
        settleUnbalanced()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfbevelMark.CLAMPED
            }
            unbalanced -> {
                lastMark = ShelfbevelMark.UNBALANCED
            }
            else -> lastMark = ShelfbevelMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 失衡 = 角 < 25 且宽 > 20；合取状态边沿触发，仅 false→true 跃迁累计，两侧入口共用。 */
    private fun settleUnbalanced(): Boolean {
        val next = angleKnown && angleDeg < UNBALANCED_ANGLE_GATE && widthMm > UNBALANCED_WIDTH_GATE
        if (next && !unbalanced) {
            degraded = true
            stats = stats.copy(unbalancedCount = stats.unbalancedCount + 1)
        }
        unbalanced = next
        return next
    }

    /** 判据③：轻量 = min(1, 宽/30×0.6 + 角/80×0.4)，再钳到 [0, 1]。 */
    private fun recomputeLightness() {
        val widthPart = widthMm / WIDTH_BASE * WIDTH_WEIGHT
        val anglePart = angleDeg / ANGLE_BASE * ANGLE_WEIGHT
        val rawLightness = widthPart + anglePart
        lightness = min(LIGHT_MAX, rawLightness.coerceIn(LIGHT_MIN, LIGHT_MAX))
    }

    private fun onReset(): BevelState {
        widthMm = WIDTH_MIN
        angleDeg = ANGLE_MIN
        widthKnown = false
        angleKnown = false
        unbalanced = false
        lightness = 0f
        rawWidth = null
        rawAngle = null
        degraded = false
        stage = ShelfbevelStage.Empty
        reason = null
        lastMark = ShelfbevelMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfbevelStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ShelfbevelStage.Empty
            degraded -> ShelfbevelStage.Degraded
            else -> ShelfbevelStage.Ready
        }
    }

    private fun reject(): BevelState {
        lastMark = ShelfbevelMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfbevelStage.Failed
        lastMark = ShelfbevelMark.INVALID
    }

    private fun publish(): BevelState {
        state = BevelState(
            spec = BevelSpec(bevelWidthMm = widthMm, bevelAngleDeg = angleDeg),
            lightness = lightness,
            unbalanced = unbalanced,
        )
        return state
    }
}
