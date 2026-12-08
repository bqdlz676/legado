package io.legado.app.core.glossary.card

import io.legado.app.core.glossary.match.MatchRange
import io.legado.app.core.glossary.match.MatchScorer
import io.legado.app.core.glossary.term.TermEntry

/**
 * 生词卡构造：从词条与命中区间截取上下文，生成待展示卡片。
 * 适用条件：上下文取命中前后各 windowRadius 字符，两端夹紧到文本边界，不越界。
 */
object TermCardBuilder {

    fun build(
        entry: TermEntry,
        range: MatchRange,
        text: String,
        windowRadius: Int = 40
    ): TermCard {
        // 半径按非负处理：负数等价于不取上下文，避免负下标越界。
        val radius = windowRadius.coerceAtLeast(0)
        // 上下界夹紧到 [0, text.length]，命中靠近开头/结尾时不外扩出文本。
        val from = (range.start - radius).coerceIn(0, text.length)
        val to = (range.end + radius).coerceIn(0, text.length)
        val context = text.substring(from, to)
        return TermCard(
            termId = entry.id,
            word = entry.word,
            reading = entry.reading,
            context = context,
            score = MatchScorer.score(range, text)
        )
    }
}
