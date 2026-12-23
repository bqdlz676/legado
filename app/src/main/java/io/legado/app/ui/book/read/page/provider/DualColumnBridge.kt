package io.legado.app.ui.book.read.page.provider

import io.legado.app.core.text.layout.ruling2.RulingColumn

/**
 * 双页双列拆分桥：列边界取引擎栏位裁决，不按屏宽硬切。
 *
 * 〔口径〕
 * - 版心宽扣列距后两列等分；列左右沿由核心公共入口 [RulingColumn.split] 裁决（含余数并入
 *   末列 / 单列余栏标记），本桥不另造半宽硬切。
 * - 掉线兜底：栏位裁决返回空 / 非法宽 → 回落旧「版心中分」边界，并经 [CoreEngineBridge] 留痕；
 *   列归属判定只认边界 x，不二次量字宽。
 */
object DualColumnBridge {

    /**
     * 列边界绝对 x（版心左沿叠加）。
     *
     * @param contentWidthPx 版心可用宽 px（已扣左右边距）。
     * @param gutterPx 两列之间留白 px。
     * @param leftPadPx 版心左沿绝对偏移 px。
     */
    fun boundaryAbsolute(contentWidthPx: Int, gutterPx: Int, leftPadPx: Int): Int {
        val safeWidth = contentWidthPx.coerceAtLeast(1)
        val columnWidth = ((safeWidth - gutterPx.coerceAtLeast(0)) / 2).coerceAtLeast(1)
        val columns = RulingColumn.split(safeWidth, columnWidth)
        // 横排左列取右沿最小的一栏；栏位裁决按竖排右起返回，顺序不影响边界取值。
        val leftBoundary = columns.minByOrNull { it.rightX }?.rightX
        if (leftBoundary == null || leftBoundary <= 0) {
            CoreEngineBridge.recordPaginate(
                "DualColumnBridge",
                "ruling columns empty: contentWidth=$safeWidth, columnWidth=$columnWidth",
                "HalfWidthSplit",
            )
            return leftPadPx + safeWidth / 2
        }
        return leftPadPx + leftBoundary
    }

    /** 列归属：x 落在左列返回 true；边界右归右列。 */
    fun isLeftColumn(x: Float, boundaryX: Int): Boolean = x < boundaryX
}
