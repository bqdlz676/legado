package io.legado.app.core.a2.quoted2

/**
 * 引号字形表（辅助件，纯字符查表，无 IO 无线程）。
 *
 * 为什么表与内核分开：字形归类是稳定字典，配对栈是扫描过程；
 * 分开后查表可被回执、统计与测试各自复用，改动字形不动扫描逻辑。
 */
object QuoteGlyph2 {

    /** 固定开形 →（种类，对应闭形）。直引号不在此表，走交替定向。 */
    private val OPENERS: Map<Char, Pair<QuoteKind2, Char>> = mapOf(
        '“' to (QuoteKind2.DOUBLE_CURLY to '”'),
        '‘' to (QuoteKind2.SINGLE_CURLY to '’'),
        '「' to (QuoteKind2.CORNER to '」'),
        '『' to (QuoteKind2.WHITE_CORNER to '』'),
    )

    /** 固定闭形 → 种类。 */
    private val CLOSERS: Map<Char, QuoteKind2> = buildMap {
        OPENERS.forEach { (open, pair) -> put(pair.second, pair.first) }
    }

    /** 开形查表；非开形返回 null。 */
    fun openerOf(ch: Char): Pair<QuoteKind2, Char>? = OPENERS[ch]

    /** 闭形查表；非闭形返回 null。 */
    fun closerOf(ch: Char): QuoteKind2? = CLOSERS[ch]

    /** 是否半角直引号。 */
    fun isStraight(ch: Char): Boolean = ch == '"' || ch == '\''

    /** 直双引号交替定向后的全角开 / 闭形。 */
    fun straightDouble(open: Boolean): Char = if (open) '“' else '”'

    /** 直单引号交替定向后的全角开 / 闭形。 */
    fun straightSingle(open: Boolean): Char = if (open) '‘' else '’'

    /** 种类对应的规范全角开形。 */
    fun canonicalOpen(kind: QuoteKind2): Char = when (kind) {
        QuoteKind2.DOUBLE_CURLY -> '“'
        QuoteKind2.SINGLE_CURLY -> '‘'
        QuoteKind2.CORNER -> '「'
        QuoteKind2.WHITE_CORNER -> '『'
        QuoteKind2.STRAIGHT_DOUBLE -> '“'
        QuoteKind2.STRAIGHT_SINGLE -> '‘'
    }

    /** 种类对应的规范全角闭形。 */
    fun canonicalClose(kind: QuoteKind2): Char = when (kind) {
        QuoteKind2.DOUBLE_CURLY -> '”'
        QuoteKind2.SINGLE_CURLY -> '’'
        QuoteKind2.CORNER -> '」'
        QuoteKind2.WHITE_CORNER -> '』'
        QuoteKind2.STRAIGHT_DOUBLE -> '”'
        QuoteKind2.STRAIGHT_SINGLE -> '’'
    }
}
