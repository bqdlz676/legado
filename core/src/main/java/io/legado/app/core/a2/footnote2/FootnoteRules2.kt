package io.legado.app.core.a2.footnote2

/**
 * 脚注标记识别辅助件（纯查表 / 纯函数，无 IO、无线程、无可变全局、无正则）。
 *
 * 标记口径：
 * - BRACKET：`[1]` 方括号编号，编号为半角阿拉伯数字。
 * - CIRCLED：①-⑳ 圈码（U+2460..U+2473），圈序即编号。
 * - STAR：`*` / 全角 `＊` 星号，按出现顺序与条目配对。
 */
object FootnoteRules2 {

    /** 圈码首字 ①。 */
    const val CIRCLED_FIRST: Int = 0x2460

    /** 圈码末字 ⑳。 */
    const val CIRCLED_LAST: Int = 0x2473

    /** 方括号开。 */
    const val BRACKET_OPEN: Char = '['

    /** 方括号闭。 */
    const val BRACKET_CLOSE: Char = ']'

    /** 圈码字符 → 编号（1..20）；非圈码返 null。 */
    fun circledId(ch: Char): Int? {
        val code = ch.code
        return if (code in CIRCLED_FIRST..CIRCLED_LAST) code - CIRCLED_FIRST + 1 else null
    }

    /** 是否星号（半角 / 全角）。 */
    fun isStar(ch: Char): Boolean = ch == '*' || ch == '＊'

    /** 是否半角数字字符。 */
    fun isDigit(ch: Char): Boolean = ch in '0'..'9'

    /** 注区标题词（去空白后精确匹配）。 */
    private val HEADINGS: Set<String> = setOf("注", "注释", "附注", "脚注", "注文")

    /** 行是否为注区起始标题。 */
    fun isHeading(line: String): Boolean = line.trim() in HEADINGS
}
