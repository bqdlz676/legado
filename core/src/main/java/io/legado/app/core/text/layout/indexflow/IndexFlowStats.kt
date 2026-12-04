package io.legado.app.core.text.layout.indexflow

/**
 * 索引多栏流一轮的计数快照：规模口径 + 各类留痕次数 + 栏内占用分布。
 *
 * 〔口径〕计数只累加不回写落版裁决；空输入全零，均值不除零、占用钳在 0..1。
 * 本快照只读，供上层核对「输入多少条、落版多少条、归了几栏、各留痕几次」。
 *
 * @property entryCount 入参条目数（含被剔出索引的 invalid）。
 * @property placedCount 实际落版条目数。
 * @property pageCount 本轮覆盖页数。
 * @property columnCount 产出栏数。
 * @property invalidCount 无效条目次数（空词 / 高度非法）。
 * @property noRefCount 有词无页条目次数。
 * @property assumedCount 规格非法回落单栏次数（0 / 1）。
 * @property overflowItemCount 超栏高独占整栏的条目数。
 * @property balancedCount 反算摊齐次数（0 / 1）。
 * @property unevenCount 次数用尽仍不齐次数（0 / 1）。
 * @property singleColumnCount 单栏直排次数（0 / 1）。
 * @property freshPageCount 残余归零新起页次数（0 / 1）。
 * @property clampedCount 残余超满高被钳制次数（0 / 1）。
 * @property pushedCount 整条下移到新栏的条目数。
 * @property averageOccupancy 非空栏平均占用，0..1。
 * @property maxColumnDiffPx 非空栏最大高度差（px）。
 * @property crossPageItemCount 跨页落版条目总数。
 */
data class IndexFlowStats(
    val entryCount: Int,
    val placedCount: Int,
    val pageCount: Int,
    val columnCount: Int,
    val invalidCount: Int,
    val noRefCount: Int,
    val assumedCount: Int,
    val overflowItemCount: Int,
    val balancedCount: Int,
    val unevenCount: Int,
    val singleColumnCount: Int,
    val freshPageCount: Int,
    val clampedCount: Int,
    val pushedCount: Int,
    val averageOccupancy: Float,
    val maxColumnDiffPx: Int,
    val crossPageItemCount: Int,
) {

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无项」。 */
        val Empty: IndexFlowStats = IndexFlowStats(
            entryCount = 0,
            placedCount = 0,
            pageCount = 0,
            columnCount = 0,
            invalidCount = 0,
            noRefCount = 0,
            assumedCount = 0,
            overflowItemCount = 0,
            balancedCount = 0,
            unevenCount = 0,
            singleColumnCount = 0,
            freshPageCount = 0,
            clampedCount = 0,
            pushedCount = 0,
            averageOccupancy = 0f,
            maxColumnDiffPx = 0,
            crossPageItemCount = 0,
        )

        /**
         * 一趟分栏 / 平衡 / 续页结果汇总；不复制栏表，只累加计数器。
         *
         * @param entries 入参条目表。
         * @param slots 本轮落版栏表。
         * @param colHeightPx 本轮采用栏高（px），算占用率用。
         * @param pageCount 本轮覆盖页数。
         * @param assumed 规格非法回落单栏。
         * @param balanced 反算摊齐。
         * @param uneven 次数用尽仍不齐。
         * @param singleColumn 单栏直排。
         * @param freshPage 残余归零新起页。
         * @param clamped 残余超满高被钳制。
         * @param pushedCount 整条下移条目数。
         * @param crossPageItemCount 跨页落版条目总数。
         */
        fun of(
            entries: List<Item>,
            slots: List<ColumnSlot>,
            colHeightPx: Int,
            pageCount: Int,
            assumed: Boolean = false,
            balanced: Boolean = false,
            uneven: Boolean = false,
            singleColumn: Boolean = false,
            freshPage: Boolean = false,
            clamped: Boolean = false,
            pushedCount: Int = 0,
            crossPageItemCount: Int = 0,
        ): IndexFlowStats {
            val nonEmpty = slots.filter { it.items.isNotEmpty() }
            val occupancy = if (nonEmpty.isEmpty() || colHeightPx <= 0) {
                0f
            } else {
                nonEmpty
                    .map { (it.usedPx.toFloat() / colHeightPx).coerceIn(0f, 1f) }
                    .average()
                    .toFloat()
            }
            val diff = if (nonEmpty.size <= 1) {
                0
            } else {
                nonEmpty.maxOf { it.usedPx } - nonEmpty.minOf { it.usedPx }
            }
            return IndexFlowStats(
                entryCount = entries.size,
                placedCount = slots.sumOf { it.items.size },
                pageCount = pageCount,
                columnCount = slots.size,
                invalidCount = entries.count { it.invalid },
                noRefCount = entries.count { it.noRef },
                assumedCount = if (assumed) 1 else 0,
                overflowItemCount = slots.count { it.overflow },
                balancedCount = if (balanced) 1 else 0,
                unevenCount = if (uneven) 1 else 0,
                singleColumnCount = if (singleColumn) 1 else 0,
                freshPageCount = if (freshPage) 1 else 0,
                clampedCount = if (clamped) 1 else 0,
                pushedCount = pushedCount,
                averageOccupancy = occupancy,
                maxColumnDiffPx = diff,
                crossPageItemCount = crossPageItemCount,
            )
        }
    }
}
