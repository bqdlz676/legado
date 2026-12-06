package io.legado.app.core.dict.historyglue.merge

/**
 * 查词历史的一次原始查询记录（本包归并件的输入模型，纯 JVM 不可变值）。
 *
 * 〔分工边界〕本件只承载单次查询的原始字段；空白折叠、同词归并、次数累加都在
 * [HistoryMerger] 内完成，本类不做任何加工，便于上游按原始序列逐条落库后喂入。
 *
 * @param originalIndex 在原始查询序列中的下标；空白剔除 / 重复归并留痕都凭它回源，重排后不许丢
 * @param rawWord 原始词面；`null`、纯半角空白、纯全角空白（U+3000）归并时按空白条目剔除并留痕
 * @param queriedAt 查询时刻毫秒戳；由上游入参带入，本包不读系统钟、不生成时刻，保证同输入两次调用结论一致
 */
data class HistoryQuery(
    val originalIndex: Int,
    val rawWord: String?,
    val queriedAt: Long,
)
