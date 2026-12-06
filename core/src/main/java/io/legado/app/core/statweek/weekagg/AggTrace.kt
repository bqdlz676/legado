package io.legado.app.core.statweek.weekagg

/**
 * 聚合过程中被剔除 / 钳制样本的留痕载体。
 *
 * 为什么负值也要留痕：负值不进分母、不进峰值，但原始上报值必须原样留存；
 * 否则对账时「这一天为什么没算进周报」无从回查。
 */
data class AggTrace(
    /** 被处理样本的日键；全局钳制（预期天数）留痕时日键为空串。 */
    val dayKey: String,
    /** 上报的原始值（毫秒），原样留存不截断。 */
    val reportedMs: Long,
    /** 判定分支一句话说明，取值见 [WeekAggregator] 的 REASON_* 常量。 */
    val reason: String,
)
