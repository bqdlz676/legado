package io.legado.app.core.text.layout.linebreak

/**
 * 中文排版避头尾禁则：行首禁则 / 行尾禁则字符表。
 *
 * 依据：GB/T 15834《标点符号用法》与中文排版通行避头尾口径——闭标点、后引号、
 * 省略号、破折号不得落在一行之首；开标点、前引号不得落在一行之尾。本件只登记
 * 字符集合与判定，不做换行决策；折行归 [LineBreaker]，悬挂 / 挤压 / 推移口径归
 * [HangPolicy]，字宽分档归 [GlyphMetrics]。
 *
 * 〔划界〕本件不读资产、不联网、不引平台 API；与 `core/text/{match,glossary,
 * normalize,sentence,sortkey}` 既有包互不引用。
 */
object BreakRules {

    /**
     * 行首禁则：不得出现在一行开头的字符。
     *
     * 为什么这些字符不能落行首：闭括号与后引号前无所承，孤悬行首会割裂被括
     * 内容；逗号、顿号、分号、冒号、句号、问号、感叹号是接在上文之后的停顿，
     * 落行首即失去承接对象；省略号 `…` 与破折号 `—` 须连写，首字落行首会把
     * 连写体拆断。
     */
    val LINE_START_FORBIDDEN: Set<Char> = setOf(
        '，', '。', '、', '；', '：', '？', '！',
        '）', '」', '』', '〉', '》', '”', '’',
        '…', '—',
    )

    /**
     * 行尾禁则：不得出现在一行末尾的字符。
     *
     * 为什么这些字符不能落行尾：开括号与前引号后无所启，悬在行尾而被括内容
     * 被推到下一行，读者行尾看不到开口对象；故须与其后至少一字同线。
     */
    val LINE_END_FORBIDDEN: Set<Char> = setOf(
        '（', '「', '『', '〈', '《', '“', '‘',
    )

    /** 字符是否不得落行首。 */
    fun isLineStartForbidden(c: Char): Boolean = c in LINE_START_FORBIDDEN

    /** 字符是否不得落行尾。 */
    fun isLineEndForbidden(c: Char): Boolean = c in LINE_END_FORBIDDEN
}
