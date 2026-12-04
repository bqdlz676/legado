package io.legado.app.core.text.layout.qa

/**
 * 质检层自用的轻量行模型。
 *
 * 为什么自成一体：质检要被分页、对齐、脚注等多个上游复用；若直接引用上游行模型，
 * 上游一改字段名质检就连坐。故本包只认这组最小字段，上游自行折算成 [QaLine] 喂入。
 * 本件不 import 任何兄弟排版包。
 *
 * @property pageIndex 行所在页码（章内从 0 起）。
 * @property lineIndex 行在页内的序号（从 0 起）。
 * @property text 本行字符内容；空白行给空串。
 * @property isParagraphStart 本行是否一段之首。
 * @property isParagraphEnd 本行是否一段之尾。
 * @property isPageStart 本行是否一页之首。
 * @property isPageEnd 本行是否一页之尾。
 * @property charCount 本行正文字符数（不含缩进空白）。
 * @property widthSum 本行字形宽合计（已含字距拉伸量）。
 * @property trailingGap 行尾剩余空白：版心可用宽 − [widthSum]，非负。
 */
data class QaLine(
    val pageIndex: Int,
    val lineIndex: Int,
    val text: String,
    val isParagraphStart: Boolean,
    val isParagraphEnd: Boolean,
    val isPageStart: Boolean,
    val isPageEnd: Boolean,
    val charCount: Int,
    val widthSum: Float,
    val trailingGap: Float,
) {

    /** 一行只挂一个正文字：孤字候选；空行不计。 */
    val isSingleChar: Boolean get() = charCount == 1 && text.isNotBlank()

    init {
        require(pageIndex >= 0) { "pageIndex 不可为负" }
        require(lineIndex >= 0) { "lineIndex 不可为负" }
        require(charCount >= 0) { "charCount 不可为负" }
        require(widthSum >= 0f) { "widthSum 不可为负" }
        require(trailingGap >= 0f) { "trailingGap 不可为负" }
    }
}
