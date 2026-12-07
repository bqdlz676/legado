package io.legado.app.core.dictgroup.query

/**
 * 跨组检索候选：某分组下的一条语料快照，纯 JVM 不可变值。
 *
 * @param originalIndex 原始序列下标；空白留痕凭它回源
 * @param word 词面；null / 纯空白在检索时剔入留痕、不占位
 * @param groupKey 所属分组键；命中后随回传结果标记命中组
 * @param sourceId 来源字典标识；跨组合并时首见顺序去重
 * @param sourceRank 来源优先级码；组间合并排序的确定性兜底键
 * @param text 释义原文；检索层不加工，随命中条目按来源次序回传
 */
data class QueryCandidate(
    val originalIndex: Int,
    val word: String?,
    val groupKey: String,
    val sourceId: String,
    val sourceRank: Int,
    val text: String,
)

/**
 * 一次跨组检索请求；时刻由上游入参带入，本包不读系统钟、不生成时刻。
 *
 * @param originalIndex 原始请求下标；空白留痕凭它回源
 * @param rawWord 查询词面；null / 纯空白按空白请求落空态
 * @param queriedAt 请求时刻毫秒戳；仅随回执留痕，同输入两次调用结论一致的前提之一
 */
data class GroupQuery(
    val originalIndex: Int,
    val rawWord: String?,
    val queriedAt: Long,
)
