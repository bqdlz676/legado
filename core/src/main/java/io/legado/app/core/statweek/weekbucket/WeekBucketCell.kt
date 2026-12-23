package io.legado.app.core.statweek.weekbucket

/**
 * 一个 7 日自然周窗口的归集桶（不可变输出单元）。
 *
 * 为什么空桶也保留：周报要画出「连续几周」的完整时间轴，夹在有记录周之间的空白周不能
 * 省略；省略会让前端误判为断档或把相邻周连成一段。[empty] 显式标记无任何份额落入的周。
 *
 * @param weekIndex 周序数（自 1970-01-01 起按周起始对齐的纯序数，不渲染）
 * @param weekLabel 周起始日标签 `yyyy-MM-dd`（本地墙钟），供回源与展示对照
 * @param dayKeys 本周 7 个自然日键，自周起始日起按序排列；空桶也补齐 7 日
 * @param totalMs 落入该周的合法时长之和（毫秒）；空桶恒为 0
 * @param sourceIds 贡献到该周的记录来源标识，去重后按字典序排列以保证输出确定性
 * @param empty true = 本周无任何份额落入；false = 至少一条记录贡献过份额（含零时长）
 */
data class WeekBucketCell(
    val weekIndex: Long,
    val weekLabel: String,
    val dayKeys: List<String>,
    val totalMs: Long,
    val sourceIds: List<String>,
    val empty: Boolean,
)
