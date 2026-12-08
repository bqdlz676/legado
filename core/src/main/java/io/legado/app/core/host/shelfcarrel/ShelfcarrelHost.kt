package io.legado.app.core.host.shelfcarrel

import io.legado.app.core.host.shelfcarrel.CarrelSpec
import io.legado.app.core.host.shelfcarrel.CarrelState
import io.legado.app.core.host.shelfcarrel.ShelfcarrelEvent
import io.legado.app.core.host.shelfcarrel.ShelfcarrelMark
import io.legado.app.core.host.shelfcarrel.ShelfcarrelStage
import io.legado.app.core.host.shelfcarrel.ShelfcarrelStats
import kotlin.math.min

/**
 * 书架阅览格状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，可用度与过窄
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cellWidthDp 钳到 [600, 1600]，越界计 clamped。
 * - ② deskDepthDp 钳到 [350, 900]，越界计 clamped。
 * - ③ usable = min(1, cellWidthDp/900 × 0.6 + deskDepthDp/700 × 0.4)，钳到 [0, 1]。
 * - ④ usable < 0.45 时 tooNarrow=true，计 tooNarrow。
 * - ⑤ 同 cell+desk 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / tooNarrow）/ Empty（未设格宽）/ Failed。
 */
class ShelfcarrelHost {

    private companion object {
        /** 格宽下限（判据①）。 */
        const val CELL_MIN = 600f

        /** 格宽上限（判据①）。 */
        const val CELL_MAX = 1600f

        /** 桌深下限（判据②）。 */
        const val DESK_MIN = 350f

        /** 桌深上限（判据②）。 */
        const val DESK_MAX = 900f

        /** 格宽折算基准宽度（判据③）。 */
        const val CELL_BASE = 900f

        /** 桌深折算基准深度（判据③）。 */
        const val DESK_BASE = 700f

        /** 格宽权重（判据③）。 */
        const val CELL_WEIGHT = 0.6f

        /** 桌深权重（判据③）。 */
        const val DESK_WEIGHT = 0.4f

        /** 可用度归一上限（判据③）。 */
        const val USABLE_MAX = 1f

        /** 过窄可用度阈值（判据④）。 */
        const val NARROW_THRESHOLD = 0.45f
    }

    /** 当前阅览格快照（不可变，外部只读）。 */
    var state: CarrelState = CarrelState(
        spec = CarrelSpec(cellWidthDp = CELL_MIN, deskDepthDp = DESK_MIN),
        usable = 0f,
        tooNarrow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfcarrelStage = ShelfcarrelStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfcarrelMark = ShelfcarrelMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcarrelStats = ShelfcarrelStats.Empty
        private set

    /** 格宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var cellKnown: Boolean = false

    /** 当前格宽（钳制后）。 */
    private var cell: Float = CELL_MIN

    /** 当前桌深（钳制后）。 */
    private var desk: Float = DESK_MIN

    /** 上一条原始格宽；用于判据⑤幂等比对。 */
    private var lastRawCell: Float? = null

    /** 上一条原始桌深；用于判据⑤幂等比对。 */
    private var lastRawDesk: Float? = null

    /** 降级置位：发生过 clamped / tooNarrow 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcarrelEvent): CarrelState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfcarrelEvent.SetCell -> onSetCell(event.w)
            is ShelfcarrelEvent.SetDesk -> onSetDesk(event.d)
            ShelfcarrelEvent.Reset -> onReset()
        }
    }

    private fun onSetCell(w: Float): CarrelState {
        if (stage == ShelfcarrelStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("格宽非有限值：$w")
            return state
        }

        val clamped = w < CELL_MIN || w > CELL_MAX
        cell = w.coerceIn(CELL_MIN, CELL_MAX)
        cellKnown = true
        val idempotent = lastRawCell != null && lastRawDesk != null &&
            lastRawCell == w && lastRawDesk == desk
        lastRawCell = w
        lastRawDesk = desk

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcarrelMark.CLAMPED
            }
            computeUsable() < NARROW_THRESHOLD -> {
                degraded = true
                stats = stats.copy(tooNarrowCount = stats.tooNarrowCount + 1)
                lastMark = ShelfcarrelMark.TOO_NARROW
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfcarrelMark.IDEMPOTENT
            }
            else -> lastMark = ShelfcarrelMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDesk(d: Float): CarrelState {
        if (stage == ShelfcarrelStage.Failed) {
            return reject()
        }
        // 判据⑥：未设格宽时桌深动作被拒，快照保持空态。
        if (!cellKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("桌深非有限值：$d")
            return state
        }

        val clamped = d < DESK_MIN || d > DESK_MAX
        desk = d.coerceIn(DESK_MIN, DESK_MAX)
        val idempotent = lastRawCell != null && lastRawDesk != null &&
            lastRawCell == cell && lastRawDesk == d
        lastRawCell = cell
        lastRawDesk = d

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcarrelMark.CLAMPED
            }
            computeUsable() < NARROW_THRESHOLD -> {
                degraded = true
                stats = stats.copy(tooNarrowCount = stats.tooNarrowCount + 1)
                lastMark = ShelfcarrelMark.TOO_NARROW
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfcarrelMark.IDEMPOTENT
            }
            else -> lastMark = ShelfcarrelMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CarrelState {
        cell = CELL_MIN
        desk = DESK_MIN
        cellKnown = false
        lastRawCell = null
        lastRawDesk = null
        degraded = false
        stage = ShelfcarrelStage.Empty
        reason = null
        lastMark = ShelfcarrelMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfcarrelStage.Failed) {
            return
        }
        stage = when {
            !cellKnown -> ShelfcarrelStage.Empty
            degraded -> ShelfcarrelStage.Degraded
            else -> ShelfcarrelStage.Ready
        }
    }

    private fun reject(): CarrelState {
        lastMark = ShelfcarrelMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfcarrelStage.Failed
        lastMark = ShelfcarrelMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): CarrelState {
        val usable = computeUsable()
        state = CarrelState(
            spec = CarrelSpec(cellWidthDp = cell, deskDepthDp = desk),
            usable = usable,
            tooNarrow = usable < NARROW_THRESHOLD,
        )
        return state
    }

    /** 可用度 = min(1, 格宽/900×0.6 + 桌深/700×0.4)，钳到 [0, 1]（判据③）。 */
    private fun computeUsable(): Float {
        val raw = cell / CELL_BASE * CELL_WEIGHT + desk / DESK_BASE * DESK_WEIGHT
        return min(USABLE_MAX, raw.coerceIn(0f, USABLE_MAX))
    }
}
