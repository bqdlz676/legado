package io.legado.app.core.a2.interp2

/**
 * interp2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么插值必须标态：落在样本区间内、端点钳回、单点兜底、非法输入四类回执
 * 口径不同；类型化标记防止上层把「端点钳值」或「单点持平」当成有证据的插值。
 */
enum class Mark2 {
    /** 正常插值 / 正常拟合：样本充足且查询点落在区间内。 */
    PLAIN,

    /** 兜底推定态：单点样本按持平常数处理；两点三次退化为线性；拟合线外延推定。 */
    ASSUMED,

    /** 越界钳制态：查询点超出样本区间，取值钳回最近端点。 */
    CLAMPED,

    /** 非法输入态：空序列、长度不齐、横坐标非严格递增；回执占位 NaN，不进正式口径。 */
    INVALID,
}

/**
 * 单点插值 / 拟合求值回执。
 *
 * @param value 插值或拟合值；非法时为 [Double.NaN]
 * @param mark 三态标记
 */
data class InterpSample2(val value: Double, val mark: Mark2)

/**
 * 多点插值回执。
 *
 * @param values 各目标点取值，顺序与 targets 对齐；非法为空列表
 * @param marks 各目标点三态标记
 * @param mark 整批汇总态：任一点非法取 INVALID，否则任一点钳制取 CLAMPED，全 PLAIN。
 */
data class InterpSeries2(val values: List<Double>, val marks: List<Mark2>, val mark: Mark2)

/**
 * 一元一次最小二乘拟合回执。
 *
 * @param slope 拟合斜率；样本不足为 0
 * @param intercept 拟合截距（x=0 处）；样本不足为 0
 * @param meanX 样本横坐标均值
 * @param meanY 样本纵坐标均值
 * @param rSquared 拟合优度 0..1；样本全等或单点为 1 占位
 * @param sampleCount 参与拟合的样本条数
 * @param mark 三态标记
 */
data class FitLine2(
    val slope: Double,
    val intercept: Double,
    val meanX: Double,
    val meanY: Double,
    val rSquared: Double,
    val sampleCount: Int,
    val mark: Mark2,
)
