package io.legado.app.core.a2.complete2

/**
 * 输入补全候选排序内核（核心件）。
 *
 * 三路打分：全拼前缀 / 首字母前缀 / 标题子串，子序列作为兜底车道；随后按归一标题去重
 * （同分保留先出现者），分数降序、原始次序稳定并列，最后按上限截断。
 *
 * 纯函数：不持线程、不做 IO、不读文件；不依赖本包之外的任何类型。
 */
object CompleteScorer {

    /**
     * 对候选列表做一轮补全排序。
     *
     * @param query 用户输入；空白视为非法输入。
     * @param entries 候选条目；空列表视为非法输入。
     * @param limit 保留条数；负值钳为 0 并记 clamped，0 表示全部截断。
     * @param weights 三路车道权重；负值钳为 0。
     */
    fun rank(
        query: String,
        entries: List<CompleteEntry>,
        limit: Int = 10,
        weights: ScoreWeights = ScoreWeights.DEFAULT,
    ): CompleteResult {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return CompleteResult(emptyList(), entries.size, 0, invalid = true)
        if (entries.isEmpty()) return CompleteResult(emptyList(), 0, 0, invalid = true)

        val safeWeights = clampWeights(weights)
        val limitClamped = limit < 0
        val safeLimit = limit.coerceAtLeast(0)

        // 去重账本：归一标题为键，保留分数更高者；并列时先出现者胜（稳定）。
        val best = LinkedHashMap<String, ScoredEntry>()
        entries.forEachIndexed { index, entry ->
            val key = entry.title.trim().lowercase()
            val (lane, quality) = match(q, entry)
            if (lane == MatchKind2.NONE) return@forEachIndexed
            val score = laneWeight(lane, safeWeights) * quality
            val invalidEntry = entry.id.isBlank()
            val candidate = ScoredEntry(
                index = index,
                entry = entry,
                score = score,
                lane = lane,
                invalidEntry = invalidEntry,
            )
            val prev = best[key]
            if (prev == null || candidate.score > prev.score) best[key] = candidate
        }

        if (best.isEmpty()) {
            return CompleteResult(emptyList(), entries.size, 0, invalid = false)
        }

        val ordered = best.values.sortedWith(
            compareByDescending<ScoredEntry> { it.score }.thenBy { it.index }
        )

        val truncated = ordered.size > safeLimit
        val kept = if (safeLimit == 0) emptyList() else ordered.take(safeLimit)
        val dropped = ordered.size - kept.size

        val hits = kept.map { scored ->
            val mark = when {
                scored.invalidEntry -> Mark2.INVALID
                truncated || limitClamped -> Mark2.CLAMPED
                scored.lane == MatchKind2.SUBSEQUENCE -> Mark2.ASSUMED
                else -> Mark2.PLAIN
            }
            CompleteHit(
                id = scored.entry.id,
                title = scored.entry.title,
                score = scored.score,
                lane = scored.lane,
                mark = mark,
            )
        }

        return CompleteResult(
            hits = hits,
            totalCandidates = entries.size,
            dropped = dropped,
            invalid = false,
        )
    }

    /** 车道匹配：按强到弱依次试探，命中即返回车道与质量系数。 */
    private fun match(q: String, entry: CompleteEntry): Pair<MatchKind2, Double> {
        val title = entry.title.lowercase()
        val pinyin = entry.pinyin.lowercase()
        val initials = entry.initials.lowercase()

        when {
            pinyin.startsWith(q) -> {
                val exact = if (pinyin == q) 0.1 else 0.0
                return MatchKind2.FULL_PINYIN to (1.0 + exact)
            }
            initials.startsWith(q) -> return MatchKind2.INITIALS to 0.9
            title.contains(q) || pinyin.contains(q) -> return MatchKind2.SUBSTRING to 0.7
            isSubsequence(q, title) -> return MatchKind2.SUBSEQUENCE to 0.45
            else -> return MatchKind2.NONE to 0.0
        }
    }

    /** 子序列判定：查询字符按序散落在标题中即可，不要求连续。 */
    private fun isSubsequence(q: String, text: String): Boolean {
        if (q.isEmpty()) return false
        var cursor = 0
        for (ch in text) {
            if (cursor < q.length && ch == q[cursor]) cursor += 1
            if (cursor == q.length) return true
        }
        return cursor == q.length
    }

    private fun laneWeight(lane: MatchKind2, w: ScoreWeights): Double = when (lane) {
        MatchKind2.FULL_PINYIN -> w.fullPinyin
        MatchKind2.INITIALS -> w.initials
        MatchKind2.SUBSTRING -> w.substring
        MatchKind2.SUBSEQUENCE -> w.subsequence
        MatchKind2.NONE -> 0.0
    }

    /** 权重负值钳为 0；本包不抛异常，越界输入走钳制留标。 */
    private fun clampWeights(w: ScoreWeights): ScoreWeights = ScoreWeights(
        fullPinyin = w.fullPinyin.coerceAtLeast(0.0),
        initials = w.initials.coerceAtLeast(0.0),
        substring = w.substring.coerceAtLeast(0.0),
        subsequence = w.subsequence.coerceAtLeast(0.0),
    )

    /** 内部打分条目：携带原始次序用于稳定并列排序。 */
    private data class ScoredEntry(
        val index: Int,
        val entry: CompleteEntry,
        val score: Double,
        val lane: MatchKind2,
        val invalidEntry: Boolean,
    )
}
