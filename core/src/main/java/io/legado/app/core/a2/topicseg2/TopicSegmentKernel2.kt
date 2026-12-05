package io.legado.app.core.a2.topicseg2

/**
 * 主题分段内核（topicseg2）：滑窗相似度、段界打分、最短段长度约束、无显著段界整段返回。
 *
 * 纯算口径：入参不可变，出参只读回执；不读时钟、不联网、不做 IO、不持线程、
 * 无可变全局。段落内容以字符 bigram 集合交并算 Jaccard 相似度，包内自算不依赖外部件。
 *
 * 分段规则：
 * - 段界打分：在候选间隙 i 处，取左侧滑窗 [i-w+1, i] 与右侧滑窗 [i+1, i+w] 的
 *   bigram 并集集合，Jaccard 相似度 sim；显著度 score = 1 - sim，0.0..1.0。
 * - 接受条件：score ≥ threshold，且左侧已累积段长 ≥ minLen；末段短于 minLen 时并入前段。
 * - 无显著段界：无任何接受段界时整段返回为单段（n>1 标 ASSUMED；单段平凡返回 PLAIN）。
 */
object TopicSegmentKernel2 {

    /**
     * 主题分段入口。
     *
     * @param paragraphs 段落文本表（纯内存入参，不含 IO）
     * @param window 滑窗半径，默认 1；小于 1 按 1 处理
     * @param threshold 段界接受阈值，默认 0.6；score 达到该值才入候选
     * @param minLen 最短段长（段数），默认 1；短于该长度的边界 / 末段受约束
     * @param maxSegments 分段数安全上限；超出时钳制为前 maxSegments 段，标 CLAMPED
     */
    fun segment(
        paragraphs: List<String>,
        window: Int = 1,
        threshold: Double = 0.6,
        minLen: Int = 1,
        maxSegments: Int = Int.MAX_VALUE,
    ): TopicReport2 {
        if (paragraphs.isEmpty()) {
            return TopicReport2(emptyList(), emptyList(), false, TopicMark2.INVALID)
        }

        val n = paragraphs.size
        val w = window.coerceAtLeast(1)
        val min = minLen.coerceAtLeast(1)

        // 1. 逐间隙打候选分。
        val bounds = (0 until n - 1).map { i ->
            val score = gapScore(paragraphs, i, w)
            TopicBound2(afterPara = i, score = score, accepted = score >= threshold)
        }

        // 2. 贪心接受段界，左侧满足最短段长；末段短于 min 并入前段。
        val accepted = mutableListOf<Int>()
        var segStart = 0
        for (bound in bounds) {
            if (bound.accepted && bound.afterPara + 1 - segStart >= min) {
                accepted += bound.afterPara
                segStart = bound.afterPara + 1
            }
        }
        if (accepted.isNotEmpty() && n - accepted.last() - 1 < min) {
            accepted.removeAt(accepted.lastIndex)
        }

        // 3. 切出主题段。
        val segments = mutableListOf<TopicSegment2>()
        if (accepted.isEmpty()) {
            segments += TopicSegment2(
                ordinal = 0,
                startPara = 0,
                endPara = n - 1,
                score = 0.0,
                text = paragraphs.joinToString("\n"),
            )
        } else {
            val cuts = listOf(-1) + accepted + listOf(n - 1)
            for (k in 1 until cuts.size) {
                val start = cuts[k - 1] + 1
                val end = cuts[k]
                val internalBounds = bounds.filter { it.accepted && it.afterPara in start until end }
                val segScore = if (internalBounds.isEmpty()) 0.0 else internalBounds.map { it.score }.average()
                segments += TopicSegment2(
                    ordinal = k - 1,
                    startPara = start,
                    endPara = end,
                    score = segScore,
                    text = paragraphs.subList(start, end + 1).joinToString("\n"),
                )
            }
        }

        val wholeReturned = accepted.isEmpty()
        var mark = when {
            wholeReturned && n > 1 -> TopicMark2.ASSUMED
            else -> TopicMark2.PLAIN
        }

        var clamped = false
        if (segments.size > maxSegments) {
            segments.subList(maxSegments, segments.size).clear()
            clamped = true
        }
        if (clamped) mark = TopicMark2.CLAMPED

        return TopicReport2(
            segments = segments.toList(),
            bounds = bounds.toList(),
            wholeReturned = wholeReturned,
            mark = mark,
        )
    }

    /** 间隙 i 两侧滑窗的显著度打分：1 - Jaccard。 */
    private fun gapScore(paragraphs: List<String>, i: Int, w: Int): Double {
        val left = HashSet<String>()
        val right = HashSet<String>()
        for (p in (i - w + 1)..i) {
            if (p in paragraphs.indices) left.addAll(bigrams(paragraphs[p]))
        }
        for (p in (i + 1)..(i + w)) {
            if (p in paragraphs.indices) right.addAll(bigrams(paragraphs[p]))
        }
        return 1.0 - jaccard(left, right)
    }

    /** 字符 bigram 集合；单字取该字本身，空串返回空集。 */
    private fun bigrams(text: String): Set<String> {
        val t = text.trim()
        if (t.isEmpty()) return emptySet()
        if (t.length == 1) return setOf(t)
        val out = HashSet<String>()
        for (i in 0 until t.length - 1) out.add(t.substring(i, i + 2))
        return out
    }

    /** Jaccard 相似度：|A∩B| / |A∪B|；两侧皆空视为同质 1.0。 */
    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        val inter = a.intersect(b).size
        val union = a.size + b.size - inter
        if (union == 0) return 1.0
        return inter.toDouble() / union
    }
}
