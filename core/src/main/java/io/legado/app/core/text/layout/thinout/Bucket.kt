package io.legado.app.core.text.layout.thinout

import kotlin.math.floor

/**
 * 单个格网桶：行列下标 + 桶内要素（保持入参先后顺序，便于稳定对账）。
 */
data class BucketCell(
    val col: Int,
    val row: Int,
    val features: List<Feature>,
)

/**
 * 分桶结果：桶列表 + 三类留痕。
 *
 * @property empty 有效要素为 0（空输入，或全部要素坐标非法）。
 * @property invalid 格网几何非法（cellPx ≤0 或 gridW / gridH ≤0），退化为单桶——
 *   宁可挤在一桶也不丢全部要素。
 * @property outOfGridCount 坐标落在网格外、被钳到边缘桶的要素数；钳边不丢弃，
 *   否则边缘要素在地图外看不到。
 */
data class BucketResult(
    val cells: List<BucketCell>,
    val empty: Boolean,
    val invalid: Boolean,
    val outOfGridCount: Int,
)

/**
 * 格网分桶：把平面要素按边长 cellPx 的方格分组，供打分按局部密度倒数让位。
 * 本件只分组与留痕，不淘汰、不排序打分。
 */
object Bucket {

    /**
     * 按格网分桶。
     *
     * 口径：[Feature.invalid] 要素不进任何桶；几何非法时全部有效要素进同一个桶并标
     * [BucketResult.invalid]；坐标越网格边界钳到首 / 末桶并计入 [BucketResult.outOfGridCount]；
     * 桶顺序按 (row, col) 字典序，桶内保持入参序，保证同输入两次分桶逐项一致。
     */
    fun bucket(
        features: List<Feature>,
        cellPx: Double,
        gridW: Double,
        gridH: Double,
    ): BucketResult {
        val valid = features.filterNot { it.invalid }
        if (valid.isEmpty()) {
            return BucketResult(
                cells = emptyList(),
                empty = true,
                invalid = false,
                outOfGridCount = 0,
            )
        }

        val geometryInvalid = cellPx <= 0.0 || gridW <= 0.0 || gridH <= 0.0
        if (geometryInvalid) {
            return BucketResult(
                cells = listOf(BucketCell(col = 0, row = 0, features = valid)),
                empty = false,
                invalid = true,
                outOfGridCount = 0,
            )
        }

        val cols = maxOf(1, floor(gridW / cellPx).toInt())
        val rows = maxOf(1, floor(gridH / cellPx).toInt())
        val buckets = LinkedHashMap<Pair<Int, Int>, MutableList<Feature>>()
        var outOfGrid = 0
        for (feature in valid) {
            val rawCol = floor(feature.x / cellPx).toInt()
            val rawRow = floor(feature.y / cellPx).toInt()
            val col = rawCol.coerceIn(0, cols - 1)
            val row = rawRow.coerceIn(0, rows - 1)
            if (rawCol != col || rawRow != row) outOfGrid += 1
            buckets.getOrPut(col to row) { mutableListOf() }.add(feature)
        }

        val cells = buckets.entries
            .sortedWith(compareBy({ it.key.second }, { it.key.first }))
            .map { BucketCell(it.key.first, it.key.second, it.value.toList()) }
        return BucketResult(
            cells = cells,
            empty = false,
            invalid = false,
            outOfGridCount = outOfGrid,
        )
    }
}
