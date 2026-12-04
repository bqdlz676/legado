package io.legado.app.core.text.layout.sentbreak

/**
 * 句读标记类别：判定一个字符在句界切分中扮演什么角色。
 *
 * [NONE] 为未列入标记集的普通字；普通字一律不参与句界判定，
 * 不许把普通汉字当句界。
 */
enum class MarkerKind { NONE, TERMINAL, CLOSER, OPENER }

/**
 * 句读标记集与三个判定入口。
 *
 * 口径：
 * - 终止符 [TERMINAL]：中文句号/叹号/问号/省略号、分号/冒号，西文句点/叹号/问号；
 * - 收尾符 [CLOSER]：成对引号与括号的后半；
 * - 开头符 [OPENER]：成对引号与括号的前半，与收尾符一一配对。
 *
 * 本件只做字符归类，不判断句位置；西文句点后是否需要空格等上下文归 [Split]。
 */
object Marker {

    private val terminals: Set<Char> = setOf(
        '。', '！', '？', '…', '；', '：', '.', '!', '?',
    )

    private val closers: Set<Char> = setOf('」', '』', '）', '】', '》')

    private val openers: Set<Char> = setOf('「', '『', '（', '【', '《')

    /** 开标点到其配对收尾标点的映射；配对只用于引号括号出栈平衡。 */
    private val pair: Map<Char, Char> = mapOf(
        '「' to '」',
        '『' to '』',
        '（' to '）',
        '【' to '】',
        '《' to '》',
    )

    /** 归类：不在三套标记集内的字符一律返回 [MarkerKind.NONE]。 */
    fun category(ch: Char): MarkerKind = when {
        ch in terminals -> MarkerKind.TERMINAL
        ch in closers -> MarkerKind.CLOSER
        ch in openers -> MarkerKind.OPENER
        else -> MarkerKind.NONE
    }

    /** 是否终止符（句界候选）。 */
    fun isTerminal(ch: Char): Boolean = category(ch) == MarkerKind.TERMINAL

    /** 是否收尾引号 / 括号后半。 */
    fun isCloser(ch: Char): Boolean = category(ch) == MarkerKind.CLOSER

    /** 是否开头引号 / 括号前半。 */
    fun isOpener(ch: Char): Boolean = category(ch) == MarkerKind.OPENER

    /** [opener] 与 [closer] 是否为同一对引号括号；不成对返回 false。 */
    fun isPair(opener: Char, closer: Char): Boolean = pair[opener] == closer
}
