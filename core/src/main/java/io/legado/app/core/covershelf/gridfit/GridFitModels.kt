package io.legado.app.core.covershelf.gridfit

/**
 * 网格拟合 · 结果模型（不可变纯数据）。
 * 为什么结果分两态：算成 / 数据不足互斥，禁 `null` 兜底；绘制与占位封面策略不在本件。
 */

/**
 * 单套列排布结果（不可变）。
 * @param columns 求解命中的列数；恒落在 [minColumns, maxColumns] 可行区间内。
 * @param columnWidths 各列宽（同口径整数）；余数摊平后相邻列宽差恒 ≤1，表长 = [columns]。
 * @param rows 总行数；由 itemCount / columns 向上取整。
 * @param lastRowCount 末行实占封面数；落在 1..columns 闭区间。
 * @param spareSlots 末行缺槽数 = columns - lastRowCount；仅计数，不预留占位封面。
 * @param placeholdersReserved 末行缺槽是否补占位封面；规格口径为 false：缺槽留空，不占位。
 */
data class GridFitLayout(
    val columns: Int,
    val columnWidths: List<Int>,
    val rows: Int,
    val lastRowCount: Int,
    val spareSlots: Int,
    val placeholdersReserved: Boolean,
)

/** 封闭结果：算成 / 数据不足 两态互斥，禁 `null`。 */
sealed class GridFitResult {

    /** 已算成：列数、列宽、行计数齐备。 */
    data class Computed(
        val layout: GridFitLayout,
    ) : GridFitResult()

    /** 数据不足 / 规格非法：架宽非正、槽距越界、格数非正、无可行列数等；上层须先补数据。 */
    data class InvalidInput(
        val reason: String,
    ) : GridFitResult()
}
