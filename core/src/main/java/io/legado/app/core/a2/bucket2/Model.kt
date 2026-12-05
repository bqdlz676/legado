package io.legado.app.core.a2.bucket2

/**
 * bucket2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么用枚举而不是字符串散点：推定 / 钳制 / 非法三类边界必须在编译期被穷尽检查，
 * 上层按态分支时不会漏掉「负基、空样本、越界分位」这类兜底路径。
 */
enum class Mark2 {
    /** 正常分桶 / 分位 / 离群判定，无兜底痕迹。 */
    PLAIN,

    /** 兜底推定态：样本全等退化为单箱，或样本不足不足以判离群，口径为占位而非实测。 */
    ASSUMED,

    /** 越界钳制态：分位概率越界夹回端点，或箱数大于样本数夹回样本量。 */
    CLAMPED,

    /** 非法输入态：空样本、箱数 ≤0、无法归一的退化输入；结果不进正式统计口径。 */
    INVALID,
}

/** 分桶体例：等宽按取值区间切，等频按样本位次切。 */
enum class BinMode2 {
    EQUAL_WIDTH,
    EQUAL_FREQUENCY,
}

/**
 * 单个分箱区间与计数。
 *
 * @param lo 箱下界（含）
 * @param hi 箱上界（含；末箱收纳端点）
 * @param count 落入本箱样本数
 */
data class BucketCell2(
    val lo: Double,
    val hi: Double,
    val count: Long,
)

/**
 * 直方图分箱回执。
 *
 * @param mode 分桶体例
 * @param buckets 各箱计数与区间，次序与 [edges] 对齐
 * @param edges 箱边界线，长度为箱数 +1；空样本时为空
 * @param total 参与分桶的样本条数
 * @param min 样本最小值；空样本为 [Double.NaN]
 * @param max 样本最大值；空样本为 [Double.NaN]
 * @param mark 三态标记
 */
data class Bucket2Result(
    val mode: BinMode2,
    val buckets: List<BucketCell2>,
    val edges: List<Double>,
    val total: Int,
    val min: Double,
    val max: Double,
    val mark: Mark2,
)

/**
 * 单个分位点回执。
 *
 * @param p 原始请求概率（0..1）
 * @param value 线性插值后的分位值；空样本为 [Double.NaN]
 * @param mark 三态标记
 */
data class QuantilePoint2(
    val p: Double,
    val value: Double,
    val mark: Mark2,
)

/**
 * IQR 离群标记回执。
 *
 * @param lowFence 下栅栏 Q1 − k·IQR
 * @param highFence 上栅栏 Q3 + k·IQR
 * @param iqr 四分位距 Q3 − Q1
 * @param indices 越界样本在原始入参序列中的下标（保序）
 * @param mark 三态标记
 */
data class OutlierResult2(
    val lowFence: Double,
    val highFence: Double,
    val iqr: Double,
    val indices: List<Int>,
    val mark: Mark2,
)
