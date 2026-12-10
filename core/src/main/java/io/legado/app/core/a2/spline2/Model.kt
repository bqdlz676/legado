package io.legado.app.core.a2.spline2

/**
 * spline2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么平滑取点必须标态：端点幽灵点钳制、单点持平、空 / 退化输入口径不同；
 * 类型化标记防止上层把「端点钳值」当成曲线中段取点。
 */
enum class Mark2 {
    /** 正常取点：样本 ≥2，查询参数落在参数域内。 */
    PLAIN,

    /** 兜底推定态：单点样本持平；重采样仅取一点退化为中点。 */
    ASSUMED,

    /** 越界钳制态：参数超出 [0, n−1]，钳回首尾结点。 */
    CLAMPED,

    /** 非法输入态：空序列、横坐标回退；回执占位 NaN，不进正式口径。 */
    INVALID,
}

/** 二维离散结点。 */
data class SplinePoint2(val x: Double, val y: Double)

/**
 * 单点取点回执。
 *
 * @param point 曲线上点；非法时两坐标为 [Double.NaN]
 * @param mark 三态标记
 */
data class SplineSample2(val point: SplinePoint2, val mark: Mark2)

/**
 * 重采样回执。
 *
 * @param points 重采样后的结点序列；非法为空列表
 * @param count 请求的重采样点数
 * @param mark 整批汇总态
 */
data class Resample2(val points: List<SplinePoint2>, val count: Int, val mark: Mark2)
