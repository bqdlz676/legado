package io.legado.app.core.a2.highlight2

/**
 * 高亮命中回执。
 *
 * @param word 命中的词条词面
 * @param start 半开区间起点（含）
 * @param end 半开区间终点（不含）
 * @param tie 与另一词条等长重叠、按先入裁决保留本命中的标记
 */
data class Hit(
    val word: String,
    val start: Int,
    val end: Int,
    val tie: Boolean,
) {
    /** 命中长度；半开区间口径，空区间为 0。 */
    val length: Int get() = end - start
}

/**
 * 多词扫描器。
 *
 * 为什么重叠裁决在扫描层做而不是交渲染层：多个词面在同一段文字上重叠（如「三国」与
 *「三国演义」），渲染前必须确定只高亮哪一段；裁决口径统一在这里，上层各展示位拿到的
 * 区间才一致。
 *
 * 裁决口径：重叠时取覆盖更长的命中；长度相等时保留先注册的词条，并把保留方标 tie，
 * 供上层知道这是平局裁决而非无争议命中。
 */
object Highlighter {

    /** 扫描候选：带注册序号，等长重叠时先入裁决可追溯。 */
    private data class Candidate(
        val word: String,
        val start: Int,
        val end: Int,
        val index: Int,
    ) {
        val length: Int get() = end - start
    }

    /**
     * 在文本上扫描全部词条命中。
     *
     * @param text 待扫描文本；空串或词条列表为空时返空列表，不进入遍历
     * @param terms 合并后的词条序列；注册顺序即先入顺序
     */
    fun scan(text: String, terms: List<MergedTerm>): List<Hit> {
        if (text.isEmpty() || terms.isEmpty()) return emptyList()

        val candidates = mutableListOf<Candidate>()
        terms.forEachIndexed { index, term ->
            if (term.word.isEmpty()) return@forEachIndexed
            var from = 0
            while (from <= text.length) {
                val pos = text.indexOf(term.word, from)
                if (pos < 0) break
                candidates.add(Candidate(term.word, pos, pos + term.word.length, index))
                from = pos + term.word.length.coerceAtLeast(1)
            }
        }
        if (candidates.isEmpty()) return emptyList()

        candidates.sortWith(compareBy({ it.start }, { it.index }))

        val accepted = mutableListOf<Hit>()
        for (candidate in candidates) {
            val last = accepted.lastOrNull()
            if (last == null || candidate.start >= last.end) {
                accepted.add(Hit(candidate.word, candidate.start, candidate.end, tie = false))
                continue
            }
            // 与上一命中重叠：更长者替换；等长保留先入并标 tie；更短者丢弃。
            val overlap = accepted.lastIndex
            when {
                candidate.length > last.length ->
                    accepted[overlap] = Hit(candidate.word, candidate.start, candidate.end, tie = false)
                candidate.length == last.length ->
                    accepted[overlap] = last.copy(tie = true)
                else -> Unit
            }
        }
        return accepted
    }
}
