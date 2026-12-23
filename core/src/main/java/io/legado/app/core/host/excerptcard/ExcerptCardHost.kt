package io.legado.app.core.host.excerptcard

/**
 * 摘录卡片生成宿主（W568 · 纯 JVM，可单测）。
 *
 * 规则口径：
 * - 正文字符上限 [maxChars] 夹取到 [MIN_CHARS]..[MAX_CHARS]；超出上限截断并追加省略号；
 * - 批注仅在 [CardOptions.showNote] 为真且批注去空白后非空时才拼进正文，否则忽略；
 * - 落款 footer 为「书名 · 章节 · 时间戳文本」；时间戳文本由入参 [formatMs] 提供，本类不读系统钟；
 * - [batch] 逐条调用 [build]，空表原样返回空表；
 * - [validate] 逐缺陷各出一条中文提示，全通过返回空表。
 */
class ExcerptCardHost {

    /** 只读累计统计，不参与渲染判定；每个 Host 持有独立实例，避免复用共享单例导致计数跨实例泄漏。 */
    var stats: ExcerptCardStats = ExcerptCardStats()
        private set

    /**
     * 渲染单张卡片。
     *
     * @param formatMs 毫秒时间戳 → 展示文本的纯函数；缺省不提供，禁止 Host 自行取时钟。
     */
    fun build(
        card: ExcerptCard,
        options: CardOptions,
        formatMs: (Long) -> String,
    ): CardRender {
        val limit = options.maxChars.coerceIn(MIN_CHARS, MAX_CHARS)
        val raw = card.text
        val truncated = raw.length > limit
        val bodyText = if (truncated) raw.take(limit) + ELLIPSIS else raw
        val note = card.note.trim()
        val body = when {
            options.showNote && note.isNotEmpty() -> bodyText + NOTE_PREFIX + note
            else -> bodyText
        }
        val footer = listOf(card.bookTitle, card.chapterTitle, formatMs(card.createdAtMs))
            .joinToString(SEPARATOR)
        stats.bumpBuilt(1)
        if (truncated) stats.bumpTruncated(1)
        return CardRender(title = card.bookTitle, body = body, footer = footer)
    }

    /** 批量渲染；空输入返回空表，顺序与入参一致。 */
    fun batch(
        cards: List<ExcerptCard>,
        options: CardOptions,
        formatMs: (Long) -> String,
    ): List<CardRender> = cards.map { build(it, options, formatMs) }

    /** 校验卡片：空书名、空正文、超长批注各一条中文提示；全通过返回空表。 */
    fun validate(card: ExcerptCard): List<String> {
        val issues = mutableListOf<String>()
        if (card.bookTitle.trim().isEmpty()) issues += ERROR_BOOK_TITLE
        if (card.text.trim().isEmpty()) issues += ERROR_BODY
        if (card.note.trim().length > NOTE_MAX) issues += ERROR_NOTE_TOO_LONG
        if (issues.isNotEmpty()) stats.bumpRejected(1)
        return issues
    }

    companion object {
        /** 正文字符下限。 */
        const val MIN_CHARS: Int = 20

        /** 正文字符上限。 */
        const val MAX_CHARS: Int = 2000

        /** 批注最大字符数（超出即校验失败）。 */
        const val NOTE_MAX: Int = 500

        /** 截断省略号。 */
        const val ELLIPSIS: String = "…"

        /** 落款与批注内部分隔符。 */
        private const val SEPARATOR: String = " · "
        private const val NOTE_PREFIX: String = "\n注："

        private const val ERROR_BOOK_TITLE: String = "书名不能为空"
        private const val ERROR_BODY: String = "正文不能为空"
        private const val ERROR_NOTE_TOO_LONG: String = "批注超出最大长度 500 字"
    }
}
