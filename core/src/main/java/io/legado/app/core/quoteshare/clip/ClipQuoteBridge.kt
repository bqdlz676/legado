package io.legado.app.core.quoteshare.clip

import io.legado.app.core.quoteshare.quote.QuoteCard

/**
 * 选区→引文桥接：用吸附后的区间偏移覆盖卡片偏移，并同步重切 text。
 * 重切以卡片现有文本为界；本对象不持有章节文本缓存，也不改写书名字段。
 */
object ClipQuoteBridge {

    /**
     * @param range 吸附后的新区间；超出原卡片文本边界时夹紧到文本长度。
     */
    fun toCard(range: ClipRange, card: QuoteCard): QuoteCard {
        val length = card.text.length
        // 以原卡片文本长度为界夹紧新偏移，保证 substring 不越界；终点不小于起点。
        val start = range.start.coerceIn(0, length)
        val end = range.end.coerceIn(start, length)
        val syncedText = card.text.substring(start, end)
        return card.copy(
            startOffset = start,
            endOffset = end,
            text = syncedText
        )
    }
}
