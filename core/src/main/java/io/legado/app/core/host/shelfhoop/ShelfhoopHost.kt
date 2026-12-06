package io.legado.app.core.host.shelfhoop

import io.legado.app.core.host.shelfhoop.HoopSpec
import io.legado.app.core.host.shelfhoop.HoopState
import io.legado.app.core.host.shelfhoop.ShelfhoopEvent
import io.legado.app.core.host.shelfhoop.ShelfhoopMark
import io.legado.app.core.host.shelfhoop.ShelfhoopStage
import io.legado.app.core.host.shelfhoop.ShelfhoopStats
import kotlin.math.min

/**
 * 书架箍带状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，带宽 / 紧力钳制、
 * 束固率折算与压伤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bandWidthMm 钳到 [5, 40]，越界计 clamped。
 * - ② tensionN 钳到 [0, 80]，越界计 clamped。
 * - ③ binding = min(1, bandWidthMm/40 × 0.5 + tensionN/80 × 0.5)，钳到 [0, 1]。
 * - ④ tensionN > 60 时 overCompressed=true，计 overCompressed。
 * - ⑤ 同宽同紧幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / overCompressed）/ Empty（未设带宽）/ Failed。
 */
class ShelfhoopHost {

    private companion object {
        /** 箍带宽下限毫米（判据①）。 */
        const val WIDTH_MIN = 5f

        /** 箍带宽上限毫米（判据①）。 */
        const val WIDTH_MAX = 40f

        /** 箍紧力下限牛（判据②）。 */
        const val TENSION_MIN = 0f

        /** 箍紧力上限牛（判据②）。 */
        const val TENSION_MAX = 80f

        /** 带宽项满档基准毫米（判据③）。 */
        const val WIDTH_BASE = 40f

        /** 带宽项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.5f

        /** 紧力项满档基准牛（判据③）。 */
        const val TENSION_BASE = 80f

        /** 紧力项权重（判据③）。 */
        const val TENSION_WEIGHT = 0.5f

        /** 束固率下限（判据③）。 */
        const val BINDING_MIN = 0f

        /** 束固率上限（判据③）。 */
        const val BINDING_MAX = 1f

        /** 压伤闸门：箍紧力严格大于才压伤（判据④）。 */
        const val PRESSURE_MAX = 60f
    }

    /** 当前箍带快照（不可变，外部只读）。 */
    var state: HoopState = HoopState(
        spec = HoopSpec(bandWidthMm = 0f, tensionN = 0f),
        binding = 0f,
        overCompressed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfhoopStage = ShelfhoopStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfhoopMark = ShelfhoopMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfhoopStats = ShelfhoopStats.Empty
        private set

    /** 当前带宽（已钳制）。 */
    private var width: Float = 0f

    /** 当前紧力（已钳制）。 */
    private var tension: Float = 0f

    /** 是否已设带宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 当前压伤标记（快照回读）。 */
    private var overCompressed: Boolean = false

    /** 当前束固率（快照回读）。 */
    private var binding: Float = 0f

    /** 上一条原始带宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始紧力；用于判据⑤幂等比对。 */
    private var rawTension: Float? = null

    /** 降级置位：发生过 clamped / overCompressed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfhoopEvent): HoopState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfhoopEvent.SetWidth -> onSetWidth(event.w)
            is ShelfhoopEvent.SetTension -> onSetTension(event.t)
            ShelfhoopEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(a: Float): HoopState {
        if (stage == ShelfhoopStage.Failed) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("箍带宽非有限值：$a")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同带宽同紧力幂等，早退不改状态，避免重复累加压伤 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == a &&
            rawTension != null && rawTension == tension
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfhoopMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < WIDTH_MIN || a > WIDTH_MAX
        width = a.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = a
        rawTension = tension

        recomputeBinding()
        overCompressed = tension > PRESSURE_MAX
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfhoopMark.CLAMPED
            }
            overCompressed -> {
                degraded = true
                stats = stats.copy(overCompressedCount = stats.overCompressedCount + 1)
                lastMark = ShelfhoopMark.OVER_COMPRESSED
            }
            else -> lastMark = ShelfhoopMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTension(t: Float): HoopState {
        if (stage == ShelfhoopStage.Failed) {
            return reject()
        }
        // 判据⑥：未设带宽时紧力上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("箍紧力非有限值：$t")
            return state
        }

        // 判据⑤：连续同紧力同带宽幂等，早退不改状态。
        val idempotent = rawWidth != null && rawTension != null && rawTension == t
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfhoopMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < TENSION_MIN || t > TENSION_MAX
        tension = t.coerceIn(TENSION_MIN, TENSION_MAX)
        rawTension = t

        recomputeBinding()
        overCompressed = tension > PRESSURE_MAX
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfhoopMark.CLAMPED
            }
            overCompressed -> {
                degraded = true
                stats = stats.copy(overCompressedCount = stats.overCompressedCount + 1)
                lastMark = ShelfhoopMark.OVER_COMPRESSED
            }
            else -> lastMark = ShelfhoopMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): HoopState {
        width = 0f
        tension = 0f
        widthKnown = false
        overCompressed = false
        binding = 0f
        rawWidth = null
        rawTension = null
        degraded = false
        stage = ShelfhoopStage.Empty
        reason = null
        lastMark = ShelfhoopMark.PLAIN
        return publish()
    }

    /** 判据③：带宽项 ×0.5 + 紧力项 ×0.5，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeBinding() {
        val widthPart = width / WIDTH_BASE * WIDTH_WEIGHT
        val tensionPart = tension / TENSION_BASE * TENSION_WEIGHT
        val rawBinding = widthPart + tensionPart
        binding = min(BINDING_MAX, rawBinding.coerceIn(BINDING_MIN, BINDING_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfhoopStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ShelfhoopStage.Empty
            degraded -> ShelfhoopStage.Degraded
            else -> ShelfhoopStage.Ready
        }
    }

    private fun reject(): HoopState {
        lastMark = ShelfhoopMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfhoopStage.Failed
        lastMark = ShelfhoopMark.INVALID
    }

    private fun publish(): HoopState {
        state = HoopState(
            spec = HoopSpec(bandWidthMm = width, tensionN = tension),
            binding = binding,
            overCompressed = overCompressed,
        )
        return state
    }
}
