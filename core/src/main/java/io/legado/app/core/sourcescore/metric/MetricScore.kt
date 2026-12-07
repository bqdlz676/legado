package io.legado.app.core.sourcescore.metric

/**
 * 三项归一化得分（0..1），纯数据。
 *
 * @param successRate 成功率归一：成功次数 / 成败样本总数；缺样本取 [NEUTRAL]
 * @param latencyScore 时延归一：平均耗时分档；缺样本取 [NEUTRAL]
 * @param completeness 章节完整度归一：可用章节 / 章节总数；缺样本取 [NEUTRAL]
 * @param neutral 三项中是否有至少一项因缺样本被置为中性值；上层可据此把
 * 「证据不足」与「表现一般」区分开，避免冷启动书源被零样本误判
 */
data class MetricScore(
    val successRate: Double,
    val latencyScore: Double,
    val completeness: Double,
    val neutral: Boolean,
) {

    companion object {
        /** 缺样本中性值：不奖不罚，避免冷启动书源被零样本打成最差。 */
        const val NEUTRAL: Double = 0.5

        /** 归一区间下界。 */
        const val MIN: Double = 0.0

        /** 归一区间上界。 */
        const val MAX: Double = 1.0

        /** 浮点容差：比率与加权和比较时用 1e-9，覆盖 Double 累加误差；测试断言按此容差。 */
        const val EPS: Double = 1e-9
    }
}
