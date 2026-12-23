package io.legado.app.core.host.windowlattice

import io.legado.app.core.host.windowlattice.LatticeCell
import io.legado.app.core.host.windowlattice.LatticeMark
import io.legado.app.core.host.windowlattice.LatticeStage
import io.legado.app.core.host.windowlattice.LatticeState
import io.legado.app.core.host.windowlattice.WindowLatticeEvent
import io.legado.app.core.host.windowlattice.WindowLatticeStats
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * 窗棂格状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，收格与校验规则
 * 收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① rows / cols 钳到 [2, 12]，越界计 clamped。
 * - ② rows × cols 超出 144 时按比例收格，计 trimmed。
 * - ③ cells 的 row / col 越界丢弃，计 dropped。
 * - ④ ToggleCell 到不存在的格子被拒，计 rejected。
 * - ⑤ 同 (row, col) 重复格保留先到者，计 deduped。
 * - ⑥ 四态 Ready / Degraded（clamped / trimmed / dropped / deduped）/ Empty / Failed。
 */
class WindowLatticeHost {

    private companion object {
        /** 网格维度下限（判据①）。 */
        const val GRID_MIN = 2

        /** 网格维度上限（判据①）。 */
        const val GRID_MAX = 12

        /** 网格格点积上限（判据②）。 */
        const val MAX_CELLS = 144

        /** 翻转补格的默认跨格数。 */
        const val DEFAULT_SPAN = 1
    }

    /** 当前窗棂快照（不可变，外部只读）。 */
    var state: LatticeState = LatticeState(cells = emptyList(), rows = 0, cols = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: LatticeStage = LatticeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LatticeMark = LatticeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WindowLatticeStats = WindowLatticeStats.Empty
        private set

    /** 当前网格行数；0 表示未铺格（Empty 判据⑥）。 */
    private var rows: Int = 0

    /** 当前网格列数；0 表示未铺格。 */
    private var cols: Int = 0

    /** 当前格点序列。 */
    private var cells: List<LatticeCell> = emptyList()

    /** 降级置位：发生过 clamped / trimmed / dropped / deduped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: WindowLatticeEvent): LatticeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WindowLatticeEvent.Resize -> onResize(event.rows, event.cols)
            is WindowLatticeEvent.DataReady -> onDataReady(event.cells)
            is WindowLatticeEvent.ToggleCell -> onToggleCell(event.row, event.col)
            is WindowLatticeEvent.Reset -> onReset()
        }
    }

    private fun onResize(rawRows: Int, rawCols: Int): LatticeState {
        if (stage == LatticeStage.Failed) {
            return reject()
        }

        val rawProduct = rawRows.toFloat() * rawCols.toFloat()
        var trimmed = false
        var scaledRows = rawRows
        var scaledCols = rawCols
        if (rawProduct > MAX_CELLS) {
            trimmed = true
            val k = sqrt(MAX_CELLS / rawProduct)
            scaledRows = floor(rawRows * k).toInt().coerceAtLeast(GRID_MIN)
            scaledCols = floor(rawCols * k).toInt().coerceAtLeast(GRID_MIN)
            val scaledProduct = scaledRows * scaledCols
            if (scaledProduct > MAX_CELLS) {
                scaledCols = (MAX_CELLS / scaledRows).coerceAtLeast(GRID_MIN)
            }
        }

        val clamped = scaledRows < GRID_MIN || scaledRows > GRID_MAX ||
            scaledCols < GRID_MIN || scaledCols > GRID_MAX
        rows = scaledRows.coerceIn(GRID_MIN, GRID_MAX)
        cols = scaledCols.coerceIn(GRID_MIN, GRID_MAX)

        val kept = mutableListOf<LatticeCell>()
        var dropped = 0
        for (cell in cells) {
            if (inBounds(cell.row, cell.col)) {
                kept.add(cell)
            } else {
                dropped += 1
            }
        }
        cells = kept

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (trimmed) {
            degraded = true
            stats = stats.copy(trimmedCount = stats.trimmedCount + 1)
        }
        if (dropped > 0) {
            degraded = true
            stats = stats.copy(droppedCount = stats.droppedCount + dropped)
        }
        lastMark = when {
            trimmed -> LatticeMark.TRIMMED
            clamped -> LatticeMark.CLAMPED
            else -> LatticeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onDataReady(rawCells: List<LatticeCell>): LatticeState {
        if (stage == LatticeStage.Failed) {
            return reject()
        }

        val kept = mutableListOf<LatticeCell>()
        var dropped = 0
        var deduped = 0
        val seen = mutableSetOf<Pair<Int, Int>>()
        for (cell in rawCells) {
            if (!inBounds(cell.row, cell.col)) {
                dropped += 1
                continue
            }
            val key = cell.row to cell.col
            if (seen.contains(key)) {
                deduped += 1
                continue
            }
            seen.add(key)
            kept.add(cell)
        }
        cells = kept

        if (dropped > 0) {
            degraded = true
            stats = stats.copy(droppedCount = stats.droppedCount + dropped)
        }
        if (deduped > 0) {
            degraded = true
            stats = stats.copy(dedupedCount = stats.dedupedCount + deduped)
        }
        lastMark = when {
            dropped > 0 -> LatticeMark.DROPPED
            deduped > 0 -> LatticeMark.DEDUPED
            else -> LatticeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onToggleCell(row: Int, col: Int): LatticeState {
        if (stage == LatticeStage.Failed) {
            return reject()
        }
        if (!inBounds(row, col)) {
            return reject()
        }
        val index = cells.indexOfFirst { it.row == row && it.col == col }
        val next = cells.toMutableList()
        if (index >= 0) {
            next.removeAt(index)
        } else {
            next.add(LatticeCell(row = row, col = col, span = DEFAULT_SPAN))
        }
        cells = next
        lastMark = LatticeMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): LatticeState {
        rows = 0
        cols = 0
        cells = emptyList()
        degraded = false
        stage = LatticeStage.Empty
        reason = null
        lastMark = LatticeMark.PLAIN
        return publish()
    }

    /** 坐标是否落在当前网格内（判据③④）。 */
    private fun inBounds(row: Int, col: Int): Boolean =
        rows > 0 && row in 0 until rows && col in 0 until cols

    private fun refreshStage() {
        if (stage == LatticeStage.Failed) {
            return
        }
        stage = when {
            rows == 0 -> LatticeStage.Empty
            degraded -> LatticeStage.Degraded
            else -> LatticeStage.Ready
        }
    }

    private fun reject(): LatticeState {
        lastMark = LatticeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): LatticeState {
        state = LatticeState(cells = cells, rows = rows, cols = cols)
        return state
    }
}
