package io.legado.app.core.quoteshare.quote

/**
 * 引文抽取：从章节正文中按偏移区间切出片段并生成卡片。
 * 纯函数实现，不触碰系统时钟、IO 与随机源；边界异常由本对象统一兜底。
 */
object QuoteExtractor {

    /**
     * 按 [start]/[end] 从 [chapterText] 抽取引文。
     * 规则：区间越界夹紧到文本长度；start>end 返回 null；纯空白片段返回 null。
     */
    fun extract(
        chapterText: String,
        start: Int,
        end: Int,
        bookTitle: String,
        author: String,
        chapterTitle: String
    ): QuoteCard? {
        val length = chapterText.length
        // 反向区间（起点在终点之后）语义不成立，直接判空，避免后续切片错乱。
        if (start > end) return null
        // 越界夹紧：负值归零、超过长度截到长度，保证 substring 不抛越界异常。
        val clampedStart = start.coerceIn(0, length)
        val clampedEnd = end.coerceIn(0, length)
        val raw = chapterText.substring(clampedStart, clampedEnd)
        // 纯空白（含半角/全角空格、换行、制表）视为无有效引文，不生成卡片。
        if (raw.isBlank()) return null
        return QuoteCard(
            id = buildId(bookTitle, chapterTitle, clampedStart, clampedEnd),
            bookTitle = bookTitle,
            author = author,
            text = raw,
            chapterTitle = chapterTitle,
            startOffset = clampedStart,
            endOffset = clampedEnd
        )
    }

    /** 卡片 ID 由书名/章名/偏移确定性拼接，保证同一来源片段可回溯定位。 */
    private fun buildId(bookTitle: String, chapterTitle: String, start: Int, end: Int): String {
        return "$bookTitle|$chapterTitle|$start-$end"
    }
}
