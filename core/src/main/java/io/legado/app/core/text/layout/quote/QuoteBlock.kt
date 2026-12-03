package io.legado.app.core.text.layout.quote

/** 嵌套层数合法区间：最深只排到第三层引文；更深的嵌套在入口钳制并标 [QuoteBlock.clamped]。 */
const val QUOTE_DEPTH_MIN = 1

/** 嵌套层数上限：第四层及以上缩进与引号交替已无版式收益，钳到第三层。 */
const val QUOTE_DEPTH_MAX = 3

/**
 * 成段引文块。纯数据模型，不绑排版结果；折行、落位、分页归后续排版件。
 *
 * @property lead 引出语（如「诗云」「传曰」「孔子云」）；与引文同行时为其前缀，无引出语为 null。
 * @property bodyLines 引文正文行，序与原文一致；未做折行。
 * @property rawDepth 原始嵌套层数；构造期钳制到 [QUOTE_DEPTH_MIN]..[QUOTE_DEPTH_MAX] 后落到 [depth]。
 * @property source 出处（如《左传·僖公三十年》）；底本未标注为 null。
 */
data class QuoteBlock(
    val lead: String?,
    val bodyLines: List<String>,
    private val rawDepth: Int = QUOTE_DEPTH_MIN,
    val source: String? = null,
) {
    /** 归一后的嵌套层数，恒在 1..3。 */
    val depth: Int = rawDepth.coerceIn(QUOTE_DEPTH_MIN, QUOTE_DEPTH_MAX)

    /** 原始层数越界、被钳制到区间内的标记；供统计对账，不影响正文内容。 */
    val clamped: Boolean = rawDepth !in QUOTE_DEPTH_MIN..QUOTE_DEPTH_MAX

    /** 正文行数；不含引出语与出处。 */
    val bodyLineCount: Int get() = bodyLines.size
}
