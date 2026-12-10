package io.legado.app.core.host.tapgrid

import io.legado.app.core.host.tapgrid.TapgridAction
import io.legado.app.core.host.tapgrid.TapgridCol
import io.legado.app.core.host.tapgrid.TapgridConfig
import io.legado.app.core.host.tapgrid.TapgridEvent
import io.legado.app.core.host.tapgrid.TapgridMark
import io.legado.app.core.host.tapgrid.TapgridRow
import io.legado.app.core.host.tapgrid.TapgridSnapshot
import io.legado.app.core.host.tapgrid.TapgridStage
import io.legado.app.core.host.tapgrid.TapgridZone
import io.legado.app.core.host.tapgrid.TapgridStats

/**
 * 九宫分区迁移器（纯 JVM，可单测）。
 *
 * 判定口径（阈值入参，整数几何）：
 * - 列 / 行各按三等分；边缘容差带内的落点直接归边缘列 / 行；
 * - 左列一律上一页，右列一律下一页；中栏上行加书签、中行菜单、下行进度；
 * - 落点越界、尺寸非正、时刻为负、容差为负：落对应拒收或非法态，不抛异常；
 * - 四态 Ready / Degraded(有损耗) / Empty(无样本) / Failed(非法入参)。
 *
 * 时间口径：毫秒值由事件携带，Host 内部不取系统时钟，回放测试可构造任意时刻序列。
 */
class TapgridHost {

