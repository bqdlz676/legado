package io.legado.app.core.sourcescore.weigh

/**
 * 三项指标的原始权重（未归一），纯数据。
 *
 * 为什么权重可为负由归一器夹紧：上层配置可能误填负数；本件不判非法，
 * 归一阶段按 0 处理并在 [WeightScheme] 留痕，配置脏数据不阻断打分主链路。
 *
 * @param success 成功率原始权重
 * @param latency 时延原始权重
 * @param completeness 完整度原始权重
 */
data class WeightVector(
    val success: Double,
    val latency: Double,
    val completeness: Double,
) {

    companion object {
        /** 均权原始向量：三项等权，作为全零权重回退口径的基准。 */
        val UNIFORM: WeightVector = WeightVector(1.0, 1.0, 1.0)
    }
}
