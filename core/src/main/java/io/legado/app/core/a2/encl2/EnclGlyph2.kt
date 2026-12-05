package io.legado.app.core.a2.encl2

/**
 * 括号字形表（辅助件，纯字符查表，无 IO 无线程）。
 *
 * 为什么表与内核分开：开 / 闭形归类是稳定字典，配对栈与深度上限是扫描过程；
 * 分开后查表可被回执、统计与测试各自复用，改动字形不动扫描逻辑。
 */
object EnclGlyph2 {

    /** 开形 → 括号种类。半 / 全角同归一族。 */
    private val OPENERS: Map<Char, EnclKind2> = mapOf(
        '(' to EnclKind2.ROUND,
        '（' to EnclKind2.ROUND,
        '[' to EnclKind2.SQUARE,
        '［' to EnclKind2.SQUARE,
        '【' to EnclKind2.BOX,
        '{' to EnclKind2.CURLY,
        '《' to EnclKind2.BOOK,
        '<' to EnclKind2.ANGLE,
    )

    /** 闭形 → 括号种类。半 / 全角同归一族。 */
    private val CLOSERS: Map<Char, EnclKind2> = mapOf(
        ')' to EnclKind2.ROUND,
        '）' to EnclKind2.ROUND,
        ']' to EnclKind2.SQUARE,
        '］' to EnclKind2.SQUARE,
        '】' to EnclKind2.BOX,
        '}' to EnclKind2.CURLY,
        '》' to EnclKind2.BOOK,
        '>' to EnclKind2.ANGLE,
    )

    /** 开形查表；非开形返回 null。 */
    fun openerOf(ch: Char): EnclKind2? = OPENERS[ch]

    /** 闭形查表；非闭形返回 null。 */
    fun closerOf(ch: Char): EnclKind2? = CLOSERS[ch]

    /** 是否半角形：半角开 / 闭归 half，全角归 full。 */
    fun isHalf(ch: Char): Boolean = ch == '(' || ch == ')' ||
        ch == '[' || ch == ']' || ch == '{' || ch == '}' ||
        ch == '<' || ch == '>'
}
