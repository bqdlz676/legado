package io.legado.app.core.bookthumb.trim

/**
 * 引号配对判定：识别开 / 闭引号并给出配对字符。
 *
 * 为什么独立成件：引号表是成对保留规则的唯一口径来源；单列后裁切流程只问
 * 「是不是开引号、闭引号配谁」，不在流程件里散落字符表，便于补引号样式时只改一处。
 * 纯数据判定：不碰文本区间、不读时钟。
 */
internal object QuoteGuard {

    /** 开引号 → 对应闭引号；表内每一对都必须双向可查。 */
    private val closeOfOpen = mapOf(
        '「' to '」',
        '『' to '』',
        '“' to '”',
        '‘' to '’',
        '（' to '）',
        '《' to '》',
        '【' to '】',
    )

    /** 闭引号 → 对应开引号；由上表反查生成，避免双表手写漂移。 */
    private val openOfClose: Map<Char, Char> = closeOfOpen.entries.associate { (o, c) -> c to o }

    /** 是不是开引号（左引号）；成对保留判定首字符用。 */
    fun isOpenQuote(c: Char): Boolean = c in closeOfOpen

    /** 是不是闭引号（右引号）；成对保留判定尾字符用。 */
    fun isCloseQuote(c: Char): Boolean = c in openOfClose

    /** 开引号对应的闭引号；非开引号返 null，由流程件按孤立引号裁掉。 */
    fun matchingClose(open: Char): Char? = closeOfOpen[open]

    /** 闭引号对应的开引号；非闭引号返 null。 */
    fun matchingOpen(close: Char): Char? = openOfClose[close]
}
