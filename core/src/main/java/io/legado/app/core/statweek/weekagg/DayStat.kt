package io.legado.app.core.statweek.weekagg

/**
 * 某一自然日的统计样本（周聚合输入）。
 *
 * 为什么按日成样本：周报的日均 / 中位 / 峰值都要先落到「一天一个值」；同日多条上报应在
 * 上一层先归并，本层只消费日级结果，避免重复计数。
 *
 * @param dayKey 自然日键 `yyyy-MM-dd`（本地墙钟，由上一层换算）；仅作回源标识，本层不再换算
 * @param valueMs 当日统计量（毫秒）；允许 0（真实读了零时长的一天）；负值先剔除并留痕
 */
data class DayStat(
    val dayKey: String,
    val valueMs: Long,
)
