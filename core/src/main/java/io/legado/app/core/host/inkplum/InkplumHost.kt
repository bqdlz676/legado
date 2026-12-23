package io.legado.app.core.host.inkplum

import io.legado.app.core.host.inkplum.InkplumEvent
import io.legado.app.core.host.inkplum.InkplumMark
import io.legado.app.core.host.inkplum.InkplumStage
import io.legado.app.core.host.inkplum.InkplumStats
import io.legado.app.core.host.inkplum.PlumSpec
import io.legado.app.core.host.inkplum.PlumState
import kotlin.math.min

/**
 * 墨梅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，折数 / 墨焦钳制、
 * 清峭度折算与板结判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① branchZigzag 钳到 [3, 12]，越界计 clamped。
 * - ② inkScorch 钳到 [0, 1]，越界计 clamped。
 * - ③ crispness = min(1, branchZigzag/12 × 0.5 + (1 − inkScorch) × 0.5)，钳到 [0, 1]。
 * - ④ crispness < 0.3 时 clotted=true，计 clotted。
 * - ⑤ 同 zigzag+scorch 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / clotted）/ Empty（未设折数）/ Failed。
 */
class InkplumHost {

    private companion object {
        /** 折数下限（判据①）。 */
        const val ZIG_MIN = 3

        /** 折数上限（判据①）。 */
        const val ZIG_MAX = 12

        /** 墨焦下限（判据②）。 */
        const val SCORCH_MIN = 0f

        /** 墨焦上限（判据②）。 */
        const val SCORCH_MAX = 1f

        /** 折数项满档基准（判据③）。 */
        const val ZIG_BASE = 12f

        /** 折数项权重（判据③）。 */
        const val ZIG_WEIGHT = 0.5f

        /** 墨焦项权重（判据③）。 */
        const val SCORCH_WEIGHT = 0.5f

        /** 清峭度下限（判据③）。 */
        const val CRISP_MIN = 0f

        /** 清峭度上限（判据③）。 */
        const val CRISP_MAX = 1f

        /** 板结阈值：清峭度严格小于该值判板结（判据④）。 */
        const val CLOT_THRESHOLD = 0.3f
    }

    /** 当前墨梅快照（不可变，外部只读）。 */
    var state: PlumState = PlumState(
        spec = PlumSpec(branchZigzag = 0, inkScorch = 0f),
        crispness = 0f,
        clotted = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkplumStage = InkplumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkplumMark = InkplumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkplumStats = InkplumStats.Empty
        private set

    /** 当前折数（已钳制）。 */
    private var branchZigzag: Int = 0

    /** 当前墨焦（已钳制）。 */
    private var inkScorch: Float = 0f

    /** 是否已设折数（判据⑥ Empty 口径）。 */
    private var zigzagKnown: Boolean = false

    /** 当前板结标记（快照回读）。 */
    private var clotted: Boolean = false

    /** 当前清峭度（快照回读）。 */
    private var crispness: Float = 0f

    /** 上一条原始折数；用于判据⑤幂等比对。 */
    private var rawZigzag: Int? = null

    /** 上一条原始墨焦；用于判据⑤幂等比对。 */
    private var rawScorch: Float? = null

    /** 降级置位：发生过 clamped / clotted 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkplumEvent): PlumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkplumEvent.SetZigzag -> onSetZigzag(event.n)
            is InkplumEvent.SetScorch -> onSetScorch(event.s)
            InkplumEvent.Reset -> onReset()
        }
    }

    private fun onSetZigzag(n: Int): PlumState {
        if (stage == InkplumStage.Failed) {
            return reject()
        }
        zigzagKnown = true

        // 判据⑤：连续同折数同墨焦幂等，早退不改状态，避免重复累加板结 / 钳制计数。
        val idempotent = rawZigzag != null && rawZigzag == n && rawScorch != null && rawScorch == inkScorch
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkplumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < ZIG_MIN || n > ZIG_MAX
        branchZigzag = n.coerceIn(ZIG_MIN, ZIG_MAX)
        rawZigzag = n
        rawScorch = inkScorch

        recomputeCrispness()
        clotted = crispness < CLOT_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkplumMark.CLAMPED
            }
            clotted -> {
                degraded = true
                stats = stats.copy(clottedCount = stats.clottedCount + 1)
                lastMark = InkplumMark.CLOTTED
            }
            else -> lastMark = InkplumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetScorch(s: Float): PlumState {
        if (stage == InkplumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设折数时墨焦上报被拒，快照保持 Empty。
        if (!zigzagKnown) {
            return reject()
        }
        if (s.isNaN() || s.isInfinite()) {
            fail("墨焦非有限值：$s")
            return state
        }

        // 判据⑤：连续同墨焦同折数幂等，早退不改状态。
        val idempotent = rawZigzag != null && rawScorch != null && rawScorch == s
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkplumMark.IDEMPOTENT
            return publish()
        }

        val clamped = s < SCORCH_MIN || s > SCORCH_MAX
        inkScorch = s.coerceIn(SCORCH_MIN, SCORCH_MAX)
        rawScorch = s

        recomputeCrispness()
        clotted = crispness < CLOT_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkplumMark.CLAMPED
            }
            clotted -> {
                degraded = true
                stats = stats.copy(clottedCount = stats.clottedCount + 1)
                lastMark = InkplumMark.CLOTTED
            }
            else -> lastMark = InkplumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PlumState {
        branchZigzag = 0
        inkScorch = 0f
        zigzagKnown = false
        clotted = false
        crispness = 0f
        rawZigzag = null
        rawScorch = null
        degraded = false
        stage = InkplumStage.Empty
        reason = null
        lastMark = InkplumMark.PLAIN
        return publish()
    }

    /** 判据③：折数项 ×0.5 + 墨焦项 ×0.5，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeCrispness() {
        val zigPart = branchZigzag.toFloat() / ZIG_BASE
        val scorchPart = 1f - inkScorch
        val rawCrisp = zigPart * ZIG_WEIGHT + scorchPart * SCORCH_WEIGHT
        crispness = min(CRISP_MAX, rawCrisp.coerceIn(CRISP_MIN, CRISP_MAX))
    }

    private fun refreshStage() {
        if (stage == InkplumStage.Failed) {
            return
        }
        stage = when {
            !zigzagKnown -> InkplumStage.Empty
            degraded -> InkplumStage.Degraded
            else -> InkplumStage.Ready
        }
    }

    private fun reject(): PlumState {
        lastMark = InkplumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkplumStage.Failed
        lastMark = InkplumMark.INVALID
    }

    private fun publish(): PlumState {
        state = PlumState(
            spec = PlumSpec(branchZigzag = branchZigzag, inkScorch = inkScorch),
            crispness = crispness,
            clotted = clotted,
        )
        return state
    }
}
