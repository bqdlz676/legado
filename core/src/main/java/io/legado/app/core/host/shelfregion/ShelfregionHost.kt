package io.legado.app.core.host.shelfregion

/**
 * 书架区域命中装配器（纯 JVM，可单测；为什么这样做：事件进、快照出，坐标换算与命中 /
 * 未命中判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 职责：接收 [ShelfregionEvent]，把点击坐标换算成网格行列，再落到书序下标；
 * 越界 / 间隙 / 空位 / 无网格分别给出未命中原因，产出不可变 [ShelfregionState]。
 *
 * 判据口径：
 * - 判据①：列号 = (x - padding) / (cellWidth + gap)，行号同理；
 * - 判据②：命中下标 = row × columns + col；
 * - 判据③：坐标落在卡间距条带内记间隙未命中；
 * - 判据④：列 / 行超出网格范围记越界未命中；
 * - 判据⑤：下标超出书数记空位未命中；网格几何非法落 Failed；
 * - 判据⑥：Ready / Degraded / Empty / Failed 四态封闭。
 */
class ShelfregionHost {

    /** 当前命中快照（不可变，外部只读）。 */
    var state: ShelfregionState = emptyState()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RegionStage = RegionStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RegionMark = RegionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfregionStats = ShelfregionStats.Empty
        private set

    /** 网格是否已就绪；未就绪时点击一律记无网格未命中。 */
    private var gridReady: Boolean = false

    /** 是否出现过非法网格；一旦出现落 Failed。 */
    private var invalidSeen: Boolean = false

    /** 事件入口；点击事件累计入 tapTotal。 */
    fun dispatch(event: ShelfregionEvent): ShelfregionState {
        return when (event) {
            is ShelfregionEvent.GridReady -> onGridReady(event)
            is ShelfregionEvent.Tap -> onTap(event.x, event.y)
            is ShelfregionEvent.Reset -> onReset()
        }
    }

    private fun onGridReady(event: ShelfregionEvent.GridReady): ShelfregionState {
        val grid = RegionGrid(
            columns = event.columns,
            rows = event.rows,
            cellWidth = event.cellWidth,
            cellHeight = event.cellHeight,
            gap = event.gap,
            padding = event.padding,
            count = event.count,
        )
        if (!isValid(grid)) {
            invalidSeen = true
            lastMark = RegionMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            refreshStage()
            return state
        }
        gridReady = true
        state = ShelfregionState(grid = grid, hit = RegionHit.Miss(REASON_NO_GRID))
        lastMark = RegionMark.PLAIN
        refreshStage()
        return state
    }

    private fun onTap(x: Int, y: Int): ShelfregionState {
        stats = stats.copy(tapTotal = stats.tapTotal + 1)
        if (invalidSeen || !gridReady) {
            state = state.copy(hit = RegionHit.Miss(REASON_NO_GRID))
            lastMark = RegionMark.MISS
            stats = stats.copy(missCount = stats.missCount + 1)
            refreshStage()
            return state
        }
        val grid = state.grid
        val innerX = x - grid.padding
        val innerY = y - grid.padding
        if (innerX < 0 || innerY < 0) {
            return miss(RegionMark.OUT_OF_BOUNDS, REASON_OUT_OF_BOUNDS)
        }
        val col = innerX / (grid.cellWidth + grid.gap)
        val row = innerY / (grid.cellHeight + grid.gap)
        val remX = innerX - col * (grid.cellWidth + grid.gap)
        val remY = innerY - row * (grid.cellHeight + grid.gap)
        if (col >= grid.columns || row >= grid.rows) {
            return miss(RegionMark.OUT_OF_BOUNDS, REASON_OUT_OF_BOUNDS)
        }
        if (remX >= grid.cellWidth || remY >= grid.cellHeight) {
            return miss(RegionMark.MISS, REASON_GAP)
        }
        val index = row * grid.columns + col
        if (index >= grid.count) {
            return miss(RegionMark.MISS, REASON_EMPTY_SLOT)
        }
        state = state.copy(hit = RegionHit.Hit(index = index, row = row, col = col))
        lastMark = RegionMark.HIT
        stats = stats.copy(hitCount = stats.hitCount + 1)
        refreshStage()
        return state
    }

    private fun miss(mark: RegionMark, reason: String): ShelfregionState {
        state = state.copy(hit = RegionHit.Miss(reason))
        lastMark = mark
        stats = stats.copy(
            missCount = stats.missCount + 1,
            outOfBoundsCount = stats.outOfBoundsCount + if (mark == RegionMark.OUT_OF_BOUNDS) 1 else 0,
        )
        refreshStage()
        return state
    }

    private fun onReset(): ShelfregionState {
        state = emptyState()
        gridReady = false
        lastMark = RegionMark.PLAIN
        refreshStage()
        return state
    }

    private fun isValid(grid: RegionGrid): Boolean = grid.columns > 0 &&
        grid.rows > 0 &&
        grid.cellWidth > 0 &&
        grid.cellHeight > 0 &&
        grid.gap >= 0 &&
        grid.padding >= 0 &&
        grid.count >= 0

    /** 按非法标记 / 网格就绪 / 最近命中落四态；统计累计值不在复位时清零。 */
    private fun refreshStage() {
        stage = when {
            invalidSeen -> RegionStage.Failed
            !gridReady -> RegionStage.Empty
            state.hit is RegionHit.Hit -> RegionStage.Ready
            else -> RegionStage.Degraded
        }
    }

    companion object {
        /** 未命中原因文案键：越出网格边界。 */
        const val REASON_OUT_OF_BOUNDS: String = "region.miss.out_of_bounds"

        /** 未命中原因文案键：落在卡间距条带。 */
        const val REASON_GAP: String = "region.miss.gap"

        /** 未命中原因文案键：空位（下标超书数）。 */
        const val REASON_EMPTY_SLOT: String = "region.miss.empty_slot"

        /** 未命中原因文案键：网格尚未就绪。 */
        const val REASON_NO_GRID: String = "region.miss.no_grid"

        private fun emptyState(): ShelfregionState = ShelfregionState(
            grid = RegionGrid(columns = 0, rows = 0, cellWidth = 0, cellHeight = 0, gap = 0, padding = 0, count = 0),
            hit = RegionHit.Miss(REASON_NO_GRID),
        )
    }
}
