package io.legado.app.core.a2.seal2

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * 边缘崩口点（单位印面坐标系，x/y 落在单位圆周边界上）。
 *
 * @param x 横向坐标，∈ [-1,1]
 * @param y 纵向坐标，∈ [-1,1]
 */
data class EdgeChip(val x: Double, val y: Double)

/**
 * 印泥磨损结果。
 *
 * @param impressions 累计落印次数；负次数判 invalid 归 0
 * @param wearLevel 磨损度 0..1，按落印次数累积
 * @param worn 磨损度超阈值留痕
 * @param chips 边缘崩口点集；磨损越重崩口越多
 * @param invalid 落印次数为负
 */
data class WearResult(
    val impressions: Int,
    val wearLevel: Double,
    val worn: Boolean,
    val chips: List<EdgeChip>,
    val invalid: Boolean,
)

/**
 * 印泥磨损与崩口估算器：按落印次数累积磨损度，并在印面周边取崩口点集。
 *
 * 崩口点用确定性伪随机序列生成而不接随机源：同一份落印次数必须得到同一份崩口，
 * 便于对账回放与单测断言；真随机分布归上层渲染层另单处理。
 */
object Wear {

    /** 落印满此次数磨损度达 1.0；经验量级，可随印泥配方回调。 */
    const val REF_IMPRESSIONS: Int = 100

    /** 磨损度超此值标 worn。 */
    const val WORN_THRESHOLD: Double = 0.8

    /** 单印面崩口点数上限。 */
    const val MAX_CHIPS: Int = 12

    /**
     * 按累计落印次数 [impressions] 估算磨损。
     *
     * 口径：次数为负判 invalid，次数归 0、磨损度 0、崩口为空；
     * 磨损度 = 次数 / REF_IMPRESSIONS，封顶 1.0；超 0.8 标 worn；
     * 崩口点数随磨损度线性增长，不超 MAX_CHIPS。
     */
    fun wear(impressions: Int): WearResult {
        if (impressions < 0) {
            return WearResult(
                impressions = 0,
                wearLevel = 0.0,
                worn = false,
                chips = emptyList(),
                invalid = true,
            )
        }
        val rawLevel = impressions.toDouble() / REF_IMPRESSIONS
        val wearLevel = if (rawLevel > 1.0) 1.0 else rawLevel
        val worn = wearLevel > WORN_THRESHOLD
        val chipCount = floor(wearLevel * MAX_CHIPS).toInt()
        val chips = (0 until chipCount).map { index -> chipPoint(impressions, index) }
        return WearResult(
            impressions = impressions,
            wearLevel = wearLevel,
            worn = worn,
            chips = chips,
            invalid = false,
        )
    }

    /** 由落印次数与序号取单位圆上一个确定性崩口方位。 */
    private fun chipPoint(impressions: Int, index: Int): EdgeChip {
        val seed = impressions * 0.61803398875 + index * 0.38196601125
        val angle = 2.0 * PI * fract(seed)
        return EdgeChip(x = cos(angle), y = sin(angle))
    }

    /** 取小数部分：不引入随机源，只做确定性散列。 */
    private fun fract(value: Double): Double = value - floor(value)
}
