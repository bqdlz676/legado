package io.legado.app.core.glossary.card

/**
 * 卡片导出：每行「词 — 读音 — 上下文」。
 * 适用条件：读音为空（含纯空白）时省略该段，避免输出悬空破折号；上下文允许为空串。
 */
object TermCardExport {

    fun render(cards: List<TermCard>): List<String> {
        return cards.map { card ->
            val segments = mutableListOf<String>()
            segments.add(card.word)
            if (card.reading.isNotBlank()) segments.add(card.reading)
            segments.add(card.context)
            segments.joinToString(" — ")
        }
    }
}
