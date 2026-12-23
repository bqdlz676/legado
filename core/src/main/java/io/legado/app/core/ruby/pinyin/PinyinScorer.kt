package io.legado.app.core.ruby.pinyin

/**
 * 多音字取音 · 候选打分与择优（纯函数，确定性，无随机 / 无系统钟）。
 *
 * 打分口径：基础词频权重 + 搭配词命中加成。词频优先——常用读音在通用语料中概率最高；
 * 搭配命中用于消歧（如「行长」取 zhǎng 而非 háng）。同分（差值在 [TIE_EPSILON] 内）取
 * 首现位次小者；位次仍同再按读音字典序收口，保证同输入两次推演逐位一致。
 */
object PinyinScorer {

    /** 同分判定容差：浮点打分差值不超过此值视为并列，避免抖动导致择优漂移。 */
    const val TIE_EPSILON: Double = 1e-9

    /** 每个命中搭配词的加成分量：低于词频主权重，只做消歧反超，不喧宾夺主。 */
    const val COLLOCATION_BONUS: Double = 0.5

    /**
     * 计单个候选在给定上下文词集合下的打分。
     * @param candidate 候选条目。
     * @param contextWords 上下文窗口内出现的搭配词集合（去重后）。
     * @return 打分 = 词频权重 + 命中搭配数 × 加成；搭配不命中时打分不下降。
     */
    fun score(candidate: PinyinCandidate, contextWords: Set<String>): Double {
        // 命中数只数集合内出现的搭配；集合 O(1) 命中，确定性不受上下文顺序影响。
        val hits = candidate.collocations.count { it in contextWords }
        return candidate.weight + hits * COLLOCATION_BONUS
    }

    /**
     * 从候选表择优：取打分最高；同分先出现（[PinyinCandidate.firstSeenIndex] 小者）胜；
     * 位次并列再按读音字典序收口。候选空返 `null`，由门面走兜底分支。
     * @param candidates 去重后的候选表（去重归 [PinyinFallback.dedupe]）。
     * @param contextWords 上下文搭配词集合。
     * @return 最优候选；空表返 `null`。
     */
    fun pick(candidates: List<PinyinCandidate>, contextWords: Set<String>): PinyinCandidate? {
        if (candidates.isEmpty()) return null

        // 首项立为基线（非空类型，避免 lambda 内可空变量 smart cast 风险）；
        // 其余候选逐个比对，严格高出替换，同分走 tie-break。
        var best: PinyinCandidate = candidates.first()
        var bestScore = score(best, contextWords)
        candidates.drop(1).forEach { candidate ->
            val current = score(candidate, contextWords)
            val winner = when {
                // 严格高出：直接替换。
                current > bestScore + TIE_EPSILON -> true
                // 同分区间内：首现位次小者先出现；位次同按字典序，保证确定性。
                current > bestScore - TIE_EPSILON -> tieBreakWins(candidate, best)
                else -> false
            }
            if (winner) {
                best = candidate
                bestScore = current
            }
        }
        return best
    }

    /**
     * 同分 tie-break：先比首现位次（小者胜），位次相同比读音字典序。
     * 为什么不用候选表原顺序：表顺序可能随语料载入漂移，位次与字典序是稳定键。
     */
    private fun tieBreakWins(a: PinyinCandidate, b: PinyinCandidate): Boolean {
        if (a.firstSeenIndex != b.firstSeenIndex) return a.firstSeenIndex < b.firstSeenIndex
        return a.reading < b.reading
    }
}
