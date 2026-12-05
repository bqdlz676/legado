package io.legado.app.core.a2.syllable2

/**
 * 英文音节规则辅助件：元音判定、元音簇扫描、静音 e 与词尾 le 识别。
 *
 * 为什么规则单独成件：核心件只编排回执；字串切分口径收敛在本件，后续要调
 * y 作元音规则、成音节辅音表只动本件，不动回执与统计口径。
 */
object SyllableRules2 {

    /** 成音节辅音：词尾无元音峰时可独立成节的辅音。 */
    val SYLLABLEIC: Set<Char> = setOf('l', 'm', 'n')

    private val VOWELS: Set<Char> = setOf('a', 'e', 'i', 'o', 'u')

    /**
     * 元音判定；y 仅在词首之外作元音（词首 y 按辅音处理）。
     * @param index 字母在词内的下标，用于排除词首 y
     */
    fun isVowel(c: Char, index: Int): Boolean =
        c in VOWELS || (c == 'y' && index != 0)

    /**
     * 扫描元音簇：相邻元音并入同一音节峰。
     * @return 每段元音簇的闭区间索引列表，按词序排列
     */
    fun findNuclei(word: String): List<IntRange> {
        val nuclei = mutableListOf<IntRange>()
        var start = -1
        word.forEachIndexed { i, c ->
            if (isVowel(c, i)) {
                if (start < 0) start = i
            } else if (start >= 0) {
                nuclei.add(start until i)
                start = -1
            }
        }
        if (start >= 0) nuclei.add(start until word.length)
        return nuclei
    }

    /**
     * 静音 e 判定：词尾 e，且词内另有元音峰；该 e 不独立成节，拼写保留在末音节。
     */
    fun isSilentFinalE(word: String): Boolean {
        if (word.length < 2 || word.last() != 'e') return false
        val stem = word.substring(0, word.length - 1)
        return stem.any { isVowel(it, 0) }
    }

    /**
     * 词尾 le 规则：词形为「辅音 + le」。
     * @return 收尾辅音的下标（末音节由该辅音加 le 构成）；不满足返 -1
     */
    fun suffixLeIndex(word: String): Int {
        if (word.length < 3) return -1
        if (word[word.length - 2] != 'l' || word[word.length - 1] != 'e') return -1
        val before = word[word.length - 3]
        return if (!isVowel(before, word.length - 3)) word.length - 3 else -1
    }
}
