package io.legado.app.core.host.shelfchamfer

import io.legado.app.core.host.shelfchamfer.ChamferSpec
import io.legado.app.core.host.shelfchamfer.ChamferState
import io.legado.app.core.host.shelfchamfer.ShelfchamferEvent
import io.legado.app.core.host.shelfchamfer.ShelfchamferMark
import io.legado.app.core.host.shelfchamfer.ShelfchamferStage
import io.legado.app.core.host.shelfchamfer.ShelfchamferStats
import kotlin.math.min

/**
 * 书架倒角状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，倒角尺寸 / 棱边数钳制、
 * 握持手感折算与割手判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① chamferMm 钳到 [0, 15]，越界计 clamped。
 * - ② edgeCount 钳到 [4, 24]，越界计 clamped。
 * - ③ grip = min(1, chamferMm/15 × 0.7 + edgeCount/24 × 0.3)，钳到 [0, 1]。
 * - ④ chamferMm < 1 时 burred=true，计 burred。
 * - ⑤ 同倒角同棱边幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / burred）/ Empty（未设倒角）/ Failed。
 */
class ShelfchamferHost {

    private companion object {
        /** 倒角尺寸下限（毫米，判据①）。 */
        const val CHAMFER_MIN = 0f

        /** 倒角尺寸上限（毫米，判据①）。 */
        const val CHAMFER_MAX = 15f

        /** 棱边数下限（判据②）。 */
        const val EDGE_MIN = 4

        /** 棱边数上限（判据②）。 */
        const val EDGE_MAX = 24

        /** 倒角满档基准：15mm 时倒角比为 1（判据③）。 */
        const val CHAMFER_BASE = 15f

        /** 棱边数满档基准：24 条时棱边比为 1（判据③）。 */
        const val EDGE_BASE = 24f

        /** 倒角项权重（判据③）。 */
        const val CHAMFER_WEIGHT = 0.7f

        /** 棱边项权重（判据③）。 */
        const val EDGE_WEIGHT = 0.3f

        /** 手感下限（判据③）。 */
        const val GRIP_MIN = 0f

        /** 手感上限（判据③）。 */
        const val GRIP_MAX = 1f

        /** 割手闸门：倒角严格小于 1mm 才割手（判据④）。 */
        const val BURR_GATE = 1f
    }

    /** 当前倒角快照（不可变，外部只读）。 */
    var state: ChamferState = ChamferState(
        spec = ChamferSpec(chamferMm = 0f, edgeCount = 4),
        grip = 0f,
        burred = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfchamferStage = ShelfchamferStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfchamferMark = ShelfchamferMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfchamferStats = ShelfchamferStats.Empty
        private set

    /** 当前倒角尺寸（已钳制）。 */
    private var chamferMm: Float = 0f

    /** 当前棱边数（已钳制）。 */
    private var edgeCount: Int = 4

    /** 是否已设倒角（判据⑥ Empty 口径）。 */
    private var chamferKnown: Boolean = false

    /** 是否已设棱边数；未设前默认 4 条不触发割手标记，避免空数据误报。 */
    private var edgesKnown: Boolean = false

    /** 当前割手标记（快照回读）。 */
    private var burred: Boolean = false

    /** 当前握持手感（快照回读）。 */
    private var grip: Float = 0f

    /** 上一条原始倒角；用于判据⑤幂等比对。 */
    private var rawChamfer: Float? = null

    /** 上一条原始棱边数；用于判据⑤幂等比对。 */
    private var rawEdges: Int? = null

    /** 降级置位：发生过 clamped / burred 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfchamferEvent): ChamferState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfchamferEvent.SetChamfer -> onSetChamfer(event.c)
            is ShelfchamferEvent.SetEdges -> onSetEdges(event.n)
            ShelfchamferEvent.Reset -> onReset()
        }
    }

    private fun onSetChamfer(c: Float): ChamferState {
        if (stage == ShelfchamferStage.Failed) {
            return reject()
        }
        if (c.isNaN() || c.isInfinite()) {
            fail("倒角尺寸非有限值：$c")
            return state
        }
        chamferKnown = true

        // 判据⑤：连续同倒角同棱边幂等，早退不改状态，避免重复累加割手 / 钳制计数。
        val idempotent = rawChamfer != null && rawChamfer == c && rawEdges != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfchamferMark.IDEMPOTENT
            return publish()
        }

        val clamped = c < CHAMFER_MIN || c > CHAMFER_MAX
        chamferMm = c.coerceIn(CHAMFER_MIN, CHAMFER_MAX)
        rawChamfer = c

        recomputeGrip()
        burred = chamferMm < BURR_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfchamferMark.CLAMPED
            }
            burred -> {
                degraded = true
                stats = stats.copy(burredCount = stats.burredCount + 1)
                lastMark = ShelfchamferMark.BURRED
            }
            else -> lastMark = ShelfchamferMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetEdges(n: Int): ChamferState {
        if (stage == ShelfchamferStage.Failed) {
            return reject()
        }
        // 判据⑥：未设倒角时棱边数上报被拒，快照保持 Empty。
        if (!chamferKnown) {
            return reject()
        }
        edgesKnown = true

        // 判据⑤：连续同棱边同倒角幂等，早退不改状态。
        val idempotent = rawChamfer != null && rawEdges != null && rawEdges == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfchamferMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < EDGE_MIN || n > EDGE_MAX
        edgeCount = n.coerceIn(EDGE_MIN, EDGE_MAX)
        rawEdges = n

        recomputeGrip()
        // 割手由倒角维度判定：棱边事件只回读快照标记，不重复累计割手计数，避免同态双计。
        burred = chamferMm < BURR_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfchamferMark.CLAMPED
        } else if (burred) {
            // 割手归属倒角维度：棱边事件只回读快照标记，不重复累计割手计数。
            lastMark = ShelfchamferMark.BURRED
        } else {
            lastMark = ShelfchamferMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：手感 = min(1, 倒角/15×0.7 + 棱边/24×0.3)，再钳到 [0, 1]。 */
    private fun recomputeGrip() {
        val chamferPart = chamferMm / CHAMFER_BASE * CHAMFER_WEIGHT
        val edgePart = edgeCount.toFloat() / EDGE_BASE * EDGE_WEIGHT
        val rawGrip = chamferPart + edgePart
        grip = min(GRIP_MAX, rawGrip.coerceIn(GRIP_MIN, GRIP_MAX))
    }

    private fun onReset(): ChamferState {
        chamferMm = 0f
        edgeCount = 4
        chamferKnown = false
        edgesKnown = false
        burred = false
        grip = 0f
        rawChamfer = null
        rawEdges = null
        degraded = false
        stage = ShelfchamferStage.Empty
        reason = null
        lastMark = ShelfchamferMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfchamferStage.Failed) {
            return
        }
        stage = when {
            !chamferKnown -> ShelfchamferStage.Empty
            degraded -> ShelfchamferStage.Degraded
            else -> ShelfchamferStage.Ready
        }
    }

    private fun reject(): ChamferState {
        lastMark = ShelfchamferMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfchamferStage.Failed
        lastMark = ShelfchamferMark.INVALID
    }

    private fun publish(): ChamferState {
        state = ChamferState(
            spec = ChamferSpec(chamferMm = chamferMm, edgeCount = edgeCount),
            grip = grip,
            burred = burred,
        )
        return state
    }
}
