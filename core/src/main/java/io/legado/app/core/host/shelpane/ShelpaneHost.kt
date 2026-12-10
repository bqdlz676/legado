package io.legado.app.core.host.shelpane

/**
 * 书架分栏布局装配器（纯 JVM，可单测）。
 *
 * 职责：接收 [ShelpaneEvent]，按屏宽与列数把书序映射到行列下标，产出不可变
 * [PaneLayoutState] 与显式 [PaneStage]。本包不读系统时钟，不做任何平台绘制。
 *
 * 判据口径：
 * - 判据①：列数先取期望列数并钳到 [COLUMNS_MIN, COLUMNS_MAX]；无期望时按屏宽折算；
 * - 判据②：整栏 capacity = rows × columns，rows = 书数向上整除列数；
 * - 判据③：书序 index → row = index / columns，col = index % columns；
 * - 判据④：width <= 0、gap < 0、padding < 0、count < 0 记非法，落 Failed；
 * - 判据⑤：书数整除 / 余一列的边界由 rows 与 cells 长度体现；
 * - 判据⑥：Ready / Degraded / Empty / Failed 四态封闭。
 */
class ShelfpaneHost {

    /** 当前布局快照（不可变，外部只读）。 */
    var state: PaneLayoutState = emptyLayout()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PaneStage = PaneStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PaneMark = PaneMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfpaneStats = ShelfpaneStats.Empty
        private set

    /** 是否出现过列数被钳；一旦出现持续保持 Degraded。 */
    private var clampedSeen: Boolean = false

    /** 是否出现过非法几何参数；一旦出现落 Failed。 */
    private var invalidSeen: Boolean = false

    /**
     * 事件入口；事件总数无条件累计。
     * 为什么事件收口在这一个分派：列数折算钳制、行列下标映射与四态判定只此一处改内部布局，
     * 外部不就地改列数行号，保证 Ready/Degraded/Empty/Failed 迁移与容量口径一致。
     */
    fun dispatch(event: ShelfpaneEvent): PaneLayoutState {
        if (event !is ShelfpaneEvent.Reset) {
            stats = stats.copy(eventTotal = stats.eventTotal + 1)
        }
        return when (event) {
            is ShelfpaneEvent.DataReady -> onDataReady(event.width, event.count, event.gap, event.padding, event.hintColumns)
            is ShelfpaneEvent.SetColumns -> onSetColumns(event.columns)
            is ShelfpaneEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(width: Int, count: Int, gap: Int, padding: Int, hintColumns: Int): PaneLayoutState {
        // 判据④：几何参数非法直接落 Failed，不产出网格。
        if (width <= 0 || gap < 0 || padding < 0 || count < 0) {
            invalidSeen = true
            lastMark = PaneMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            refreshStage()
            return state
        }
        // 判据①：期望列数显式给定时按原值钳到 [MIN, MAX] 并计越界；负哨兵表示无期望，按屏宽折算。
        val wanted = if (hintColumns < 0) deriveColumns(width, padding) else hintColumns
        val clamped = wanted < COLUMNS_MIN || wanted > COLUMNS_MAX
        val columns = wanted.coerceIn(COLUMNS_MIN, COLUMNS_MAX)
        if (clamped) {
            clampedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        val rows = if (count == 0) 0 else (count + columns - 1) / columns
        val capacity = rows * columns
        val cells = buildCells(count, columns)
        state = PaneLayoutState(
            width = width,
            gap = gap,
            padding = padding,
            columns = columns,
            rows = rows,
            capacity = capacity,
            cells = cells,
        )
        lastMark = when {
            count == 0 -> PaneMark.EMPTY_INPUT
            clamped -> PaneMark.CLAMPED
            else -> PaneMark.PLAIN
        }
        if (count == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
        }
        refreshStage()
        return state
    }

    private fun onSetColumns(columns: Int): PaneLayoutState {
        val next = columns.coerceIn(COLUMNS_MIN, COLUMNS_MAX)
        val clamped = columns < COLUMNS_MIN || columns > COLUMNS_MAX
        if (clamped) {
            clampedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        val count = state.cells.size
        val rows = if (count == 0) 0 else (count + next - 1) / next
        state = state.copy(columns = next, rows = rows, capacity = rows * next, cells = buildCells(count, next))
        lastMark = if (clamped) PaneMark.CLAMPED else PaneMark.PLAIN
        refreshStage()
        return state
    }

    private fun onReset(): PaneLayoutState {
        state = emptyLayout()
        lastMark = PaneMark.PLAIN
        refreshStage()
        return state
    }

    /** 判据③：书序展开为行列下标；count 为 0 时返回空表。 */
    private fun buildCells(count: Int, columns: Int): List<PaneCell> {
        val out = ArrayList<PaneCell>(if (count < 0) 0 else count)
        var i = 0
        while (i < count) {
            out.add(PaneCell(index = i, row = i / columns, col = i % columns))
            i += 1
        }
        return out
    }

    /** 判据①：无期望列数时按可用宽度折算，再交钳制闸收口。 */
    private fun deriveColumns(width: Int, padding: Int): Int {
        val usable = width - padding * 2
        if (usable <= 0) return COLUMNS_MIN
        return usable / MIN_CARD_WIDTH
    }

    /** 按非法标记 / 降级标记 / 是否有书位落四态；统计累计值不在复位时清零。 */
    private fun refreshStage() {
        stage = when {
            invalidSeen -> PaneStage.Failed
            state.cells.isEmpty() -> PaneStage.Empty
            clampedSeen -> PaneStage.Degraded
            else -> PaneStage.Ready
        }
    }

    companion object {
        /** 判据①：合法列数区间。 */
        const val COLUMNS_MIN: Int = 1
        const val COLUMNS_MAX: Int = 8

        /** 判据①：折算列数时单卡最小宽度（整数像素）。 */
        const val MIN_CARD_WIDTH: Int = 120

        /** 空布局默认几何。 */
        private fun emptyLayout(): PaneLayoutState = PaneLayoutState(
            width = 0,
            gap = 0,
            padding = 0,
            columns = COLUMNS_MIN,
            rows = 0,
            capacity = 0,
            cells = emptyList(),
        )
    }
}
