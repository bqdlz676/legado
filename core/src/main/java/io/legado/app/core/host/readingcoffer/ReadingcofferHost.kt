package io.legado.app.core.host.readingcoffer

import io.legado.app.core.host.readingcoffer.CofferSpec
import io.legado.app.core.host.readingcoffer.CofferState
import io.legado.app.core.host.readingcoffer.ReadingcofferEvent
import io.legado.app.core.host.readingcoffer.ReadingcofferMark
import io.legado.app.core.host.readingcoffer.ReadingcofferStage
import io.legado.app.core.host.readingcoffer.ReadingcofferStats
import kotlin.math.min

/**
 * 阅读藻井状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，井格 / 井深钳制、
 * 回响折算与嘈杂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cofferCells 钳到 [4, 64]，越界计 clamped。
 * - ② cofferDepthDp 钳到 [20, 300]，越界计 clamped。
 * - ③ reverberation = min(1, cofferDepthDp/300 × 0.6 + cofferCells/64 × 0.4)，钳到 [0, 1]。
 * - ④ reverberation > 0.8 时 noisy=true，计 noisy。
 * - ⑤ 同格同深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / noisy）/ Empty（未设井格）/ Failed。
 */
class ReadingcofferHost {

    private companion object {
        /** 井格数下限（判据①）。 */
        const val CELL_MIN = 4

        /** 井格数上限（判据①）。 */
        const val CELL_MAX = 64

        /** 井深下限（dp，判据②）。 */
        const val DEPTH_MIN = 20f

        /** 井深上限（dp，判据②）。 */
        const val DEPTH_MAX = 300f

        /** 井深满档除数（判据③）。 */
        const val DEPTH_DIV = 300f

        /** 井格满档除数（判据③）。 */
        const val CELL_DIV = 64f

        /** 井深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.6f

        /** 井格项权重（判据③）。 */
        const val CELL_WEIGHT = 0.4f

        /** 回响度下限（判据③）。 */
        const val REV_MIN = 0f

        /** 回响度上限（判据③）。 */
        const val REV_MAX = 1f

        /** 嘈杂闸门：严格大于才嘈杂（判据④）。 */
        const val NOISY_GATE = 0.8f
    }

    /** 当前藻井快照（不可变，外部只读）。 */
    var state: CofferState = CofferState(
        spec = CofferSpec(cofferCells = 0, cofferDepthDp = 0f),
        reverberation = 0f,
        noisy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcofferStage = ReadingcofferStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcofferMark = ReadingcofferMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcofferStats = ReadingcofferStats.Empty
        private set

    /** 当前井格数（已钳制）。 */
    private var cells: Int = 0

    /** 当前井深（已钳制）。 */
    private var depth: Float = 0f

    /** 是否已设井格（判据⑥ Empty 口径）。 */
    private var cellKnown: Boolean = false

    /** 当前嘈杂标记（快照回读）。 */
    private var noisy: Boolean = false

    /** 当前回响度（快照回读）。 */
    private var reverberation: Float = 0f

    /** 上一条原始井格数；用于判据⑤幂等比对。 */
    private var rawCells: Int? = null

    /** 上一条原始井深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 降级置位：发生过 clamped / noisy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcofferEvent): CofferState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcofferEvent.SetCells -> onSetCells(event.n)
            is ReadingcofferEvent.SetDepth -> onSetDepth(event.d)
            ReadingcofferEvent.Reset -> onReset()
        }
    }

    private fun onSetCells(n: Int): CofferState {
        if (stage == ReadingcofferStage.Failed) {
            return reject()
        }
        cellKnown = true

        // 判据⑤：连续同格同深幂等，早退不改状态，避免重复累加嘈杂 / 钳制计数。
        val idempotent = rawCells != null && rawCells == n && rawDepth != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcofferMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < CELL_MIN || n > CELL_MAX
        cells = n.coerceIn(CELL_MIN, CELL_MAX)
        rawCells = n

        recomputeReverb()
        noisy = reverberation > NOISY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcofferMark.CLAMPED
            }
            noisy -> {
                degraded = true
                stats = stats.copy(noisyCount = stats.noisyCount + 1)
                lastMark = ReadingcofferMark.NOISY
            }
            else -> lastMark = ReadingcofferMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(d: Float): CofferState {
        if (stage == ReadingcofferStage.Failed) {
            return reject()
        }
        // 判据⑥：未设井格时井深上报被拒，快照保持 Empty。
        if (!cellKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("井深非有限值：$d")
            return state
        }

        // 判据⑤：连续同深同格幂等，早退不改状态。
        val idempotent = rawCells != null && rawDepth != null && rawDepth == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcofferMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = d

        recomputeReverb()
        noisy = reverberation > NOISY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcofferMark.CLAMPED
            }
            noisy -> {
                degraded = true
                stats = stats.copy(noisyCount = stats.noisyCount + 1)
                lastMark = ReadingcofferMark.NOISY
            }
            else -> lastMark = ReadingcofferMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CofferState {
        cells = 0
        depth = 0f
        cellKnown = false
        noisy = false
        reverberation = 0f
        rawCells = null
        rawDepth = null
        degraded = false
        stage = ReadingcofferStage.Empty
        reason = null
        lastMark = ReadingcofferMark.PLAIN
        return publish()
    }

    /** 判据③：井深项 ×0.6 + 井格项 ×0.4，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeReverb() {
        val depthPart = depth / DEPTH_DIV * DEPTH_WEIGHT
        val cellPart = cells.toFloat() / CELL_DIV * CELL_WEIGHT
        val rawReverb = depthPart + cellPart
        reverberation = min(REV_MAX, rawReverb.coerceIn(REV_MIN, REV_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingcofferStage.Failed) {
            return
        }
        stage = when {
            !cellKnown -> ReadingcofferStage.Empty
            degraded -> ReadingcofferStage.Degraded
            else -> ReadingcofferStage.Ready
        }
    }

    private fun reject(): CofferState {
        lastMark = ReadingcofferMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingcofferStage.Failed
        lastMark = ReadingcofferMark.INVALID
    }

    private fun publish(): CofferState {
        state = CofferState(
            spec = CofferSpec(cofferCells = cells, cofferDepthDp = depth),
            reverberation = reverberation,
            noisy = noisy,
        )
        return state
    }
}
