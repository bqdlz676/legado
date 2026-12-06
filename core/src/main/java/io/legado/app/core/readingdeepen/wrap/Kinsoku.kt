package io.legado.app.core.readingdeepen.wrap

/**
 * 避头尾规则表（纯 JVM 字符集判定，不读系统 locale 与字体配置）。
 *
 * 为什么硬编码两张表：排版引擎在无网、无系统字体环境也要能裁行；避头尾是中文排版
 * 硬口径，随版本走而不是随系统语言走。表只收高频标点，生僻括号由调用方在词表层补。
 */
object Kinsoku {

    /** 行首禁则：这些字符不能出现在行首，断点后不能紧跟它。 */
    private val LINE_START_FORBIDDEN = setOf(
        '」', '』', '）', '》', '”', '’', '］', '｝', '〉', '〕', '】',
        '，', '。', '！', '？', '、', '：', '；', '…', '—', '·',
        '!', ',', '.', '?', ';', ':',
    )

    /** 行尾禁则：这些字符不能出现在行尾，断点前不能是它。 */
    private val LINE_END_FORBIDDEN = setOf(
        '「', '『', '（', '《', '“', '‘', '［', '｛', '〈', '〔', '【',
    )

    /** 判定 [ch] 是否禁用于行首；断点后紧跟它则该断点非法。 */
    fun isLineStartForbidden(ch: Char): Boolean = ch in LINE_START_FORBIDDEN

    /** 判定 [ch] 是否禁用于行尾；断点前是它则该断点非法。 */
    fun isLineEndForbidden(ch: Char): Boolean = ch in LINE_END_FORBIDDEN
}
