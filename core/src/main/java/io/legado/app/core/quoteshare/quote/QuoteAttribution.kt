package io.legado.app.core.quoteshare.quote

/**
 * 引文署名：把卡片拼成「作者 · 章名」式署名串。
 * 作者缺失用「佚名」兜底；章名缺失则省略该段，不输出空括号或多余分隔符。
 */
object QuoteAttribution {

    /**
     * 生成署名串。
     * 适用条件：author 去空白后为空视为缺失；chapterTitle 同理，空则只保留作者段。
     */
    fun build(card: QuoteCard): String {
        val author = if (card.author.isBlank()) "佚名" else card.author.trim()
        val chapter = card.chapterTitle.trim()
        return if (chapter.isEmpty()) {
            // 章名缺失时省略整段，避免出现「作者 · 」这类尾随分隔符。
            author
        } else {
            "$author · $chapter"
        }
    }
}
