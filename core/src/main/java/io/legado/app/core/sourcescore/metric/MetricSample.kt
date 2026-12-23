package io.legado.app.core.sourcescore.metric

/**
 * 单条书源探测样本（纯数据，纯 JVM）。
 *
 * 为什么字段可空：某一项探测未跑 / 结果不可信时不能用 0 冒充——0 会被归一成分数最差，
 * 与「缺样本置中性值」口径冲突；故缺项用 null 标注，由 [MetricScorer] 回落中性分。
 *
 * @param success 本次请求是否成功；null = 未采集到成败样本
 * @param latencyMs 本次请求耗时毫秒；null = 未采集到时延；负值视为脏数据，折叠时丢弃
 * @param chaptersTotal 本次目录解析出的章节总数；null = 未采集到目录样本；≤0 视为无样本
 * @param chaptersOk 正文体量可用的章节数；null = 未采集到完整度样本
 * @param nowMs 采样时刻（毫秒时间戳，由调用方入参带入；本件不读系统钟）
 */
data class MetricSample(
    val success: Boolean?,
    val latencyMs: Long?,
    val chaptersTotal: Int?,
    val chaptersOk: Int?,
    val nowMs: Long,
)
