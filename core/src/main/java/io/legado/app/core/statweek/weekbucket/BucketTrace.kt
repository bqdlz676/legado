package io.legado.app.core.statweek.weekbucket

/**
 * 归周过程中被钳制 / 剔除记录的留痕载体。
 *
 * 为什么负时长、越界偏移也要留痕：钳 0 或收进合法区间后不进累计，但原始上报值必须原样
 * 留存；否则对账时「这一段为什么没算进去」无从回查。
 */
data class BucketTrace(
    /** 被处理记录的来源标识；全局钳制（偏移 / 周起始）留痕时为空串。 */
    val sourceId: String,
    /** 上报的原始值（毫秒或秒），原样留存不截断。 */
    val reportedMs: Long,
    /** 钳制后计入归集的值；负时长恒为 0。 */
    val clampedMs: Long,
    /** 判定分支一句话说明，取值见 [WeekBucketer] 的 REASON_* 常量。 */
    val reason: String,
)
