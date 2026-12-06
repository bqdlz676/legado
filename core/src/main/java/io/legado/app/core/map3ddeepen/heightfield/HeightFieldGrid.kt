package io.legado.app.core.map3ddeepen.heightfield

/**
 * 规则高程网格快照（纯 JVM 不可变，只吃 Double 二维表，不持渲染 / IO 类型）。
 *
 * 为什么行宽取小者：不规则行宽若按补零扩列，缺格会被伪装成 0 高程洼地，双线性插值
 * 沿缺格列拉出假坡；取最小行宽裁剪，多出的格进 [buildTraces] 留痕，由数据层回查补齐，
 * 本层不猜缺格该填多高。
 *
 * @param knots 规整后的高程表 `knots[row][col]`；非有限网格点已在建场时置换为 0.0。
 * @param buildTraces 建场期留痕：行宽裁剪、非有限网格点置换、退化原因。
 */
data class HeightFieldGrid(
    val knots: List<List<Double>>,
    val buildTraces: List<HeightFieldTrace>,
) {

    /** 网格行数（北→南）。 */
    val rows: Int get() = knots.size

    /** 网格列数（西→东）；行宽不齐时等于最小行宽。 */
    val cols: Int get() = knots.firstOrNull()?.size ?: 0

    /** 是否退化：空表 / 行数<2 / 列数<2 都构不成双线性四边形，采样回落 0.0。 */
    val isDegenerate: Boolean get() = rows < 2 || cols < 2

    companion object {

        /**
         * 建场：行宽取小者裁剪 → 非有限网格点置换 0.0 → 留痕。原表不被修改。
         *
         * @param raw 原始高程表；允许行宽不齐、允许内含 NaN / 无穷，两类都在建场期收口。
         */
        fun create(raw: List<List<Double>>): HeightFieldGrid {
            if (raw.isEmpty()) {
                return HeightFieldGrid(
                    knots = emptyList(),
                    buildTraces = listOf(HeightFieldTrace.DegenerateGrid("empty grid")),
                )
            }

            val minCols = raw.minOfOrNull { it.size } ?: 0
            if (minCols < 2) {
                // 列数不足 2 时同样退化；已裁剪的留痕仍保留，便于回查是哪一行拖窄了网格。
                val traces = mutableListOf<HeightFieldTrace>()
                raw.forEachIndexed { rowIndex, row ->
                    if (row.size > minCols) {
                        traces.add(HeightFieldTrace.RaggedRowTrimmed(rowIndex, minCols, row.size - minCols))
                    }
                }
                traces.add(HeightFieldTrace.DegenerateGrid("cols=$minCols < 2"))
                val knots = raw.map { row -> row.take(minCols) }
                return HeightFieldGrid(knots, traces.toList())
            }

            val knots = mutableListOf<List<Double>>()
            val traces = mutableListOf<HeightFieldTrace>()

            raw.forEachIndexed { rowIndex, row ->
                if (row.size > minCols) {
                    traces.add(HeightFieldTrace.RaggedRowTrimmed(rowIndex, minCols, row.size - minCols))
                }
                val kept = ArrayList<Double>(minCols)
                for (colIndex in 0 until minCols) {
                    val value = row[colIndex]
                    if (value.isFinite()) {
                        kept.add(value)
                    } else {
                        kept.add(0.0)
                        traces.add(HeightFieldTrace.KnotReplaced(rowIndex, colIndex, value))
                    }
                }
                knots.add(kept)
            }

            return HeightFieldGrid(knots, traces.toList())
        }
    }
}
