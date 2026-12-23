package io.legado.app.core.host.gridcell

import io.legado.app.core.host.gridcell.CellSnapshot
import io.legado.app.core.host.gridcell.CellSpec
import io.legado.app.core.host.gridcell.GridcellEvent
import io.legado.app.core.host.gridcell.GridcellMark
import io.legado.app.core.host.gridcell.GridcellStage
import io.legado.app.core.host.gridcell.GridcellStats
import kotlin.math.abs
import kotlin.math.max

/**
 * 方格版心状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，
 * 横纵格数推导与余边均衡判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型，时间戳由调用方入参带入）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cols = width / side，rows = height / side；余边左右、上下均分。
 * - ② 两侧差 ≤ 1 且横纵余边之差 ≤ 1 计均衡，否则 Degraded。
 * - ⑤ 整除前先判零，side ≤ 0 落 Failed，不做除零兜底。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed，全程无 null 兜底。
 */
class GridcellHost {

    companion object {
        /** 均衡允许的最大两侧差（判据②）。 */
        const val BALANCE_MAX_DIFF = 1

        /** 失败原因：版心宽非法。 */
        const val REASON_WIDTH_ILLEGAL = "grid.cell.width_illegal"

        /** 失败原因：版心高非法。 */
        const val REASON_HEIGHT_ILLEGAL = "grid.cell.height_illegal"

        /** 失败原因：格边长非法。 */
        const val REASON_SIDE_ILLEGAL = "grid.cell.side_illegal"
    }

    /** 当前分格快照（不可变，外部只读）。 */
    var state: CellSnapshot = CellSnapshot(0, 0, 0, 0, 0, 0, true, 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GridcellStage = GridcellStage.Empty
        private set

    /** 失败原因键；常规态为空串，不用 null 占位。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GridcellMark = GridcellMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GridcellStats = GridcellStats.Empty
        private set

    /** 版心是否已设置；未设置落 Empty（判据⑥）。 */
    private var pageSet: Boolean = false

    /** 格边长是否已设置。 */
    private var sideSet: Boolean = false

    /** 当前版心宽。 */
    private var width: Int = 0

    /** 当前版心高。 */
    private var height: Int = 0

    /** 当前格边长。 */
    private var side: Int = 0

    /** 降级置位：发生过不均衡即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: GridcellEvent): CellSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GridcellEvent.SetPage -> onSetPage(event.width, event.height)
            is GridcellEvent.SetSide -> onSetSide(event.side)
            GridcellEvent.Reset -> onReset()
        }
    }

    private fun onSetPage(w: Int, h: Int): CellSnapshot {
        if (stage == GridcellStage.Failed) {
            return reject()
        }
        if (w <= 0) {
            enterFailed(REASON_WIDTH_ILLEGAL)
            return publish()
        }
        if (h <= 0) {
            enterFailed(REASON_HEIGHT_ILLEGAL)
            return publish()
        }
        width = w
        height = h
        pageSet = true
        recompute()
        stats = stats.copy(successCount = stats.successCount + 1)
        return publish()
    }

    private fun onSetSide(s: Int): CellSnapshot {
        if (stage == GridcellStage.Failed) {
            return reject()
        }
        if (s <= 0) {
            enterFailed(REASON_SIDE_ILLEGAL)
            return publish()
        }
        side = s
        sideSet = true
        recompute()
        stats = stats.copy(successCount = stats.successCount + 1)
        return publish()
    }

    /** 整除守卫：除数为零返回 0，绝不触发除零异常（判据⑤）。 */
    private fun guardDivide(dividend: Int, divisor: Int): Int {
        if (divisor == 0) {
            return 0
        }
        return dividend / divisor
    }

    /** 由当前版心与格边长推导格数、余边与均衡度（判据①②）。 */
    private fun computeGrid(): CellSnapshot {
        val cols = guardDivide(width, side)
        val rows = guardDivide(height, side)
        val remX = width - cols * side
        val remY = height - rows * side
        val left = remX / 2
        val right = remX - left
        val top = remY / 2
        val bottom = remY - top
        val diffX = abs(right - left)
        val diffY = abs(bottom - top)
        val axisDiff = abs(remX - remY)
        val imbalance = max(diffX, max(diffY, axisDiff))
        val balanced = imbalance <= BALANCE_MAX_DIFF
        return CellSnapshot(cols, rows, left, right, top, bottom, balanced, imbalance)
    }

    private fun recompute() {
        if (!pageSet || !sideSet) {
            stage = GridcellStage.Empty
            reason = ""
            lastMark = GridcellMark.PLAIN
            return
        }
        val snapshot = computeGrid()
        state = snapshot
        if (!snapshot.balanced) {
            degraded = true
            stats = stats.copy(imbalancedCount = stats.imbalancedCount + 1)
            lastMark = GridcellMark.IMBALANCED
        } else {
            lastMark = GridcellMark.PLAIN
            if (!degraded) {
                stats = stats.copy(balancedCount = stats.balancedCount + 1)
            }
        }
        refreshStage()
    }

    private fun refreshStage() {
        if (stage == GridcellStage.Failed) {
            return
        }
        stage = when {
            !pageSet || !sideSet -> GridcellStage.Empty
            degraded -> GridcellStage.Degraded
            else -> GridcellStage.Ready
        }
    }

    private fun enterFailed(reasonKey: String) {
        stage = GridcellStage.Failed
        reason = reasonKey
        lastMark = GridcellMark.REJECTED
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun reject(): CellSnapshot {
        lastMark = GridcellMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun onReset(): CellSnapshot {
        pageSet = false
        sideSet = false
        width = 0
        height = 0
        side = 0
        degraded = false
        stage = GridcellStage.Empty
        reason = ""
        lastMark = GridcellMark.PLAIN
        state = CellSnapshot(0, 0, 0, 0, 0, 0, true, 0)
        return publish()
    }

    private fun publish(): CellSnapshot = state

    /** 当前规格只读视图，供壳层回显版心与格边长。 */
    fun spec(): CellSpec = CellSpec(width, height, side)
}
