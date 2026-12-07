package io.legado.app.core.host.heatcell

/**
 * 一组热力格的汇总统计（纯整数：均值整除，空集各项归零，不用 null）。
 */
data class HeatCellStats(
    val total: Int,
    val readyCount: Int,
    val degradedCount: Int,
    val emptyCount: Int,
    val failedCount: Int,
    val blankCount: Int,
    val level0: Int,
    val level1: Int,
    val level2: Int,
    val level3: Int,
    val level4: Int,
    val totalWords: Int,
    val maxWords: Int,
    val avgWords: Int,
) {

    companion object {

        /** 档位编号 0..4；越界档位归入档 0，保证分桶下标不越界。 */
        fun levelBucket(model: HeatCellModel): Int = when (model.level) {
            1 -> 1
            2 -> 2
            3 -> 3
            4 -> 4
            else -> 0
        }

        /** 对 [HeatCellModel] 列表做档位与状态分桶汇总。 */
        fun summarize(cells: List<HeatCellModel>): HeatCellStats {
            var ready = 0
            var degraded = 0
            var empty = 0
            var failed = 0
            var blank = 0
            var l0 = 0
            var l1 = 0
            var l2 = 0
            var l3 = 0
            var l4 = 0
            var totalWords = 0
            var maxWords = 0
            for (cell in cells) {
                when (cell.state) {
                    HeatCellState.Ready -> ready++
                    HeatCellState.Degraded -> degraded++
                    HeatCellState.Empty -> empty++
                    HeatCellState.Failed -> failed++
                }
                if (cell.isBlank) blank++
                when (levelBucket(cell)) {
                    1 -> l1++
                    2 -> l2++
                    3 -> l3++
                    4 -> l4++
                    else -> l0++
                }
                totalWords += cell.words
                if (cell.words > maxWords) maxWords = cell.words
            }
            val avg = if (cells.isEmpty()) 0 else totalWords / cells.size
            return HeatCellStats(
                total = cells.size,
                readyCount = ready,
                degradedCount = degraded,
                emptyCount = empty,
                failedCount = failed,
                blankCount = blank,
                level0 = l0,
                level1 = l1,
                level2 = l2,
                level3 = l3,
                level4 = l4,
                totalWords = totalWords,
                maxWords = maxWords,
                avgWords = avg,
            )
        }
    }
}
