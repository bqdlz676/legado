package io.legado.app.core.a2.stem2

/**
 * 词缀切分内核：前缀 / 后缀剥离、还原候选排序、非法输入标注。
 *
 * 为什么只做纯计算：本内核服务上层词形归一与检索索引离线调用，不读文件、不持线程、
 * 不维护可变全局；入参不可变，出参为只读回执。词缀表只收一小撮高频英文词缀，全量
 * 派生形态表应由上层数据包挂接；表外词原样保留并标 PLAIN，不让未知词静默改形。
 *
 * 排序口径：双侧剥离得分高于单侧；命中词缀越长加分越多；并列时词干短者、前缀短者
 * 优先，保证同一批候选的排序结果可复现。
 */
object Stemmer2 {

    /** 词长上限：超出截断后再剥离，避免超长词撑坏候选队列。 */
    const val MAX_WORD_LEN: Int = 32

    /** 前缀表（长词缀在前，避免短前缀先命中吃掉长前缀）。 */
    private val PREFIXES: List<String> = listOf(
        "anti", "over", "mis", "dis", "pre", "non", "un", "re", "in", "im",
    )

    /** 后缀表（长词缀在前，避免短后缀先命中吃掉长后缀）。 */
    private val SUFFIXES: List<String> = listOf(
        "tion", "ment", "ness", "able", "ous", "ing", "est", "ers", "er", "es", "ly", "ed", "s",
    )

    /**
     * 剥离前缀；命中不校验剩余长度，长度合法性由候选过滤环节统一把关。
     */
    fun stripPrefix(word: String): StripResult {
        for (prefix in PREFIXES) {
            if (word.startsWith(prefix)) {
                return StripResult(word.substring(prefix.length), prefix, true)
            }
        }
        return StripResult(word, "", false)
    }

    /**
     * 剥离后缀；命中不校验剩余长度，长度合法性由候选过滤环节统一把关。
     */
    fun stripSuffix(word: String): StripResult {
        for (suffix in SUFFIXES) {
            if (word.endsWith(suffix)) {
                var stem = word.substring(0, word.length - suffix.length)
                // y → i 的名词化变形（happy → happiness）去后缀后把词尾 i 还原为 y。
                if (stem.endsWith("i")) stem = stem.dropLast(1) + "y"
                return StripResult(stem, suffix, true)
            }
        }
        return StripResult(word, "", false)
    }

    /**
     * 候选排序：分降序 → 词干升序 → 前缀升序；并列口径固定，结果可复现。
     */
    fun rank(candidates: List<AffixCandidate>): List<AffixCandidate> =
        candidates.sortedWith(
            compareByDescending<AffixCandidate> { it.score }
                .thenBy { it.stem }
                .thenBy { it.prefix },
        )

    /**
     * 词形剥离入口。
     *
     * 空白或含非字母字符返 INVALID；词长超上限截断并标 CLAMPED；命中词缀但剩余
     * 词干过短（<2 字符）标 ASSUMED；其余合法输入标 PLAIN。
     */
    fun stem(word: String): StemOutcome {
        if (word.isBlank()) {
            return StemOutcome(word, null, emptyList(), StemMark2.INVALID, "", "")
        }
        if (word.any { !it.isLetter() }) {
            return StemOutcome(word, null, emptyList(), StemMark2.INVALID, "", "")
        }

        var lowered = word.lowercase()
        var clamped = false
        if (lowered.length > MAX_WORD_LEN) {
            lowered = lowered.substring(0, MAX_WORD_LEN)
            clamped = true
        }

        val pre = stripPrefix(lowered)
        val suf = stripSuffix(lowered)
        val raw = mutableListOf<AffixCandidate>()
        if (pre.hit) {
            raw += AffixCandidate(pre.stem, pre.affix, "", 10 + pre.affix.length)
        }
        if (suf.hit) {
            raw += AffixCandidate(suf.stem, "", suf.affix, 10 + suf.affix.length)
        }
        if (pre.hit && suf.hit) {
            val bothStem = stripSuffix(pre.stem).stem
            raw += AffixCandidate(bothStem, pre.affix, suf.affix, 20 + pre.affix.length + suf.affix.length)
        }

        val valid = raw.filter { it.stem.length >= 2 }
        val ranked = rank(valid)
        val chosen = ranked.firstOrNull()

        val mark = when {
            clamped -> StemMark2.CLAMPED
            raw.isNotEmpty() && valid.isEmpty() -> StemMark2.ASSUMED
            else -> StemMark2.PLAIN
        }
        return StemOutcome(word, chosen, ranked, mark, chosen?.prefix ?: "", chosen?.suffix ?: "")
    }
}
