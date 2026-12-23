package io.legado.app.core.exportlayout.paging

/**
 * 分页回执：页序列 + 留痕 + 回收 / 填充画像；不可变。
 *
 * @property pages 落版页序列。
 * @property traces 本轮回收、填充等结论留痕。
 * @property widowRecovered 累计回收的孤行数。
 * @property filledLast 末页是否被填充过。
 * @property invalid 入参是否非法。
 * @property recordedAtMs 调用方带入时间戳（毫秒）。
 */
data class PagingPlan(
    val pages: List<ExportPage>,
    val traces: List<PagingTrace>,
    val widowRecovered: Int,
    val filledLast: Boolean,
    val invalid: Boolean,
    val recordedAtMs: Long,
) {
    /** 总行数；守恒对照用。 */
    val totalLines: Int get() = pages.sumOf { it.lines.size }
}
