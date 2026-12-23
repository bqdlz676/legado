package io.legado.app.core.sourcescore.weigh

/**
 * 权重归一与加权总分计算器（纯 JVM 纯函数）。
 *
 * 〔职责边界〕本件只做权重归一与加权合成；分项归一归 metric 子包，筛选排名归 rank 子包。
 * 三包同概念件按 FQN 隔离，本件不引用 metric / rank 符号。
 *
 * 〔口径〕
 * - 负权重按 0 夹紧；三项夹紧后之和 > 0 时按和归一，权重和为 1。
 * - 全零（含非有限）权重回退均权，三项各 1/3，并置 [WeightScheme.uniformFallback] 留痕；
 *   为什么不抛异常：配置脏数据不能阻断打分主链路，回退等权是可解释的兜底。
 * - 分项先夹紧到 0..1 再加权；非有限分项按 0 处理，总分再夹紧一次，保证出口不越界、不产 NaN。
 */
object WeightCalculator {

    /** 均权单档权重：全零回退时三项各占 1/3；普通 val（const 不接受除法表达式）。 */
    private val UNIFORM_W: Double = 1.0 / 3.0

    /** 归一区间下界。 */
    private const val MIN: Double = 0.0

    /** 归一区间上界。 */
    private const val MAX: Double = 1.0

    /**
     * 归一原始权重向量。
     *
     * @param raw 原始权重；本函数只读不写
     * @return 归一后方案；全非正时回退均权并留痕
     */
    fun schemeOf(raw: WeightVector): WeightScheme {
        val wSuccess = raw.success.coerceAtLeast(MIN)
        val wLatency = raw.latency.coerceAtLeast(MIN)
        val wCompleteness = raw.completeness.coerceAtLeast(MIN)
        val sum = wSuccess + wLatency + wCompleteness
        if (sum <= MIN || !sum.isFinite()) {
            return WeightScheme(
                wSuccess = UNIFORM_W,
                wLatency = UNIFORM_W,
                wCompleteness = UNIFORM_W,
                uniformFallback = true,
                rawSum = MIN,
            )
        }
        return WeightScheme(
            wSuccess = wSuccess / sum,
            wLatency = wLatency / sum,
            wCompleteness = wCompleteness / sum,
            uniformFallback = false,
            rawSum = sum,
        )
    }

    /**
     * 按方案合成加权总分。
     *
     * @param success 成功率分项（0..1 预期；越界 / 非有限由本件夹紧）
     * @param latency 时延分项
     * @param completeness 完整度分项
     * @param scheme 归一权重方案
     * @return 总分与夹紧后的分项快照
     */
    fun combine(
        success: Double,
        latency: Double,
        completeness: Double,
        scheme: WeightScheme,
    ): WeightedScore {
        val s = clamp(success)
        val l = clamp(latency)
        val c = clamp(completeness)
        val total = clamp(scheme.wSuccess * s + scheme.wLatency * l + scheme.wCompleteness * c)
        return WeightedScore(total, s, l, c, scheme)
    }

    /** 夹紧到 [0,1]；非有限值按下界处理。 */
    private fun clamp(value: Double): Double = when {
        !value.isFinite() -> MIN
        value < MIN -> MIN
        value > MAX -> MAX
        else -> value
    }
}
