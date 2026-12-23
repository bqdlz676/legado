package io.legado.app.core.host.inkgridpaper

import io.legado.app.core.host.inkgridpaper.GridMark
import io.legado.app.core.host.inkgridpaper.GridSpec
import io.legado.app.core.host.inkgridpaper.GridStage
import io.legado.app.core.host.inkgridpaper.GridState
import io.legado.app.core.host.inkgridpaper.InkgridpaperEvent
import io.legado.app.core.host.inkgridpaper.InkgridpaperStats

/**
 * 稿纸格状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，钳制与压制规则
 * 收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① rows / cols 钳到 [1, 60]，越界计 clamped。
 * - ② linePx 钳到 [0.5, 2.0]，越界计 clamped。
 * - ③ rows × cols > 1200 时自动置 visible = false，计 suppressed。
 * - ④ 行列都不小于 1 且有 linePx 才算可用；未设尺寸落 Empty。
 * - ⑤ 显式 SetVisible(true) 若无尺寸则被拒，计 rejected。
 * - ⑥ 四态 Ready / Degraded（clamped / suppressed）/ Empty（未设尺寸）/ Failed。
 */
class InkgridpaperHost {

    private companion object {
        /** 网格维度下限（判据①）。 */
        const val GRID_MIN = 1

        /** 网格维度上限（判据①）。 */
        const val GRID_MAX = 60

        /** 线宽下限（判据②）。 */
        const val LINE_MIN = 0.5f

        /** 线宽上限（判据②）。 */
        const val LINE_MAX = 2.0f

        /** 行列积上限：超过则格线过密糊屏，自动压制（判据③）。 */
        const val MAX_CELLS = 1200

        /** 未显式设线宽时，铺格采用的默认线宽。 */
        const val DEFAULT_LINE_PX = 1.0f
    }

    /** 当前稿纸格快照（不可变，外部只读）。 */
    var state: GridState = GridState(GridSpec(rows = 0, cols = 0, linePx = 0f), visible = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GridStage = GridStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GridMark = GridMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkgridpaperStats = InkgridpaperStats.Empty
        private set

    /** 当前行数；0 表示未设尺寸（Empty 判据⑥）。 */
    private var rows: Int = 0

    /** 当前列数；0 表示未设尺寸。 */
    private var cols: Int = 0

    /** 当前线宽；0f 表示尚未设线宽。 */
    private var linePx: Float = 0f

    /** 显式可见性开关；过密压制由快照侧按行列积再叠加。 */
    private var visibleFlag: Boolean = true

    /** 降级置位：发生过 clamped / suppressed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkgridpaperEvent): GridState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkgridpaperEvent.Resize -> onResize(event.rows, event.cols)
            is InkgridpaperEvent.SetLineWidth -> onSetLineWidth(event.width)
            is InkgridpaperEvent.SetVisible -> onSetVisible(event.flag)
            is InkgridpaperEvent.Reset -> onReset()
        }
    }

    private fun onResize(rawRows: Int, rawCols: Int): GridState {
        if (stage == GridStage.Failed) {
            return reject()
        }

        val rowsClamped = rawRows < GRID_MIN || rawRows > GRID_MAX
        val colsClamped = rawCols < GRID_MIN || rawCols > GRID_MAX
        rows = rawRows.coerceIn(GRID_MIN, GRID_MAX)
        cols = rawCols.coerceIn(GRID_MIN, GRID_MAX)
        if (linePx <= 0f) {
            linePx = DEFAULT_LINE_PX
        }

        val suppressed = rows * cols > MAX_CELLS
        visibleFlag = true
        if (suppressed) {
            degraded = true
            stats = stats.copy(suppressedCount = stats.suppressedCount + 1)
        }
        if (rowsClamped || colsClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            suppressed -> GridMark.SUPPRESSED
            rowsClamped || colsClamped -> GridMark.CLAMPED
            else -> GridMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLineWidth(width: Float): GridState {
        if (stage == GridStage.Failed) {
            return reject()
        }
        if (!width.isFinite()) {
            stage = GridStage.Failed
            reason = "linePx 非有限值：$width"
            lastMark = GridMark.PLAIN
            return publish()
        }

        val clamped = width < LINE_MIN || width > LINE_MAX
        linePx = width.coerceIn(LINE_MIN, LINE_MAX)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) GridMark.CLAMPED else GridMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetVisible(flag: Boolean): GridState {
        if (stage == GridStage.Failed) {
            return reject()
        }
        if (flag && rows == 0) {
            return reject()
        }
        visibleFlag = flag
        lastMark = GridMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GridState {
        rows = 0
        cols = 0
        linePx = 0f
        visibleFlag = true
        degraded = false
        stage = GridStage.Empty
        reason = null
        lastMark = GridMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == GridStage.Failed) {
            return
        }
        stage = when {
            rows == 0 -> GridStage.Empty
            degraded -> GridStage.Degraded
            else -> GridStage.Ready
        }
    }

    private fun reject(): GridState {
        lastMark = GridMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): GridState {
        val dense = rows * cols > MAX_CELLS
        val effectiveVisible = visibleFlag && !dense && rows > 0
        state = GridState(
            spec = GridSpec(rows = rows, cols = cols, linePx = linePx),
            visible = effectiveVisible,
        )
        return state
    }
}
