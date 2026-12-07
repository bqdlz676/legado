package io.legado.app.core.covershelf.gridfit

/**
 * 书架网格输入快照（不可变纯数据；core 侧不持有 View 尺寸对象，接线层负责 dp / px 换算）。
 *
 * @param shelfWidth 书架可用宽（格 / px 同口径）；≤0 属非法输入，交求解器数据不足分支。
 * @param gutter 相邻列槽距（与 [shelfWidth] 同口径）；< [GridFitConstants.MIN_GUTTER] 属非法输入。
 * @param itemCount 待排封面数；≤0 属非法输入，空架不产排布结果。
 * @param minColumns 本次允许的列数下限；< [GridFitConstants.MIN_COLUMNS] 按常量下限收口前先过闸。
 * @param maxColumns 本次允许的列数上限；< [minColumns] 属非法输入。
 */
data class GridFitShelf(
    val shelfWidth: Int,
    val gutter: Int,
    val itemCount: Int,
    val minColumns: Int,
    val maxColumns: Int,
)
