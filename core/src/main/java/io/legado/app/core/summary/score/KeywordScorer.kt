package io.legado.app.core.summary.score

/**
 * 关键词命中打分：命中次数计为基础分，超长句按字数阶梯扣分，分数下限为 0。
 */
object KeywordScorer {

    // 长句阈值：超过该字数才进入扣分区间；阈值以下的短句不因长度受罚
    private const val LONG_BASE = 120

    // 扣分步长：每超出 40 字扣 1 分，整数阶梯避免零头字数反复触发扣分
    private const val UNIT_CHARS = 40

    /**
     * 逐句打分。关键词在句中按非重叠出现次数累计；长句超出阈值的字数按步长折算扣分。
     * 关键词集合为空时全部基础分 0，长句扣分后同样封底下限 0，不出现负分。
     */
    fun score(sentences: List<Sentence>, keywords: Set<String>): List<Int> {
        if (sentences.isEmpty()) return emptyList()

        return sentences.map { sentence ->
            var hits = 0
            val text = sentence.text
            for (keyword in keywords) {
                // 空关键词会造成 indexOf 恒命中，显式跳过
                if (keyword.isEmpty()) continue
                hits += countOccurrences(text, keyword)
            }

            var score = hits
            val over = text.length - LONG_BASE
            if (over > 0) score -= over / UNIT_CHARS
            // 下限 0：长句扣分不应抵消成负分，负分在归一化阶段无意义
            if (score < 0) score = 0
            score
        }
    }

    // 非重叠统计出现次数；步长跳过整个关键词长度，避免同一字符被重复计数
    private fun countOccurrences(text: String, keyword: String): Int {
        var count = 0
        var pos = text.indexOf(keyword)
        while (pos >= 0) {
            count++
            pos = text.indexOf(keyword, pos + keyword.length)
        }
        return count
    }
}
