package io.legado.app.core.host.shelfcupboard

import io.legado.app.core.host.shelfcupboard.CupboardSpec
import io.legado.app.core.host.shelfcupboard.CupboardState
import io.legado.app.core.host.shelfcupboard.ShelfcupboardEvent
import io.legado.app.core.host.shelfcupboard.ShelfcupboardMark
import io.legado.app.core.host.shelfcupboard.ShelfcupboardStage
import io.legado.app.core.host.shelfcupboard.ShelfcupboardStats

/**
 * 书架柜状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柜宽钳制、
 * 门扇折算与双开判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① widthMm 钳到 [300, 2400]，越界计 clamped。
 * - ② shelfCount 钳到 [1, 10]，越界计 clamped。
 * - ③ doorLeaves：widthMm ≤ 600 取 1，≤ 1200 取 2，否则 4。
 * - ④ doorLeaves > 2 时 doubleDoor=true，计 doubleDoor。
 * - ⑤ 同 width+shelf 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / doubleDoor）/ Empty（未设柜宽）/ Failed。
 */
class ShelfcupboardHost {

    private companion object {
        /** 柜宽下限（判据①）。 */
        const val WIDTH_MIN = 300f

        /** 柜宽上限（判据①）。 */
        const val WIDTH_MAX = 2400f

        /** 层数下限（判据②）。 */
        const val SHELF_MIN = 1

        /** 层数上限（判据②）。 */
        const val SHELF_MAX = 10

        /** 单开门宽上限：柜宽 ≤ 该值取 1 扇（判据③）。 */
        const val SINGLE_MAX = 600f

        /** 双开门宽上限：柜宽 ≤ 该值取 2 扇，超出取 4 扇（判据③）。 */
        const val TWO_LEAF_MAX = 1200f
    }

    /** 当前书柜快照（不可变，外部只读）。 */
    var state: CupboardState = CupboardState(
        spec = CupboardSpec(widthMm = 0f, shelfCount = 0),
        doorLeaves = 0,
        doubleDoor = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfcupboardStage = ShelfcupboardStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfcupboardMark = ShelfcupboardMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcupboardStats = ShelfcupboardStats.Empty
        private set

    /** 当前柜宽（已钳制）。 */
    private var widthMm: Float = 0f

    /** 当前层数（已钳制）。 */
    private var shelfCount: Int = 0

    /** 是否已设柜宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 当前门扇数（快照回读）。 */
    private var doorLeaves: Int = 0

    /** 当前双开标记（快照回读）。 */
    private var doubleDoor: Boolean = false

    /** 上一条原始柜宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始层数；用于判据⑤幂等比对。 */
    private var rawShelf: Int? = null

    /** 降级置位：发生过 clamped / doubleDoor 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcupboardEvent): CupboardState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfcupboardEvent.SetWidth -> onSetWidth(event.mm)
            is ShelfcupboardEvent.DataReady -> onDataReady(event.n)
            ShelfcupboardEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(w: Float): CupboardState {
        if (stage == ShelfcupboardStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("柜宽非有限值：$w")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同柜宽同层数幂等，早退不改状态，避免重复累加双开 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == w && rawShelf != null && rawShelf == shelfCount
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcupboardMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        widthMm = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = w
        rawShelf = shelfCount

        recomputeDoor()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcupboardMark.CLAMPED
            }
            doubleDoor -> {
                degraded = true
                stats = stats.copy(doubleDoorCount = stats.doubleDoorCount + 1)
                lastMark = ShelfcupboardMark.DOOR_DOUBLE
            }
            else -> lastMark = ShelfcupboardMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onDataReady(n: Int): CupboardState {
        if (stage == ShelfcupboardStage.Failed) {
            return reject()
        }
        // 判据⑥：未设柜宽时层数上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }

        // 判据⑤：连续同层数同柜宽幂等，早退不改状态。
        val idempotent = rawShelf != null && rawShelf == n && rawWidth != null && rawWidth == widthMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcupboardMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SHELF_MIN || n > SHELF_MAX
        shelfCount = n.coerceIn(SHELF_MIN, SHELF_MAX)
        rawShelf = n

        recomputeDoor()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcupboardMark.CLAMPED
            }
            doubleDoor -> {
                degraded = true
                stats = stats.copy(doubleDoorCount = stats.doubleDoorCount + 1)
                lastMark = ShelfcupboardMark.DOOR_DOUBLE
            }
            else -> lastMark = ShelfcupboardMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CupboardState {
        widthMm = 0f
        shelfCount = 0
        widthKnown = false
        doorLeaves = 0
        doubleDoor = false
        rawWidth = null
        rawShelf = null
        degraded = false
        stage = ShelfcupboardStage.Empty
        reason = null
        lastMark = ShelfcupboardMark.PLAIN
        return publish()
    }

    /** 判据③：柜宽 ≤600 取 1 扇，≤1200 取 2 扇，否则 4 扇；判据④：门扇数 >2 判双开。 */
    private fun recomputeDoor() {
        doorLeaves = when {
            widthMm <= SINGLE_MAX -> 1
            widthMm <= TWO_LEAF_MAX -> 2
            else -> 4
        }
        doubleDoor = doorLeaves > 2
    }

    private fun refreshStage() {
        if (stage == ShelfcupboardStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ShelfcupboardStage.Empty
            degraded -> ShelfcupboardStage.Degraded
            else -> ShelfcupboardStage.Ready
        }
    }

    private fun reject(): CupboardState {
        lastMark = ShelfcupboardMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfcupboardStage.Failed
        lastMark = ShelfcupboardMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): CupboardState {
        state = CupboardState(
            spec = CupboardSpec(widthMm = widthMm, shelfCount = shelfCount),
            doorLeaves = doorLeaves,
            doubleDoor = doubleDoor,
        )
        return state
    }
}
