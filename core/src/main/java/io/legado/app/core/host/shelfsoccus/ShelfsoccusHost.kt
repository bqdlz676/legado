package io.legado.app.core.host.shelfsoccus

import io.legado.app.core.host.shelfsoccus.SoccusSpec
import io.legado.app.core.host.shelfsoccus.SoccusState
import io.legado.app.core.host.shelfsoccus.ShelfsoccusEvent
import io.legado.app.core.host.shelfsoccus.ShelfsoccusMark
import io.legado.app.core.host.shelfsoccus.ShelfsoccusStage
import io.legado.app.core.host.shelfsoccus.ShelfsoccusStats
import kotlin.math.min

/**
 * 轻履状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，鞋底 / 贴合钳制、
 * 轻捷折算与打滑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① soleThicknessMm 钳到 [2, 25]，越界计 clamped。
 * - ② archFit 钳到 [0, 1]，越界计 clamped。
 * - ③ nimbleness = min(1, (25-厚)/23×0.5 + 贴合×0.5)，钳到 [0, 1]。
 * - ④ soleThicknessMm < 4 时 slip=true，计 slip。
 * - ⑤ 同厚同贴合幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / slip）/ Empty（未设鞋底）/ Failed。
 */
class ShelfsoccusHost {

    private companion object {
        /** 鞋底厚下限（判据①）。 */
        const val SOLE_MIN = 2f

        /** 鞋底厚上限（判据①）。 */
        const val SOLE_MAX = 25f

        /** 鞋底折算基准：25 毫米时鞋底项为 0（判据③）。 */
        const val SOLE_BASE = 25f

        /** 鞋底归一跨度：25 到 2 差 23（判据③）。 */
        const val SOLE_SPAN = 23f

        /** 鞋底项权重（判据③）。 */
        const val SOLE_WEIGHT = 0.5f

        /** 贴合度下限（判据②）。 */
        const val ARCH_MIN = 0f

        /** 贴合度上限（判据②）。 */
        const val ARCH_MAX = 1f

        /** 贴合项权重（判据③）。 */
        const val ARCH_WEIGHT = 0.5f

        /** 轻捷归一下限（判据③）。 */
        const val NIMBLE_MIN = 0f

        /** 轻捷归一上限（判据③）。 */
        const val NIMBLE_MAX = 1f

        /** 打滑闸门：鞋底厚严格小于 4 毫米才判打滑（判据④）。 */
        const val SLIP_GATE = 4f
    }

    /** 当前轻履快照（不可变，外部只读）。 */
    var state: SoccusState = SoccusState(
        spec = SoccusSpec(soleThicknessMm = SOLE_MIN, archFit = ARCH_MIN),
        nimbleness = 0f,
        slip = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfsoccusStage = ShelfsoccusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfsoccusMark = ShelfsoccusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfsoccusStats = ShelfsoccusStats.Empty
        private set

    /** 当前鞋底厚（已钳制）。 */
    private var sole: Float = SOLE_MIN

    /** 当前贴合度（已钳制）。 */
    private var arch: Float = ARCH_MIN

    /** 是否已设鞋底（判据⑥ Empty 口径）。 */
    private var soleKnown: Boolean = false

    /** 是否已设贴合；未设前不触发打滑标记，避免空数据误报。 */
    private var archKnown: Boolean = false

    /** 当前打滑标记（快照回读）。 */
    private var slip: Boolean = false

    /** 当前步履轻捷度（快照回读）。 */
    private var nimbleness: Float = 0f

    /** 上一条原始鞋底厚；用于判据⑤幂等比对。 */
    private var rawSole: Float? = null

    /** 上一条原始贴合度；用于判据⑤幂等比对。 */
    private var rawArch: Float? = null

    /** 降级置位：发生过 clamped / slip 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfsoccusEvent): SoccusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfsoccusEvent.SetSole -> onSetSole(event.v)
            is ShelfsoccusEvent.SetArch -> onSetArch(event.v)
            ShelfsoccusEvent.Reset -> onReset()
        }
    }

    private fun onSetSole(v: Float): SoccusState {
        if (stage == ShelfsoccusStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("鞋底厚非有限值：$v")
            return state
        }
        soleKnown = true

        // 判据⑤：连续同厚同贴合幂等，早退不改状态，避免重复累加打滑 / 钳制计数。
        val idempotent = rawSole != null && rawSole == v && rawArch != null && rawArch == arch
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsoccusMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < SOLE_MIN || v > SOLE_MAX
        sole = v.coerceIn(SOLE_MIN, SOLE_MAX)
        rawSole = v
        rawArch = arch

        recomputeNimbleness()
        // 打滑由鞋底闸门判定；贴合事件只回读快照标记，不重复累计打滑计数，避免同态双计。
        slip = sole < SLIP_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfsoccusMark.CLAMPED
            }
            slip -> {
                degraded = true
                stats = stats.copy(slipCount = stats.slipCount + 1)
                lastMark = ShelfsoccusMark.SLIP
            }
            else -> lastMark = ShelfsoccusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetArch(v: Float): SoccusState {
        if (stage == ShelfsoccusStage.Failed) {
            return reject()
        }
        // 判据⑥：未设鞋底时贴合上报被拒，快照保持 Empty。
        if (!soleKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("贴合度非有限值：$v")
            return state
        }
        archKnown = true

        // 判据⑤：连续同贴合同厚幂等，早退不改状态。
        val idempotent = rawSole != null && rawArch != null && rawArch == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsoccusMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < ARCH_MIN || v > ARCH_MAX
        arch = v.coerceIn(ARCH_MIN, ARCH_MAX)
        rawArch = v

        recomputeNimbleness()
        slip = soleKnown && sole < SLIP_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfsoccusMark.CLAMPED
        } else {
            lastMark = ShelfsoccusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：轻捷 = min(1, (25-厚)/23×0.5 + 贴合×0.5)，再钳到 [0, 1]。 */
    private fun recomputeNimbleness() {
        val solePart = (SOLE_BASE - sole) / SOLE_SPAN * SOLE_WEIGHT
        val archPart = arch * ARCH_WEIGHT
        val rawNimbleness = solePart + archPart
        nimbleness = min(NIMBLE_MAX, rawNimbleness.coerceIn(NIMBLE_MIN, NIMBLE_MAX))
    }

    private fun onReset(): SoccusState {
        sole = SOLE_MIN
        arch = ARCH_MIN
        soleKnown = false
        archKnown = false
        slip = false
        nimbleness = 0f
        rawSole = null
        rawArch = null
        degraded = false
        stage = ShelfsoccusStage.Empty
        reason = null
        lastMark = ShelfsoccusMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfsoccusStage.Failed) {
            return
        }
        stage = when {
            !soleKnown -> ShelfsoccusStage.Empty
            degraded -> ShelfsoccusStage.Degraded
            else -> ShelfsoccusStage.Ready
        }
    }

    private fun reject(): SoccusState {
        lastMark = ShelfsoccusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfsoccusStage.Failed
        lastMark = ShelfsoccusMark.INVALID
    }

    private fun publish(): SoccusState {
        state = SoccusState(
            spec = SoccusSpec(soleThicknessMm = sole, archFit = arch),
            nimbleness = nimbleness,
            slip = slip,
        )
        return state
    }
}
