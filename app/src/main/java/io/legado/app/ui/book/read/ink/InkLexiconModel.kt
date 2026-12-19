package io.legado.app.ui.book.read.ink

/**
 * X67 字词典 / 典故 / 引文出处统一结果模型。
 *
 * 阅读页长按气泡与发现页「字典」条目页面共用本模型与 [InkLexiconBridge]，两侧不各造一份
 * 数据结构、不另立词表（对齐任务四：同一套数据与同一套呈现）。
 *
 * 口径纪律（数据可信 = 命）：
 * - 字段缺省如实留空：内核 / 种子表没有的释义、出处、卷次一律 null 或空串，不补造、不猜；
 * - 命中 / 未收录 / 出处可考 / 不可考全部走封闭结果族，不用 null 或近似命中冒充结论。
 */

/**
 * 一条查典命中。
 *
 * @param word     词头 / 条目正名（展示用）
 * @param phonetic 注音；字库 / 典故种子无读音时为 null，不猜拼音
 * @param senses   义项列表，按种子 / 内核首见序；无义项源时为空表
 * @param detail   训释 / 本事全文（多行原文保留）；无载为空串
 * @param source   出处标注（字书版本 / 典籍篇卷 / 资产表名），命中件必须带来源
 * @param kind     呈现变体标签：字 / 词 / 典故 / 典章 / 类书
 * @param book     出典书名（内核锚第一分量）；无锚为 null
 * @param line     出典 1-based 行号；无锚为 null
 * @param quote    出典引文片段；源表无引文列时为 null
 */
internal data class LexiconEntry(
    val word: String,
    val phonetic: String?,
    val senses: List<String>,
    val detail: String,
    val source: String,
    val kind: String,
    val book: String? = null,
    val line: Int? = null,
    val quote: String? = null,
)

/** 查典结果封闭三态：命中 / 未收录 / 桥接故障。未收录携带原因清单，供「去数据馆补齐」入口承接。 */
internal sealed interface LexiconOutcome {

    /** 本地种子 + core/lexicon 索引至少一处命中。 */
    data class Found(val entry: LexiconEntry) : LexiconOutcome

    /** 本地未收录：[token] 为归一化后的查询词；[reasons] 逐条记录已查过的层与未命中原因。 */
    data class NotFound(val token: String, val reasons: List<String>) : LexiconOutcome

    /** 桥接故障：索引 / 种子表访问抛未预期异常；与「确实未收录」区分，留痕待修，不并入未收录。 */
    data class BridgeFault(val token: String, val reason: String) : LexiconOutcome
}

/**
 * 引文出处定位：结构化到书名 / 卷次 / 回章序号 / 章题四枚字段；缺省字段为空串。
 *
 * @param bookTitle     书名（不含书名号）
 * @param volume        卷次原文（如「卷七」）；无则空串
 * @param chapterLabel  回 / 章序号原文（如「第三章」）；无则空串
 * @param chapterTitle  章题；无则空串
 * @param matchedText   库内登记、与所选句段对齐的原文片段
 * @param rawSource     未拆解的原始出处串，留痕供回源核对
 */
internal data class QuoteAttribution(
    val bookTitle: String,
    val volume: String,
    val chapterLabel: String,
    val chapterTitle: String,
    val matchedText: String,
    val rawSource: String,
)

/** 引文判定结果封闭两态：已定位出处 / 不可考。不可考不硬标、不冒名句。 */
internal sealed interface QuoteOutcome {

    /** 库内登记条目可回源到结构化定位。 */
    data class Located(val attribution: QuoteAttribution) : QuoteOutcome

    /** 库内无可比对登记或未命中；[reason] 为留痕说明，页面只呈现「出处不可考」口径。 */
    data class Unattributed(val reason: String) : QuoteOutcome
}
