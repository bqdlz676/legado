package io.legado.app.core.host.inkverditer

import io.legado.app.core.host.inkverditer.InkverditerEvent
import io.legado.app.core.host.inkverditer.InkverditerMark
import io.legado.app.core.host.inkverditer.InkverditerStage
import io.legado.app.core.host.inkverditer.InkverditerStats
import io.legado.app.core.host.inkverditer.VerditerSpec
import io.legado.app.core.host.inkverditer.VerditerState
import kotlin.math.min

/**
 * 铜绿墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，碳酸铜 / 胶量钳制、
 * 青绿沉着折算与起霜判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① carbonateRatio 钳到 [0, 1]，越界计 clamped。
 * - ② binderRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ depth = min(1, 碳酸铜×0.6 + 胶量×0.4)，钳到 [0, 1]。
 * - ④ 胶量 < 0.25 时 bloomed=true，计 bloomed。
 * - ⑤ 同铜同胶幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / bloomed）/ Empty（未设碳酸铜）/ Failed。
 */
class InkverditerHost {

    private companion object {
        /** 比例下限（判据①②）。 */
        const val RATIO_MIN = 0f

        /** 比例上限（判据①②）。 */
        const val RATIO_MAX = 1f

        /** 碳酸铜项权重（判据③）。 */
        const val CARBONATE_WEIGHT = 0.6f

        /** 胶量项权重（判据③）。 */
        const val BINDER_WEIGHT = 0.4f

        /** 沉着下限（判据③）。 */
        const val DEPTH_MIN = 0f

        /** 沉着上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 起霜闸门：胶量严格小于 0.25 才判起霜（判据④）。 */
        const val BLOOM_GATE = 0.25f
    }

    /** 当前铜绿墨快照（不可变，外部只读）。 */
    var state: VerditerState = VerditerState(
        spec = VerditerSpec(carbonateRatio = RATIO_MIN, binderRatio = RATIO_MIN),
        depth = 0f,
        bloomed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkverditerStage = InkverditerStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkverditerMark = InkverditerMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkverditerStats = InkverditerStats.Empty
        private set

    /** 当前碳酸铜比例（已钳制）。 */
    private var carbonate: Float = RATIO_MIN

    /** 当前胶量比例（已钳制）。 */
    private var binder: Float = RATIO_MIN

    /** 是否已设碳酸铜（判据⑥ Empty 口径）。 */
    private var carbonateKnown: Boolean = false

    /** 是否已设胶量；未设前不触发起霜标记，避免空数据误报。 */
    private var binderKnown: Boolean = false

    /** 当前起霜标记（快照回读）。 */
    private var bloomed: Boolean = false

    /** 当前青绿沉着（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始碳酸铜；用于判据⑤幂等比对。 */
    private var rawCarbonate: Float? = null

    /** 上一条原始胶量；用于判据⑤幂等比对。 */
    private var rawBinder: Float? = null

    /** 降级置位：发生过 clamped / bloomed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkverditerEvent): VerditerState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkverditerEvent.SetCarbonate -> onSetCarbonate(event.v)
            is InkverditerEvent.SetBinder -> onSetBinder(event.v)
            InkverditerEvent.Reset -> onReset()
        }
    }

    private fun onSetCarbonate(v: Float): VerditerState {
        if (stage == InkverditerStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("碳酸铜比例非有限值：$v")
            return state
        }
        carbonateKnown = true

        // 判据⑤：连续同铜同胶幂等，早退不改状态，避免重复累加起霜 / 钳制计数。
        val idempotent = rawCarbonate != null && rawCarbonate == v && rawBinder != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkverditerMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RATIO_MIN || v > RATIO_MAX
        carbonate = v.coerceIn(RATIO_MIN, RATIO_MAX)
        rawCarbonate = v

        recomputeDepth()
        bloomed = binderKnown && binder < BLOOM_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkverditerMark.CLAMPED
            }
            bloomed -> {
                degraded = true
                stats = stats.copy(bloomedCount = stats.bloomedCount + 1)
                lastMark = InkverditerMark.BLOOMED
            }
            else -> lastMark = InkverditerMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBinder(v: Float): VerditerState {
        if (stage == InkverditerStage.Failed) {
            return reject()
        }
        // 判据⑥：未设碳酸铜时胶量上报被拒，快照保持 Empty。
        if (!carbonateKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("胶量比例非有限值：$v")
            return state
        }
        binderKnown = true

        // 判据⑤：连续同胶同铜幂等，早退不改状态。
        val idempotent = rawCarbonate != null && rawBinder != null && rawBinder == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkverditerMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RATIO_MIN || v > RATIO_MAX
        binder = v.coerceIn(RATIO_MIN, RATIO_MAX)
        rawBinder = v

        recomputeDepth()
        bloomed = binder < BLOOM_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkverditerMark.CLAMPED
            }
            bloomed -> {
                degraded = true
                stats = stats.copy(bloomedCount = stats.bloomedCount + 1)
                lastMark = InkverditerMark.BLOOMED
            }
            else -> lastMark = InkverditerMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：沉着 = min(1, 碳酸铜×0.6 + 胶量×0.4)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val carbonatePart = carbonate * CARBONATE_WEIGHT
        val binderPart = binder * BINDER_WEIGHT
        val rawDepth = carbonatePart + binderPart
        depth = min(DEPTH_MAX, rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX))
    }

    private fun onReset(): VerditerState {
        carbonate = RATIO_MIN
        binder = RATIO_MIN
        carbonateKnown = false
        binderKnown = false
        bloomed = false
        depth = 0f
        rawCarbonate = null
        rawBinder = null
        degraded = false
        stage = InkverditerStage.Empty
        reason = null
        lastMark = InkverditerMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkverditerStage.Failed) {
            return
        }
        stage = when {
            !carbonateKnown -> InkverditerStage.Empty
            degraded -> InkverditerStage.Degraded
            else -> InkverditerStage.Ready
        }
    }

    private fun reject(): VerditerState {
        lastMark = InkverditerMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkverditerStage.Failed
        lastMark = InkverditerMark.INVALID
    }

    private fun publish(): VerditerState {
        state = VerditerState(
            spec = VerditerSpec(carbonateRatio = carbonate, binderRatio = binder),
            depth = depth,
            bloomed = bloomed,
        )
        return state
    }
}
