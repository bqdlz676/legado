package io.legado.app.core.glossary.card

/**
 * 卡片排序：score 降序；同分按 word 字典序升序；并列项保持原顺序（稳定）。
 * 适用条件：纯排序，不改入参；字典序走 Unicode 码位比较，不依赖 locale。
 */
object TermCardSort {

    fun sort(cards: List<TermCard>): List<TermCard> {
        return cards.sortedWith(
            compareByDescending<TermCard> { it.score }.thenBy { it.word }
        )
    }
}