    /** 初始占位快照：未命中任何分区。 */
    var state: TapgridSnapshot = TapgridSnapshot(
        zone = TapgridZone.LEFT_TOP,
        action = TapgridAction.PREV_PAGE,
        col = TapgridCol.LEFT,
        row = TapgridRow.TOP,
        inside = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TapgridStage = TapgridStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TapgridMark = TapgridMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TapgridStats = TapgridStats.Empty
        private set

    /** 当前边缘容差（px），默认 12。 */
    private var config: TapgridConfig = TapgridConfig.Default

    /** 是否完成过至少一次有效命中。 */
    private var hitOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: TapgridEvent): TapgridSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TapgridEvent.Hit -> onHit(event.x, event.y, event.width, event.height, event.nowMs)
            is TapgridEvent.Configure -> onConfigure(event.edgeInsetPx)
            TapgridEvent.Reset -> onReset()
        }
    }

    /** 点击裁决：先校尺寸与边界，再分列分行。 */
    fun hit(x: Int, y: Int, width: Int, height: Int, nowMs: Long): TapgridSnapshot {
        if (nowMs < 0L) {
            return markInvalid("negative-hit-time", "hit time is negative")
        }
        if (width <= 0 || height <= 0) {
            return markInvalid("non-positive-size", "view size is non-positive")
        }
        if (x < 0 || x >= width || y < 0 || y >= height) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = TapgridMark.MISS
            lastHint = "out-of-bounds"
            refreshStage()
            return state
        }
        val col = resolveCol(x, width)
        val row = resolveRow(y, height)
        val zone = composeZone(col.first, row.first)
        val action = resolveAction(col.first, row.first)
        val edgeBand = col.second || row.second
        state = TapgridSnapshot(
            zone = zone,
            action = action,
            col = col.first,
            row = row.first,
            inside = true,
        )
        when {
            edgeBand -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = TapgridMark.EDGE
                lastHint = "edge-inset-band"
            }
            else -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = TapgridMark.PLAIN
                lastHint = ""
            }
        }
        hitOnce = true
        refreshStage()
        return state
    }

    /** 调整边缘容差；负值落非法态，不覆盖既有容差。 */
    fun configure(edgeInsetPx: Int): TapgridSnapshot {
        if (edgeInsetPx < 0) {
            return markInvalid("negative-inset", "edge inset is negative")
        }
        config = TapgridConfig(edgeInsetPx)
        lastMark = TapgridMark.PLAIN
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onHit(x: Int, y: Int, width: Int, height: Int, nowMs: Long): TapgridSnapshot =
        hit(x, y, width, height, nowMs)

    private fun onConfigure(edgeInsetPx: Int): TapgridSnapshot = configure(edgeInsetPx)

    /** 列裁决：容差带优先，其余按三等分。返回 (列, 是否来自容差带)。 */
    private fun resolveCol(x: Int, width: Int): Pair<TapgridCol, Boolean> {
        val inset = config.edgeInsetPx
        if (inset > 0) {
            if (x < inset) return TapgridCol.LEFT to true
            if (x >= width - inset) return TapgridCol.RIGHT to true
        }
        val third = width / 3
        val col = when {
            x < third -> TapgridCol.LEFT
            x < third * 2 -> TapgridCol.CENTER
            else -> TapgridCol.RIGHT
        }
        return col to false
    }

    /** 行裁决：容差带优先，其余按三等分。返回 (行, 是否来自容差带)。 */
    private fun resolveRow(y: Int, height: Int): Pair<TapgridRow, Boolean> {
        val inset = config.edgeInsetPx
        if (inset > 0) {
            if (y < inset) return TapgridRow.TOP to true
            if (y >= height - inset) return TapgridRow.BOTTOM to true
        }
        val third = height / 3
        val row = when {
            y < third -> TapgridRow.TOP
            y < third * 2 -> TapgridRow.MIDDLE
            else -> TapgridRow.BOTTOM
        }
        return row to false
    }

    /** 列行合成九位枚举。 */
    private fun composeZone(col: TapgridCol, row: TapgridRow): TapgridZone = when (col) {
        TapgridCol.LEFT -> when (row) {
            TapgridRow.TOP -> TapgridZone.LEFT_TOP
            TapgridRow.MIDDLE -> TapgridZone.LEFT_MIDDLE
            TapgridRow.BOTTOM -> TapgridZone.LEFT_BOTTOM
        }
        TapgridCol.CENTER -> when (row) {
            TapgridRow.TOP -> TapgridZone.CENTER_TOP
            TapgridRow.MIDDLE -> TapgridZone.CENTER_MIDDLE
            TapgridRow.BOTTOM -> TapgridZone.CENTER_BOTTOM
        }
        TapgridCol.RIGHT -> when (row) {
            TapgridRow.TOP -> TapgridZone.RIGHT_TOP
            TapgridRow.MIDDLE -> TapgridZone.RIGHT_MIDDLE
            TapgridRow.BOTTOM -> TapgridZone.RIGHT_BOTTOM
        }
    }

    /** 动作裁决：左右列翻页，中栏按行分书签 / 菜单 / 进度。 */
    private fun resolveAction(col: TapgridCol, row: TapgridRow): TapgridAction = when (col) {
        TapgridCol.LEFT -> TapgridAction.PREV_PAGE
        TapgridCol.RIGHT -> TapgridAction.NEXT_PAGE
        TapgridCol.CENTER -> when (row) {
            TapgridRow.TOP -> TapgridAction.ADD_BOOKMARK
            TapgridRow.MIDDLE -> TapgridAction.OPEN_MENU
            TapgridRow.BOTTOM -> TapgridAction.SHOW_PROGRESS
        }
    }

    private fun markInvalid(hint: String, cause: String): TapgridSnapshot {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = TapgridMark.INVALID
        lastHint = hint
        stage = TapgridStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): TapgridSnapshot {
        state = TapgridSnapshot(
            zone = TapgridZone.LEFT_TOP,
            action = TapgridAction.PREV_PAGE,
            col = TapgridCol.LEFT,
            row = TapgridRow.TOP,
            inside = false,
        )
        config = TapgridConfig.Default
        hitOnce = false
        // 累计 finishedCount 不清零：Reset 只复位快照与状态，完成数留存。
        stage = TapgridStage.Empty
        reason = ""
        lastMark = TapgridMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == TapgridStage.Failed) return
        stage = when {
            stats.rejectedCount > 0 -> TapgridStage.Degraded
            !hitOnce -> TapgridStage.Empty
            else -> TapgridStage.Ready
        }
    }
}
