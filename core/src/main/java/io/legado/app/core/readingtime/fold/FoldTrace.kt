package io.legado.app.core.readingtime.fold

/**
 * 归集过程中被钳制记录的留痕载体。
 *
 * 为什么负时长也要留痕：负时长钳 0 后不进累计，但原始上报值必须原样留存；
 * 否则对账时「这一段为什么没算进去」无从回查。
 */
data class FoldTrace(
    /** 被处理记录的来源标识。 */
    val sourceId: String,
    /** 上报的原始时长（毫秒），原样留存不截断。 */
    val reportedMs: Long,
    /** 钳制后计入归集的时长；负时长恒为 0。 */
    val clampedMs: Long,
    /** 判定分支一句话说明，取值见 [DurationFolder] 的 REASON_* 常量。 */
    val reason: String,
)
