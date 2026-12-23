package io.legado.app.core.dict.entry.lookup

/**
 * 字典语料中的一条原始记录（检索包输入模型，纯 JVM 不可变值）。
 *
 * 〔分工边界〕本件只承载单条语料的原始字段；空白折叠、精确 / 前缀命中、跨字典合并、
 * 近词兜底都在 [DictionaryLookup] 内完成，本类不做任何加工，便于上游按字典逐条落库后喂入。
 *
 * @param dictId 来源字典标识；同词面跨字典合并时按首见顺序保留、去重
 * @param word 词面（字 / 词）；`null` 或纯半角 / 全角空白在检索时剔入留痕、不占位
 * @param text 释义原文；检索层不加工，仅随命中条目按来源次序回传
 * @param sourceRank 来源优先级码：数字小者排前；同词面次序与跨字典排序的确定性兜底键
 */
data class DictRecord(
    val originalIndex: Int,
    val dictId: String,
    val word: String?,
    val text: String,
    val sourceRank: Int,
)

/**
 * 一次检索请求（检索包输入模型，纯 JVM 不可变值）。
 *
 * @param originalIndex 在原始请求序列中的下标；空白剔除 / 近词建议留痕都凭它回源，重排后不许丢
 * @param rawWord 查询词面；`null`、纯半角空白、纯全角空白（U+3000）按空白请求落空态并留痕
 * @param queriedAt 请求时刻毫秒戳；由上游入参带入，本包不读系统钟、不生成时刻，保证同输入两次调用结论一致
 */
data class LookupQuery(
    val originalIndex: Int,
    val rawWord: String?,
    val queriedAt: Long,
)
