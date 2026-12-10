package io.legado.app.core.a2.sandtable2

import kotlin.math.ceil

/**
 * 一条高度样本：落在某格的一份堆积高度。
 *
 * @param col 格列序号
 * @param row 格行序号
 * @param height 该份堆积高度（推演单位）
 */
data class ReliefSample(
    val col: Int,
    val row: Int,
    val height: Double,
)

/**
 * 单格沙层堆积结果。
 *
 * @param col 格列序号
 * @param row 格行序号
 * @param height 该格累计高度（同格样本累加）
 * @param layerCount 阶梯沙层数：按层厚向上取整，高度为 0 时取 0 层
 * @param stacked 同格收到多于一份样本叠压
 * @param overlap 叠压份数（同格样本数）
 */
data class ReliefCell(
    val col: Int,
    val row: Int,
    val height: Double,
    val layerCount: Int,
    val stacked: Boolean,
    val overlap: Int,
)

/**
 * 起伏堆积结果快照。
 *
 * @param cells 落格后的沙层单元，按入列次序保留
 * @param layerThickness 实际采用层厚；≤0 判 invalid 取默认 1
 * @param invalid 层厚非法（≤0）被兜底
 */
data class ReliefResult(
    val cells: List<ReliefCell>,
    val layerThickness: Double,
    val invalid: Boolean,
)

/**
 * 沙盘起伏堆积器：把高度样本按格归集，同格叠加成阶梯沙层。
 *
 * 为什么同格样本累加而不是取最大：地形堆积是层层堆高的，叠压本身要被记录成
 * stacked / overlap，供上层判断该格是否需要分层渲染；只取最大会丢掉叠压信息。
 */
object ReliefBuilder {

    /** 层厚兜底默认值；外露常量避免各层各写魔数。 */
    const val DEFAULT_LAYER_THICKNESS: Double = 1.0

    /**
     * 堆积 [samples]：同格高度累加、份数记 overlap；层厚 [thickness] ≤0 兜底取 1。
     *
     * 空样本表返回空单元表，不造空壳格；层厚非法只兜底厚度，不剔除样本。
     */
    fun stack(samples: List<ReliefSample>, thickness: Double): ReliefResult {
        val invalid = thickness <= 0.0
        val applied = if (invalid) DEFAULT_LAYER_THICKNESS else thickness

        val aggregated = LinkedHashMap<Pair<Int, Int>, MutableList<Double>>()
        for (sample in samples) {
            val key = sample.col to sample.row
            val bucket = aggregated.getOrPut(key) { mutableListOf() }
            bucket.add(sample.height)
        }

        val cells = aggregated.map { (key, heights) ->
            val total = heights.sum()
            val layers = if (total <= 0.0) 0 else ceil(total / applied).toInt()
            ReliefCell(
                col = key.first,
                row = key.second,
                height = total,
                layerCount = layers,
                stacked = heights.size > 1,
                overlap = heights.size,
            )
        }

        return ReliefResult(cells = cells, layerThickness = applied, invalid = invalid)
    }
}
