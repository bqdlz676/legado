package io.legado.app.core.text.layout.palette

import kotlin.math.roundToInt

/**
 * 色相分桶取主色：一页样本色按色相归入固定桶，取成员最多的桶，回该桶通道平均色。
 *
 * 〔分桶口径〕色相 ∈ [0,360) 均分到 [buckets] 个桶；桶内平均色为各通道算术均值。
 * 灰度样本色相不稳，但占比本身也是页面观感的一部分，不做饱和度加权，原样入账。
 * 〔边界口径〕空样本返回 [DominantOutcome.color] = null 并标 [DominantOutcome.empty]；
 * [buckets] <1 钳到默认 [DEFAULT_BUCKETS] 并标 [DominantOutcome.clamped]。
 */
object DominantHue {

    /** 桶数非法时回落的默认档。 */
    const val DEFAULT_BUCKETS: Int = 12

    /**
     * 分桶统计主色。
     *
     * @param colors 样本色序列；空序列走 [DominantOutcome.empty] 口径。
     * @param buckets 色相桶数；<1 钳到 [DEFAULT_BUCKETS] 并标 [DominantOutcome.clamped]。
     */
    fun dominant(colors: List<Argb>, buckets: Int = DEFAULT_BUCKETS): DominantOutcome {
        if (colors.isEmpty()) {
            return DominantOutcome(
                color = null,
                bucket = -1,
                members = 0,
                empty = true,
                clamped = false,
            )
        }

        val clamped = buckets < 1
        val slotCount = if (clamped) DEFAULT_BUCKETS else buckets

        // 累加槽：[0] 成员数，[1] alpha 和，[2] red 和，[3] green 和，[4] blue 和。
        val sums = HashMap<Int, LongArray>()
        for (color in colors) {
            val hue = Argb.hueOf(color)
            val index = ((hue / 360.0) * slotCount).toInt().coerceIn(0, slotCount - 1)
            val acc = sums.getOrPut(index) { LongArray(5) }
            acc[0] += 1
            acc[1] += color.alpha
            acc[2] += color.red
            acc[3] += color.green
            acc[4] += color.blue
        }

        var bestIndex = -1
        var bestCount = 0L
        for ((index, acc) in sums) {
            // 同数先到先得：插入序稳定，不随遍历次序翻转。
            if (acc[0] > bestCount) {
                bestIndex = index
                bestCount = acc[0]
            }
        }

        val acc = sums.getValue(bestIndex)
        val n = acc[0].toDouble()
        val average = Argb.pack(
            (acc[1] / n).roundToInt(),
            (acc[2] / n).roundToInt(),
            (acc[3] / n).roundToInt(),
            (acc[4] / n).roundToInt(),
        )
        return DominantOutcome(
            color = average,
            bucket = bestIndex,
            members = n.toInt(),
            empty = false,
            clamped = clamped,
        )
    }
}

/**
 * 主色提取结果（不可变纯数据）。
 *
 * @property color 权重最大桶的平均色；空样本为 null。
 * @property bucket 命中桶序号；空样本为 -1。
 * @property members 命中桶成员数。
 * @property empty 样本序列是否为空。
 * @property clamped 桶数参数是否越界被钳制。
 */
data class DominantOutcome(
    val color: Argb?,
    val bucket: Int,
    val members: Int,
    val empty: Boolean,
    val clamped: Boolean,
)
