package io.legado.app.core.dict.historyglue.fuzzy

/**
 * 模糊近词召回纯 JVM 内核：编辑距离门槛内的近词召回，同距离按词频再按字典序，
 * 门槛越界钳制，空输入给空表留痕。
 *
 * 〔召回口径〕
 * 1. 距离度量：标准 Levenshtein（增 / 删 / 替各计 1）；纯双行动态规划，不引外部库；
 * 2. 门槛钳制：负门槛钳到 0；超 [MAX_THRESHOLD] 钳到上限；钳制置 [FuzzyOutcome.Hits.clamped] 留痕，不抛异常；
 * 3. 排序三级：距离升序 → 词频降序 → 词面字典序升序；次序全部确定，不依赖哈希 / 随机；
 * 4. 同词面候选合并：保留词频最高者，同频保首现，避免命中表里同词重复占位；
 * 5. 空白口径：查询折叠后为空白、候选折叠后为空白，均剔入留痕；空词表走合法空表态。
 *
 * 纯函数、不可变：同一输入两次调用结论逐字段一致；不联网、不读时钟、不持可变状态。
 */
object FuzzyMatcher {

    /** 门槛上限；超上限钳到这里，防止距离比较被异常大值拉爆。集中一处，改口径只改这里。 */
    const val MAX_THRESHOLD: Int = 8

    /**
     * 近词召回入口。
     *
     * @param query 查询词面；`null` 不接受，由上游保证非 null；折叠后为空白落空表
     * @param terms 候选词条序列
     * @param threshold 允许的最大编辑距离；越界钳制并留标记
     * @return [FuzzyOutcome.Hits] 或 [FuzzyOutcome.NoMatch]
     */
    fun recall(query: String, terms: List<FuzzyTerm>, threshold: Int = 2): FuzzyOutcome {
        // 门槛钳制：负值 / 超大值都回合法区间；钳制位随回执透出，上层可识别「推定放宽」。
        var clamped = false
        var th = threshold
        if (th < 0) {
            th = 0
            clamped = true
        }
        if (th > MAX_THRESHOLD) {
            th = MAX_THRESHOLD
            clamped = true
        }

        val foldedQuery = foldBlank(query)
        if (foldedQuery.isEmpty()) {
            // 空查询兜底：空表留痕，不崩、不猜近词。
            return FuzzyOutcome.NoMatch(
                reason = "查询词面折叠后为空白，回空表留痕",
                threshold = th,
                clamped = clamped,
                trace = Trace(outOfThreshold = 0, blankCandidates = terms.count { foldBlank(it.word).isEmpty() }),
            )
        }
        if (terms.isEmpty()) {
            return FuzzyOutcome.NoMatch(
                reason = "候选词表为空，无近词可召回",
                threshold = th,
                clamped = clamped,
                trace = Trace(outOfThreshold = 0, blankCandidates = 0),
            )
        }

        // 空白候选剔除 + 词频负值钳 0；空白条数进留痕。
        val blankCandidates = mutableListOf<Int>()
        val alive = mutableListOf<FuzzyTerm>()
        terms.forEachIndexed { index, term ->
            val folded = foldBlank(term.word)
            if (folded.isEmpty()) {
                blankCandidates += index
            } else {
                alive += FuzzyTerm(word = folded, frequency = maxOf(0, term.frequency))
            }
        }

        // 同词面合并：保留词频最高者；同频保首现（LinkedHashMap 保插入次序）。
        val dedup = LinkedHashMap<String, FuzzyTerm>()
        for (term in alive) {
            val prev = dedup[term.word]
            if (prev == null || term.frequency > prev.frequency) {
                dedup[term.word] = term
            }
        }

        // 距离过滤：仅保留距离 ≤ 生效门槛者；越界条数进留痕。
        val hits = mutableListOf<FuzzyHit>()
        var outOfThreshold = 0
        for (term in dedup.values) {
            val distance = levenshtein(foldedQuery, term.word)
            if (distance <= th) {
                hits += FuzzyHit(word = term.word, distance = distance, frequency = term.frequency)
            } else {
                outOfThreshold += 1
            }
        }

        // 三级确定性排序：距离升序 → 词频降序 → 字典序升序。
        val sorted = hits.sortedWith(
            compareBy({ it.distance }, { -it.frequency }, { it.word }),
        )

        return FuzzyOutcome.Hits(
            hits = sorted,
            threshold = th,
            clamped = clamped,
            trace = Trace(outOfThreshold = outOfThreshold, blankCandidates = blankCandidates.size),
        )
    }

    /**
     * Levenshtein 编辑距离：双行动态规划；等距字符代价 0，增 / 删 / 替代价各 1。
     * 为什么双行：只需上一行即可递推，避免全表分配，纯函数无副作用。
     */
    internal fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        var prev = IntArray(a.length + 1) { it }
        var curr = IntArray(a.length + 1)
        for (j in 1..b.length) {
            curr[0] = j
            for (i in 1..a.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[i] = minOf(curr[i - 1] + 1, prev[i] + 1, prev[i - 1] + cost)
            }
            val swap = prev
            prev = curr
            curr = swap
        }
        return prev[a.length]
    }

    /** 空白折叠：与归并包同口径，半角 / 全角空白连续段压单空格并首尾裁掉；包内独立实现不跨包引用。 */
    private fun foldBlank(raw: String): String =
        raw.replace(Regex("[\\s\\u3000]+"), " ").trim()
}
