package io.legado.app.core.summary.render

/**
 * 简易关键词提取：按字符边界切出词条，词频降序取前 topK，剔除停用词。
 * 不依赖分词库；中文场景以连续字符段为词条，属于规格允许的简易实现。
 */
object SummaryTokens {

    /**
     * topK <= 0 回空集：调用方未给数量预算时不擅自给词，避免上游误用；
     * 停用词在大小写两种形态下都剔除，防止停用表写法不一致造成漏网。
     */
    fun keywordsFrom(text: String, stop: Set<String>, topK: Int): Set<String> {
        if (topK <= 0) return emptySet()
        if (text.isBlank()) return emptySet()

        val freq = linkedMapOf<String, Int>()
        val builder = StringBuilder()

        fun flush() {
            val token = builder.toString().trim()
            builder.clear()
            if (token.isEmpty()) return
            if (stop.contains(token) || stop.contains(token.lowercase())) return
            freq[token] = (freq[token] ?: 0) + 1
        }

        for (c in text) {
            // 词条由字母、数字与中文等文字字符构成；其余字符（标点、空白）均为边界
            if (c.isLetterOrDigit()) {
                builder.append(c)
            } else {
                flush()
            }
        }
        flush()

        // 同分按词条字典序升序，保证同频时选取结果稳定可复现
        return freq.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenComparing { it.key }
            )
            .take(topK)
            .map { it.key }
            .toSet()
    }
}
