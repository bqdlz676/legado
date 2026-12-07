package io.legado.app.core.host.inksmaltblue

import io.legado.app.core.host.inksmaltblue.InksmaltblueEvent
import io.legado.app.core.host.inksmaltblue.InksmaltblueMark
import io.legado.app.core.host.inksmaltblue.InksmaltblueStage
import io.legado.app.core.host.inksmaltblue.InksmaltblueStats
import io.legado.app.core.host.inksmaltblue.SmaltblueSpec
import io.legado.app.core.host.inksmaltblue.SmaltblueState
import kotlin.math.min

/**
 * 钴玻璃蓝状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，粉度 / 油量钳制、
 * 蓝深度折算与沉底判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① glassGrain 钳到 [0, 1]，越界计 clamped。
 * - ② oilLoad 钳到 [0, 1]，越界计 clamped。
 * - ③ depth = min(1, (1-粉度)×0.55 + 油量×0.45)，钳到 [0, 1]。
 * - ④ oilLoad > 0.75 时 settling=true，计 settling。
 * - ⑤ 同粉度同油量幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / settling）/ Empty（未设玻璃粉）/ Failed。
 */
class InksmaltblueHost {

    private companion object {
        /** 玻璃粉粗细下限（判据①）。 */
        const val GRAIN_MIN = 0f

        /** 玻璃粉粗细上限（判据①）。 */
        const val GRAIN_MAX = 1f

        /** 油量下限（判据②）。 */
        const val OIL_MIN = 0f

        /** 油量上限（判据②）。 */
        const val OIL_MAX = 1f

        /** 粉度项权重：粉越细（1-粉度越大）蓝越透（判据③）。 */
        const val GRAIN_WEIGHT = 0.55f

        /** 油量项权重（判据③）。 */
        const val OIL_WEIGHT = 0.45f

        /** 蓝深度下限（判据③）。 */
        const val DEPTH_MIN = 0f

        /** 蓝深度上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 沉底油量闸门：油量严格大于 0.75 才计入（判据④）。 */
        const val SETTLING_OIL_GATE = 0.75f
    }

    /** 当前钴玻璃蓝快照（不可变，外部只读）。 */
    var state: SmaltblueState = SmaltblueState(
        spec = SmaltblueSpec(glassGrain = GRAIN_MIN, oilLoad = OIL_MIN),
        depth = 0f,
        settling = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InksmaltblueStage = InksmaltblueStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InksmaltblueMark = InksmaltblueMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InksmaltblueStats = InksmaltblueStats.Empty
        private set

    /** 当前玻璃粉粗细（已钳制）。 */
    private var grain: Float = GRAIN_MIN

    /** 当前油量（已钳制）。 */
    private var oil: Float = OIL_MIN

    /** 是否已设玻璃粉（判据⑥ Empty 口径）。 */
    private var grainKnown: Boolean = false

    /** 是否已设油量；未设前不触发沉底标记，避免空数据误报。 */
    private var oilKnown: Boolean = false

    /** 当前沉底标记（快照回读）。 */
    private var settling: Boolean = false

    /** 当前蓝深度（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始粉度；用于判据⑤幂等比对。 */
    private var rawGrain: Float? = null

    /** 上一条原始油量；用于判据⑤幂等比对。 */
    private var rawOil: Float? = null

    /** 降级置位：发生过 clamped / settling 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InksmaltblueEvent): SmaltblueState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InksmaltblueEvent.SetGrain -> onSetGrain(event.v)
            is InksmaltblueEvent.SetOil -> onSetOil(event.v)
            InksmaltblueEvent.Reset -> onReset()
        }
    }

    private fun onSetGrain(v: Float): SmaltblueState {
        if (stage == InksmaltblueStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("玻璃粉粗细非有限值：$v")
            return state
        }
        grainKnown = true

        // 判据⑤：连续同粉度同油量幂等，早退不改状态，避免重复累加沉底 / 钳制计数。
        val idempotent = rawGrain != null && rawGrain == v && rawOil != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksmaltblueMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < GRAIN_MIN || v > GRAIN_MAX
        grain = v.coerceIn(GRAIN_MIN, GRAIN_MAX)
        rawGrain = v

        recomputeDepth()
        // 沉底由油量闸门单独判定：粉度事件只回读快照标记，不重复累计沉底计数，避免同态双计。
        settling = oilKnown && oil > SETTLING_OIL_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InksmaltblueMark.CLAMPED
        } else {
            lastMark = InksmaltblueMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOil(v: Float): SmaltblueState {
        if (stage == InksmaltblueStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("油量非有限值：$v")
            return state
        }
        // 判据⑥：未设玻璃粉时油量上报被拒，快照保持 Empty。
        if (!grainKnown) {
            return reject()
        }
        oilKnown = true

        // 判据⑤：连续同油量同粉度幂等，早退不改状态。
        val idempotent = rawGrain != null && rawOil != null && rawOil == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksmaltblueMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < OIL_MIN || v > OIL_MAX
        oil = v.coerceIn(OIL_MIN, OIL_MAX)
        rawOil = v

        recomputeDepth()
        settling = oil > SETTLING_OIL_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InksmaltblueMark.CLAMPED
            }
            settling -> {
                degraded = true
                stats = stats.copy(settlingCount = stats.settlingCount + 1)
                lastMark = InksmaltblueMark.SETTLING
            }
            else -> lastMark = InksmaltblueMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：depth = min(1, (1-粉度)×0.55 + 油量×0.45)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val grainPart = (1f - grain) * GRAIN_WEIGHT
        val oilPart = oil * OIL_WEIGHT
        depth = min(DEPTH_MAX, (grainPart + oilPart).coerceIn(DEPTH_MIN, DEPTH_MAX))
    }

    private fun onReset(): SmaltblueState {
        grain = GRAIN_MIN
        oil = OIL_MIN
        grainKnown = false
        oilKnown = false
        settling = false
        depth = 0f
        rawGrain = null
        rawOil = null
        degraded = false
        stage = InksmaltblueStage.Empty
        reason = null
        lastMark = InksmaltblueMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InksmaltblueStage.Failed) {
            return
        }
        stage = when {
            !grainKnown -> InksmaltblueStage.Empty
            degraded -> InksmaltblueStage.Degraded
            else -> InksmaltblueStage.Ready
        }
    }

    private fun reject(): SmaltblueState {
        lastMark = InksmaltblueMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InksmaltblueStage.Failed
        lastMark = InksmaltblueMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): SmaltblueState {
        state = SmaltblueState(
            spec = SmaltblueSpec(glassGrain = grain, oilLoad = oil),
            depth = depth,
            settling = settling,
        )
        return state
    }
}
