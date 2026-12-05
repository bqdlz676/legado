package io.legado.app.core.a2.syllable2

/**
 * 英文音节切分核心件。
 *
 * 口径：元音簇成节；词尾静音 e 退出元音峰但拼写保留；两峰之间辅音串按
 * VCV 归后、VCCV 前后各一拆分；词尾 -le 按「辅音 + le」收口；词尾成音节
 * 辅音 l/m/n 无元音峰时救节；超长词前缀夹取。纯计算，无 IO、无线程、无可变全局。
 */
object SyllableCore2 {

    /** 默认词长阈值；超出后前缀夹取。 */
    const val DEFAULT_MAX_LENGTH: Int = 12

    /**
     * 切分一个英文词。
     *
     * @param raw 待切分词串
     * @param maxLength 词长阈值；超出按前缀夹取
     */
    fun split(raw: String, maxLength: Int = DEFAULT_MAX_LENGTH): SyllableOut2 {
        if (raw.isBlank()) {
            return SyllableOut2(raw, emptyList(), 0, SyllMark2.INVALID, "空串无可切分")
        }
        if (!raw.all { it.isLetter() }) {
            return SyllableOut2(raw, emptyList(), 0, SyllMark2.INVALID, "含非字母字符")
        }

        var mark = SyllMark2.PLAIN
        var issue: String? = null
        var work = raw.lowercase()
        if (work.length > maxLength) {
            work = work.substring(0, maxLength)
            mark = SyllMark2.CLAMPED
            issue = "超长词夹取到 $maxLength 字符"
        }

        // 静音 e 退出元音峰：峰扫描在去尾 e 的词干上做，拼写回执仍保留原 e。
        val stem = if (SyllableRules2.isSilentFinalE(work)) {
            work.substring(0, work.length - 1)
        } else {
            work
        }
        val nuclei = SyllableRules2.findNuclei(stem)
        if (nuclei.isEmpty()) {
            return SyllableOut2(work, emptyList(), 0, SyllMark2.INVALID, "整词无可识别元音")
        }

        val boundaries = mutableListOf<Int>()

        // 相邻元音峰之间的辅音串：单辅音归后一峰；双辅音及以上前后各一。
        for (i in 0 until nuclei.size - 1) {
            val leftEnd = nuclei[i].last
            val rightStart = nuclei[i + 1].first
            val runLen = rightStart - leftEnd - 1
            val boundary = if (runLen <= 1) leftEnd + 1 else rightStart - 1
            boundaries.add(boundary)
        }

        // 词尾 -le 规则优先：末音节收口为辅音 + le，清掉落在收尾区内的旧边界。
        val leAt = SyllableRules2.suffixLeIndex(work)
        if (leAt >= 0) {
            boundaries.removeAll { it >= leAt }
            boundaries.add(leAt)
        } else {
            // 成音节辅音救节：末峰之后尾辅音串的末位属 l/m/n 时独立成节（推定口径）。
            val lastNucleus = nuclei.last()
            if (lastNucleus.last < stem.length - 1) {
                val trailing = stem.substring(lastNucleus.last + 1)
                val tail = trailing.last()
                if (tail in SyllableRules2.SYLLABIC) {
                    boundaries.add(stem.length - 1)
                    mark = SyllMark2.ASSUMED
                    issue = "词尾成音节辅音「$tail」按推定独立成节"
                }
            }
        }

        // 词中 y 作元音属启发式口径，记推定。
        if (mark == SyllMark2.PLAIN && work.isYVowelPresent()) {
            mark = SyllMark2.ASSUMED
            issue = "词中 y 按元音峰推定"
        }

        val sorted = boundaries.distinct().sorted()
        val syllables = cut(work, sorted)
        return SyllableOut2(work, syllables, syllables.size, mark, issue)
    }

    /** 按边界下标把词切成音节段；边界不重复、不出词界。 */
    private fun cut(word: String, boundaries: List<Int>): List<String> {
        val out = mutableListOf<String>()
        var prev = 0
        for (b in boundaries) {
            if (b > prev) out.add(word.substring(prev, b))
            prev = b
        }
        if (prev < word.length) out.add(word.substring(prev))
        return out
    }

    private fun String.isYVowelPresent(): Boolean {
        forEachIndexed { i, c -> if (c == 'y' && i != 0) return true }
        return false
    }
}
