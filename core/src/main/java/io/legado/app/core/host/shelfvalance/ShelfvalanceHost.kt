package io.legado.app.core.host.shelfvalance

import io.legado.app.core.host.shelfvalance.ShelfvalanceEvent
import io.legado.app.core.host.shelfvalance.ShelfvalanceMark
import io.legado.app.core.host.shelfvalance.ShelfvalanceStage
import io.legado.app.core.host.shelfvalance.ShelfvalanceStats
import io.legado.app.core.host.shelfvalance.ValanceSpec
import io.legado.app.core.host.shelfvalance.ValanceState
import kotlin.math.min

/**
 * 书架挡帘状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，帘长 / 帘重钳制、
 * 遮尘率折算与拖地判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① curtainLengthMm 钳到 [50, 400]，越界计 clamped。
 * - ② curtainWeightG 钳到 [20, 600]，越界计 clamped。
 * - ③ dustShield = min(1, curtainLengthMm/400 × 0.6 + curtainWeightG/600 × 0.4)，钳到 [0, 1]。
 * - ④ curtainLengthMm > 350 且 curtainWeightG > 400 时 dragging=true，计 dragging。
 * - ⑤ 同 length+weight 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / dragging）/ Empty（未设帘长）/ Failed。
 */
class ShelfvalanceHost {

    private companion object {
        /** 帘长下限（判据①）。 */
        const val LENGTH_MIN = 50f

        /** 帘长上限（判据①）。 */
        const val LENGTH_MAX = 400f

        /** 帘重下限（判据②）。 */
        const val WEIGHT_MIN = 20f

        /** 帘重上限（判据②）。 */
        const val WEIGHT_MAX = 600f

        /** 帘长项满档基准（判据③）。 */
        const val LENGTH_BASE = 400f

        /** 帘重项满档基准（判据③）。 */
        const val WEIGHT_BASE = 600f

        /** 帘长项权重（判据③）。 */
        const val LENGTH_WEIGHT = 0.6f

        /** 帘重项权重（判据③）。 */
        const val WEIGHT_WEIGHT = 0.4f

        /** 遮尘率下限（判据③）。 */
        const val SHIELD_MIN = 0f

        /** 遮尘率上限（判据③）。 */
        const val SHIELD_MAX = 1f

        /** 拖地帘长闸门：严格大于（判据④）。 */
        const val DRAG_LENGTH_MIN = 350f

        /** 拖地帘重闸门：严格大于（判据④）。 */
        const val DRAG_WEIGHT_MIN = 400f
    }

    /** 当前挡帘快照（不可变，外部只读）。 */
    var state: ValanceState = ValanceState(
        spec = ValanceSpec(curtainLengthMm = 0f, curtainWeightG = 0f),
        dustShield = 0f,
        dragging = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfvalanceStage = ShelfvalanceStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfvalanceMark = ShelfvalanceMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfvalanceStats = ShelfvalanceStats.Empty
        private set

    /** 当前帘长（已钳制）。 */
    private var curtainLengthMm: Float = 0f

    /** 当前帘重（已钳制）。 */
    private var curtainWeightG: Float = 0f

    /** 是否已设帘长（判据⑥ Empty 口径）。 */
    private var lengthKnown: Boolean = false

    /** 当前拖地标记（快照回读）。 */
    private var dragging: Boolean = false

    /** 当前遮尘率（快照回读）。 */
    private var dustShield: Float = 0f

    /** 上一条原始帘长；用于判据⑤幂等比对。 */
    private var rawLength: Float? = null

    /** 上一条原始帘重；用于判据⑤幂等比对。 */
    private var rawWeight: Float? = null

    /** 降级置位：发生过 clamped / dragging 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfvalanceEvent): ValanceState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfvalanceEvent.SetLength -> onSetLength(event.l)
            is ShelfvalanceEvent.SetWeight -> onSetWeight(event.w)
            ShelfvalanceEvent.Reset -> onReset()
        }
    }

    private fun onSetLength(a: Float): ValanceState {
        if (stage == ShelfvalanceStage.Failed) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("帘长非有限值：$a")
            return state
        }
        lengthKnown = true

        // 判据⑤：连续同帘长同帘重幂等，早退不改状态，避免重复累加拖地 / 钳制计数。
        val idempotent = rawLength != null && rawLength == a && rawWeight != null && rawWeight == curtainWeightG
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfvalanceMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < LENGTH_MIN || a > LENGTH_MAX
        curtainLengthMm = a.coerceIn(LENGTH_MIN, LENGTH_MAX)
        rawLength = a
        rawWeight = curtainWeightG

        recomputeShield()
        settleDragging()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfvalanceMark.CLAMPED
            }
            dragging -> {
                lastMark = ShelfvalanceMark.DRAGGING
            }
            else -> lastMark = ShelfvalanceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWeight(w: Float): ValanceState {
        if (stage == ShelfvalanceStage.Failed) {
            return reject()
        }
        // 判据⑥：未设帘长时帘重上报被拒，快照保持 Empty。
        if (!lengthKnown) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("帘重非有限值：$w")
            return state
        }

        // 判据⑤：连续同帘重同帘长幂等，早退不改状态。
        val idempotent = rawLength != null && rawWeight != null && rawWeight == w
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfvalanceMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < WEIGHT_MIN || w > WEIGHT_MAX
        curtainWeightG = w.coerceIn(WEIGHT_MIN, WEIGHT_MAX)
        rawWeight = w

        recomputeShield()
        settleDragging()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfvalanceMark.CLAMPED
            }
            dragging -> {
                lastMark = ShelfvalanceMark.DRAGGING
            }
            else -> lastMark = ShelfvalanceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ValanceState {
        curtainLengthMm = 0f
        curtainWeightG = 0f
        lengthKnown = false
        dragging = false
        dustShield = 0f
        rawLength = null
        rawWeight = null
        degraded = false
        stage = ShelfvalanceStage.Empty
        reason = null
        lastMark = ShelfvalanceMark.PLAIN
        return publish()
    }

    /** 拖地 = 帘长 >350 且帘重 >400；合取状态边沿触发，仅 false→true 跃迁累计，两侧入口共用。 */
    private fun settleDragging(): Boolean {
        val next = lengthKnown && curtainLengthMm > DRAG_LENGTH_MIN && curtainWeightG > DRAG_WEIGHT_MIN
        if (next && !dragging) {
            degraded = true
            stats = stats.copy(draggingCount = stats.draggingCount + 1)
        }
        dragging = next
        return next
    }

    /** 判据③：帘长项 ×0.6 + 帘重项 ×0.4，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeShield() {
        val lengthPart = curtainLengthMm / LENGTH_BASE
        val weightPart = curtainWeightG / WEIGHT_BASE
        val rawShield = lengthPart * LENGTH_WEIGHT + weightPart * WEIGHT_WEIGHT
        dustShield = min(SHIELD_MAX, rawShield.coerceIn(SHIELD_MIN, SHIELD_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfvalanceStage.Failed) {
            return
        }
        stage = when {
            !lengthKnown -> ShelfvalanceStage.Empty
            degraded -> ShelfvalanceStage.Degraded
            else -> ShelfvalanceStage.Ready
        }
    }

    private fun reject(): ValanceState {
        lastMark = ShelfvalanceMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfvalanceStage.Failed
        lastMark = ShelfvalanceMark.INVALID
    }

    private fun publish(): ValanceState {
        state = ValanceState(
            spec = ValanceSpec(curtainLengthMm = curtainLengthMm, curtainWeightG = curtainWeightG),
            dustShield = dustShield,
            dragging = dragging,
        )
        return state
    }
}
