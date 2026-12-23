package io.legado.app.core.host.inkultramarine

import io.legado.app.core.host.inkultramarine.InkultramarineEvent
import io.legado.app.core.host.inkultramarine.InkultramarineMark
import io.legado.app.core.host.inkultramarine.InkultramarineStage
import io.legado.app.core.host.inkultramarine.InkultramarineStats
import io.legado.app.core.host.inkultramarine.UltramarineSpec
import io.legado.app.core.host.inkultramarine.UltramarineState
import kotlin.math.min

/**
 * 群青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度 / 研磨时长钳制、
 * 发色深度折算与返碱判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① purity 钳到 [0, 1]，越界计 clamped。
 * - ② grindHours 钳到 [0, 24]，越界计 clamped。
 * - ③ depth = min(1, 纯度×0.7 + 时长/24×0.3)，钳到 [0, 1]。
 * - ④ grindHours > 12 时 effloresced=true，计 effloresced。
 * - ⑤ 同纯同时长幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / effloresced）/ Empty（未设纯度）/ Failed。
 */
class InkultramarineHost {

    private companion object {
        /** 纯度下限（判据①）。 */
        const val PURITY_MIN = 0f

        /** 纯度上限（判据①）。 */
        const val PURITY_MAX = 1f

        /** 纯度项权重（判据③）。 */
        const val PURITY_WEIGHT = 0.7f

        /** 研磨时长下限（小时，判据②）。 */
        const val HOUR_MIN = 0f

        /** 研磨时长上限（小时，判据②）。 */
        const val HOUR_MAX = 24f

        /** 时长折算基准：24 小时时时长项为 1（判据③）。 */
        const val HOUR_BASE = 24f

        /** 时长项权重（判据③）。 */
        const val HOUR_WEIGHT = 0.3f

        /** 发色深度下限（判据③）。 */
        const val DEPTH_MIN = 0f

        /** 发色深度上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 返碱时长闸门：研磨时长严格大于 12 小时才计入（判据④）。 */
        const val EFFLO_GATE = 12f
    }

    /** 当前群青墨快照（不可变，外部只读）。 */
    var state: UltramarineState = UltramarineState(
        spec = UltramarineSpec(purity = PURITY_MIN, grindHours = HOUR_MIN),
        depth = 0f,
        effloresced = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkultramarineStage = InkultramarineStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkultramarineMark = InkultramarineMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkultramarineStats = InkultramarineStats.Empty
        private set

    /** 当前纯度（已钳制）。 */
    private var purity: Float = PURITY_MIN

    /** 当前研磨时长（已钳制）。 */
    private var hours: Float = HOUR_MIN

    /** 是否已设纯度（判据⑥ Empty 口径）。 */
    private var purityKnown: Boolean = false

    /** 是否已设研磨时长；未设前不触发返碱回读，避免空数据误报。 */
    private var hoursKnown: Boolean = false

    /** 当前返碱标记（快照回读）。 */
    private var effloresced: Boolean = false

    /** 当前发色深度（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始纯度；用于判据⑤幂等比对。 */
    private var rawPurity: Float? = null

    /** 上一条原始研磨时长；用于判据⑤幂等比对。 */
    private var rawHours: Float? = null

    /** 降级置位：发生过 clamped / effloresced 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkultramarineEvent): UltramarineState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkultramarineEvent.SetPurity -> onSetPurity(event.v)
            is InkultramarineEvent.SetHours -> onSetHours(event.v)
            InkultramarineEvent.Reset -> onReset()
        }
    }

    private fun onSetPurity(v: Float): UltramarineState {
        if (stage == InkultramarineStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("纯度非有限值：$v")
            return state
        }
        purityKnown = true

        // 判据⑤：连续同纯同时长幂等，早退不改状态，避免重复累加返碱 / 钳制计数。
        val idempotent = rawPurity != null && rawPurity == v && rawHours != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkultramarineMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < PURITY_MIN || v > PURITY_MAX
        purity = v.coerceIn(PURITY_MIN, PURITY_MAX)
        rawPurity = v

        recomputeDepth()
        // 返碱由研磨时长闸门判定：纯度事件只回读快照标记，不重复累计返碱计数，避免同态双计。
        effloresced = hours > EFFLO_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkultramarineMark.CLAMPED
            }
            effloresced -> {
                degraded = true
                stats = stats.copy(efflorescedCount = stats.efflorescedCount + 1)
                lastMark = InkultramarineMark.EFFLORESCED
            }
            else -> lastMark = InkultramarineMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHours(v: Float): UltramarineState {
        if (stage == InkultramarineStage.Failed) {
            return reject()
        }
        // 判据⑥：未设纯度时研磨时长上报被拒，快照保持 Empty。
        if (!purityKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("研磨时长非有限值：$v")
            return state
        }
        hoursKnown = true

        // 判据⑤：连续同时长同纯幂等，早退不改状态。
        val idempotent = rawPurity != null && rawHours != null && rawHours == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkultramarineMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < HOUR_MIN || v > HOUR_MAX
        hours = v.coerceIn(HOUR_MIN, HOUR_MAX)
        rawHours = v

        recomputeDepth()
        effloresced = hours > EFFLO_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkultramarineMark.CLAMPED
            }
            effloresced -> {
                degraded = true
                stats = stats.copy(efflorescedCount = stats.efflorescedCount + 1)
                lastMark = InkultramarineMark.EFFLORESCED
            }
            else -> lastMark = InkultramarineMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：发色深度 = min(1, 纯度×0.7 + 时长/24×0.3)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val purityPart = purity * PURITY_WEIGHT
        val hourPart = hours / HOUR_BASE * HOUR_WEIGHT
        val rawDepth = purityPart + hourPart
        depth = min(DEPTH_MAX, rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX))
    }

    private fun onReset(): UltramarineState {
        purity = PURITY_MIN
        hours = HOUR_MIN
        purityKnown = false
        hoursKnown = false
        effloresced = false
        depth = 0f
        rawPurity = null
        rawHours = null
        degraded = false
        stage = InkultramarineStage.Empty
        reason = null
        lastMark = InkultramarineMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkultramarineStage.Failed) {
            return
        }
        stage = when {
            !purityKnown -> InkultramarineStage.Empty
            degraded -> InkultramarineStage.Degraded
            else -> InkultramarineStage.Ready
        }
    }

    private fun reject(): UltramarineState {
        lastMark = InkultramarineMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkultramarineStage.Failed
        lastMark = InkultramarineMark.INVALID
    }

    private fun publish(): UltramarineState {
        state = UltramarineState(
            spec = UltramarineSpec(purity = purity, grindHours = hours),
            depth = depth,
            effloresced = effloresced,
        )
        return state
    }
}
