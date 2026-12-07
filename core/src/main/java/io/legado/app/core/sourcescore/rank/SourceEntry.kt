package io.legado.app.core.sourcescore.rank

/**
 * 待排名书源条目：源名 + 加权总分 + 分项快照，纯数据。
 *
 * 为什么分项随条目带入：剔除 / 并列解释要能回源到三项指标；排名层不重算分，只排序与筛选。
 *
 * @param sourceName 书源名；空白校验由 [SourceRanker] 处理
 * @param total 加权总分 0..1
 * @param success 成功率分项快照
 * @param latency 时延分项快照
 * @param completeness 完整度分项快照
 */
data class SourceEntry(
    val sourceName: String,
    val total: Double,
    val success: Double,
    val latency: Double,
    val completeness: Double,
)
