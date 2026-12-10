package io.legado.app.core.a2.sandtable2

/**
 * 沙盘上的一格坐标（格列、格行）。
 *
 * @param col 列序号，0 起；越界时已被钳到 [0, cols-1]
 * @param row 行序号，0 起；越界时已被钳到 [0, rows-1]
 * @param clamped 原始坐标超出沙盘边界，已钳回界内
 */
data class GridCell(
    val col: Int,
    val row: Int,
    val clamped: Boolean,
)

/**
 * 方格与比例尺口径快照。
 *
 * 为什么非法入参不丢弃而兜底出一个可绘口径：上层仍能拿到一个可落格的数继续推演，
 * 越界事实由 invalid 与分档标记外露，交对账层决定是否告警。
 *
 * @param cell 格距（相邻两格中心间距，推演单位）；格距 ≤0 判 invalid 取默认 10
 * @param scaleDenominator 比例尺分母（图上一格对应实地倍数）；≤0 判 invalid 取默认 1
 * @param invalid 格距或比例分母任一非法被兜底
 * @param cellInvalid 格距非法（≤0）被兜底
 * @param scaleInvalid 比例分母非法（≤0）被兜底
 */
data class GridSpec(
    val cell: Double,
    val scaleDenominator: Int,
    val invalid: Boolean,
    val cellInvalid: Boolean,
    val scaleInvalid: Boolean,
)

/**
 * 方格与比例尺换算器：校验格距 / 比例分母，把平面坐标落回沙盘格点并处理越界。
 *
 * 为什么边界只钳不拒：沙盘绘制与统计需要每个落点都有格点归属，越界点钳到边缘格，
 * 同时把 clamped 标记外露；真正的录入错误由 invalid 口径标记，两条线互不混淆。
 */
object GridMapper {

    /** 格距兜底默认值；外露常量避免各层各写魔数。 */
    const val DEFAULT_CELL: Double = 10.0

    /** 比例分母兜底默认值。 */
    const val DEFAULT_SCALE: Int = 1

    /**
     * 合成方格口径：格距 ≤0 取 [DEFAULT_CELL]，比例分母 ≤0 取 [DEFAULT_SCALE]。
     */
    fun spec(cell: Double, scaleDenominator: Int): GridSpec {
        val cellInvalid = cell <= 0.0
        val scaleInvalid = scaleDenominator <= 0
        return GridSpec(
            cell = if (cellInvalid) DEFAULT_CELL else cell,
            scaleDenominator = if (scaleInvalid) DEFAULT_SCALE else scaleDenominator,
            invalid = cellInvalid || scaleInvalid,
            cellInvalid = cellInvalid,
            scaleInvalid = scaleInvalid,
        )
    }

    /**
     * 把原始行列坐标 [x]、[y] 落进 [cols]×[rows] 的沙盘；越界钳到边缘并标 clamped。
     *
     * 沙盘边界自身 ≤0 时视为空盘：落点归 (0,0) 并标 clamped，不产生负坐标。
     */
    fun toCell(x: Int, y: Int, cols: Int, rows: Int): GridCell {
        if (cols <= 0 || rows <= 0) return GridCell(0, 0, clamped = true)
        val col = x.coerceIn(0, cols - 1)
        val row = y.coerceIn(0, rows - 1)
        return GridCell(col = col, row = row, clamped = col != x || row != y)
    }
}
