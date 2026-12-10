package io.legado.app.core.shelf

import kotlin.math.abs
import kotlin.math.floor

/**
 * 书架卡片拖拽插入位换算器（纯函数，归功能侧 core）。
 *
 * 〔职责〕把一次拖拽落点坐标换算成网格中的目标插入槽位：由坐标归算行列、越界夹取到首 / 末槽、
 * 负坐标夹到第 0 槽；与源槽相同（或落在同槽容差内）返回同槽态；回报跨行 / 跨页标记；几何非法、
 * 坐标非有限、条目为空或超上限显式拒收。
 *
 * 〔与相邻件分工〕[ShelfOrderPolicy] 管按时间 / 书名等键的策略排序，[ShelfBadgePlanner] 管
 * 徽标规则，[ShelfReorderMachine] 管换算出槽位之后的序列重排裁决；本件不产出新序列，也不判定
 * 排序优先级。
 *
 * 〔不可变承诺〕输入 List / 几何快照不被改写；同一输入两次换算逐位一致；结果只依赖输入列表的
 * 显式次序，不依赖 Map / Set 的 hash 迭代序；无 IO、无 clock、无随机、无可变全局。
 */
object DragInsertResolver {

    /**
     * 换算主入口：网格几何 + 当前书目 + 拖拽事件 → 插入位结果（纯函数，不改写入参）。
     *
     * @param geometry 当前网格几何；列数 / 行高 / 页高非正由本入口拒收
     * @param items 当前书目条目快照，次序即展示次序；空列表或超上限拒收
     * @param event 拖拽落点事件；坐标非有限、源条目空白或不在书目内拒收
     */
    fun resolve(
        geometry: DragGridGeometry,
        items: List<DragInsertItem>,
        event: DragInsertEvent.DragAt,
    ): DragInsertState {
        if (geometry.columns <= 0) {
            return reject(
                DragInsertRejectReason.COLUMNS_NON_POSITIVE,
                "列数=${geometry.columns} 非正，网格无法分列，拒绝换算",
            )
        }
        if (geometry.rowHeight <= 0) {
            return reject(
                DragInsertRejectReason.ROW_HEIGHT_NON_POSITIVE,
                "行高=${geometry.rowHeight} 非正，纵向单元格无法成立，拒绝换算",
            )
        }
        if (geometry.pageHeight <= 0) {
            return reject(
                DragInsertRejectReason.ROW_HEIGHT_NON_POSITIVE,
                "页高=${geometry.pageHeight} 非正，无法判定跨页，拒绝换算",
            )
        }
        if (!event.x.isFinite() || !event.y.isFinite()) {
            return reject(
                DragInsertRejectReason.COORDINATE_NON_FINITE,
                "拖动坐标非有限：x=${event.x}，y=${event.y}，拒绝换算",
            )
        }

        val source = event.source
        if (source.id.isBlank() || items.isEmpty()) {
            return reject(
                DragInsertRejectReason.ITEM_EMPTY,
                "条目为空：书目 ${items.size} 条，源标识「${source.id}」",
            )
        }
        if (items.size > DragInsertThreshold.MAX_ITEMS) {
            return reject(
                DragInsertRejectReason.ITEM_OVER_LIMIT,
                "书目 ${items.size} 条超过单网格上限 ${DragInsertThreshold.MAX_ITEMS}，拒绝换算",
            )
        }

        val sourceIndex = items.indexOfFirst { it.id == source.id }
        if (sourceIndex < 0) {
            return reject(
                DragInsertRejectReason.ITEM_EMPTY,
                "源条目「${source.id}」不在当前书目内，拒绝换算",
            )
        }

        val cellHeight = geometry.rowHeight + geometry.spacing
        val cellPitch = geometry.rowHeight *
            (DragInsertThreshold.CARD_WIDTH_RATIO / DragInsertThreshold.CARD_HEIGHT_RATIO) +
            geometry.spacing
        val lastRow = (items.size - 1) / geometry.columns

        val rawRow = floor((event.y - geometry.pageOffset) / cellHeight).toInt()
        val rawColumn = floor(event.x / cellPitch).toInt()
        val targetRow = rawRow.coerceIn(0, lastRow)
        val targetColumn = rawColumn.coerceIn(0, geometry.columns - 1)
        val targetSlot = (targetRow * geometry.columns + targetColumn)
            .coerceIn(0, items.size - 1)
        val sourceSlot = source.row * geometry.columns + source.column

        val rowDiff = abs(targetRow - source.row)
        val columnDiff = abs(targetColumn - source.column)
        val sameSlot = targetSlot == sourceSlot ||
            (rowDiff <= DragInsertThreshold.SAME_SLOT_CELL_TOLERANCE &&
                columnDiff <= DragInsertThreshold.SAME_SLOT_CELL_TOLERANCE)
        val crossRow = targetRow != source.row

        val sourcePage = floor((source.row * cellHeight + geometry.pageOffset) / geometry.pageHeight).toInt()
        val targetPage = floor((targetRow * cellHeight + geometry.pageOffset) / geometry.pageHeight).toInt()
        val crossPage = targetPage != sourcePage

        return DragInsertState.Located(
            targetSlot = targetSlot,
            sourceSlot = sourceSlot,
            sameSlot = sameSlot,
            crossRow = crossRow,
            crossPage = crossPage,
            targetRow = targetRow,
            targetColumn = targetColumn,
        )
    }

    /** 组装显式拒绝态；细节纯文本，不带平台异常类型。 */
    private fun reject(
        reason: DragInsertRejectReason,
        detail: String,
    ): DragInsertState.Rejected = DragInsertState.Rejected(reason, detail)
}
