package io.legado.app.core.a2.vocab2

/**
 * 词表裁剪核心件：频次阈值裁剪、按覆盖率截断、长词硬裁剪。
 *
 * 三条口径互不串账：阈值按 freq 下界截断；覆盖率按长词惩罚得分降序累计到目标占比；
 * 长词裁剪按词形长度硬切。非法条目（空词 / 负频次）在三条口径下一律剔除并标 INVALID；
 * 同词重复条目先合并频次（后者累加前者），发生合并标 CLAMPED，避免重复词在
 * 保留表与剔除表之间悬空。
 */
object VocabPruner2 {

    /** 频次阈值裁剪：保留 freq >= minFreq 的合法条目。 */
    fun pruneByThreshold(entries: List<VocabEntry2>, minFreq: Int): VocabPruneResult2 {
        if (entries.isEmpty()) return baseline(VocabMark2.ASSUMED, entries)
        var clamped = false
        var floor = minFreq
        if (floor < 0) {
            floor = 0
            clamped = true
        }
        val (valid, invalid, hadDup) = splitValid(entries)
        if (hadDup) clamped = true
        val kept = mutableListOf<VocabEntry2>()
        val dropped = mutableListOf<VocabDropped2>()
        for (entry in valid) {
            if (entry.freq >= floor) {
                kept.add(entry)
            } else {
                dropped.add(VocabDropped2(entry.term, entry.freq, CutReason2.THRESHOLD))
            }
        }
        kept.sortWith(compareByDescending<VocabEntry2> { it.freq }.thenBy { it.term })
        return finish(kept, dropped, invalid, entries, mark(invalid.isNotEmpty(), clamped))
    }

    /**
     * 覆盖率截断：按长词惩罚得分降序累计频次，累计占比达到 targetCoverage 即止。
     *
     * targetCoverage 钳到 [0,1]；exponent 钳到 [0,4]，越界标 CLAMPED。
     * targetCoverage 为 0 时保留表为空；总频次为 0 时覆盖率记 0.0。
     */
    fun pruneByCoverage(
        entries: List<VocabEntry2>,
        targetCoverage: Double,
        exponent: Double = 1.0,
    ): VocabPruneResult2 {
        if (entries.isEmpty()) return baseline(VocabMark2.ASSUMED, entries)
        var clamped = false
        var target = targetCoverage
        if (target < 0.0) { target = 0.0; clamped = true }
        if (target > 1.0) { target = 1.0; clamped = true }
        var exp = exponent
        if (exp < 0.0) { exp = 1.0; clamped = true }
        if (exp > 4.0) { exp = 4.0; clamped = true }

        val (valid, invalid, hadDup) = splitValid(entries)
        if (hadDup) clamped = true
        val ranked = valid.sortedWith(
            compareByDescending<VocabEntry2> {
                VocabScore2.penalizedScore(it.freq, VocabScore2.termLength(it.term), exp)
            }.thenByDescending { it.freq }.thenBy { it.term }
        )
        val totalTokens = valid.sumOf { it.freq }
        val kept = mutableListOf<VocabEntry2>()
        var accumulated = 0
        for (entry in ranked) {
            if (totalTokens > 0 && accumulated.toDouble() / totalTokens >= target) break
            kept.add(entry)
            accumulated += entry.freq
        }
        val keptKeys = kept.map { it.term }.toSet()
        val dropped = valid.filter { it.term !in keptKeys }
            .map { VocabDropped2(it.term, it.freq, CutReason2.COVERAGE) }
        return finish(kept, dropped, invalid, entries, mark(invalid.isNotEmpty(), clamped))
    }

    /** 长词硬裁剪：保留词形长度 <= maxLength 的合法条目；超长词按 LENGTH 剔除。 */
    fun pruneByMaxLength(entries: List<VocabEntry2>, maxLength: Int): VocabPruneResult2 {
        if (entries.isEmpty()) return baseline(VocabMark2.ASSUMED, entries)
        var clamped = false
        var cap = maxLength
        if (cap < 0) {
            cap = 0
            clamped = true
        }
        val (valid, invalid, hadDup) = splitValid(entries)
        if (hadDup) clamped = true
        val kept = mutableListOf<VocabEntry2>()
        val dropped = mutableListOf<VocabDropped2>()
        for (entry in valid) {
            if (VocabScore2.termLength(entry.term) <= cap) {
                kept.add(entry)
            } else {
                dropped.add(VocabDropped2(entry.term, entry.freq, CutReason2.LENGTH))
            }
        }
        kept.sortWith(compareByDescending<VocabEntry2> { it.freq }.thenBy { it.term })
        return finish(kept, dropped, invalid, entries, mark(invalid.isNotEmpty(), clamped))
    }

    /** 拆分合法条目与非法条目；合法侧同词合并频次，返回是否发生过合并。 */
    private fun splitValid(entries: List<VocabEntry2>): Triple<List<VocabEntry2>, List<VocabDropped2>, Boolean> {
        val invalid = mutableListOf<VocabDropped2>()
        val merged = LinkedHashMap<String, Int>()
        var hadDup = false
        for (entry in entries) {
            if (!VocabScore2.isValid(entry.term, entry.freq)) {
                invalid.add(VocabDropped2(entry.term, entry.freq, CutReason2.INVALID))
                continue
            }
            val prev = merged.put(entry.term, entry.freq)
            if (prev != null) {
                merged[entry.term] = prev + entry.freq
                hadDup = true
            }
        }
        val valid = merged.map { VocabEntry2(it.key, it.value) }
        return Triple(valid, invalid, hadDup)
    }

    private fun mark(invalid: Boolean, clamped: Boolean): VocabMark2 = when {
        invalid -> VocabMark2.INVALID
        clamped -> VocabMark2.CLAMPED
        else -> VocabMark2.PLAIN
    }

    private fun baseline(mark: VocabMark2, entries: List<VocabEntry2>): VocabPruneResult2 =
        finish(emptyList(), emptyList(), emptyList(), entries, mark)

    private fun finish(
        kept: List<VocabEntry2>,
        dropped: List<VocabDropped2>,
        invalid: List<VocabDropped2>,
        original: List<VocabEntry2>,
        mark: VocabMark2,
    ): VocabPruneResult2 {
        val beforeTokens = original.sumOf { it.freq.coerceAtLeast(0) }
        val afterTokens = kept.sumOf { it.freq }
        val coverage = if (beforeTokens == 0) 0.0 else afterTokens.toDouble() / beforeTokens
        return VocabPruneResult2(
            kept = kept,
            dropped = dropped + invalid,
            beforeCount = original.size,
            afterCount = kept.size,
            beforeTokens = beforeTokens,
            afterTokens = afterTokens,
            coverageKept = coverage,
            mark = mark,
        )
    }
}
