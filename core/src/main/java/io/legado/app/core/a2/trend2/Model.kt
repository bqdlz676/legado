package io.legado.app.core.a2.trend2

/**
 * trend2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么朴素外推必须标态：单点、空序列、窗口非法三类情形没有可估的斜率；
 * 类型化标记防止上层把「持平兜底线」当成有趋势证据的外推。
 */
enum class Mark2 {
    /** 正常拟合：样本 ≥2，斜率 / 截距 / 置信带可估。 */
    PLAIN,

    /** 样本不足兜底推定态：单点样本按持平直线处理，外推为常数。 */
    ASSUMED,

    /** 越界钳制态：滑动窗口大于序列长度，夹回序列长度取全段均值。 */
    CLAMPED,

    /** 非法输入态：空序列、窗口 ≤0、外推步数 ≤0；回执占位不进正式预测口径。 */
    INVALID,
}

/**
 * 滑动均值回执。
 *
 * @param window 实际采用的窗口长度
 * @param series 滑动均值序列，长度为 n − window + 1；非法为空列表
 * @param mark 三态标记
 */
data class TrendWindow2(
    val window: Int,
    val series: List<Double>,
    val mark: Mark2,
)

/**
 * 朴素最小二乘趋势回执。
 *
 * @param sampleCount 参与拟合的样本条数
 * @param slope 斜率（每步增量）；无样本为 0
 * @param intercept 截距（x=0 处拟合值）；无样本为 0
 * @param mean 样本均值；无样本为 0
 * @param rSquared 拟合优度 0..1；样本全等或无样本为 1 / 占位
 * @param confidenceHalfWidth 均值点处置信带半宽 = 1.96 × 残差标准差；样本不足为 0
 * @param forecast 按拟合线向外推出的序列；不外推为空列表
 * @param mark 三态标记
 */
data class Trend2Result(
    val sampleCount: Int,
    val slope: Double,
    val intercept: Double,
    val mean: Double,
    val rSquared: Double,
    val confidenceHalfWidth: Double,
    val forecast: List<Double>,
    val mark: Mark2,
)
